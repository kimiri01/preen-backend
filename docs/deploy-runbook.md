# 백엔드 배포 런북

평소에는 `main`에 merge하면 GitHub Actions **Backend CD**(`.github/workflows/backend-cd.yml`)가 자동으로 배포한다.
이 문서는 **릴리스 순서**, **배포 확인**, **CD가 실패했을 때 손으로 배포하는 방법**, **롤백**을 정리한다.

- 리전: 서울 `ap-northeast-2`
- 리소스: ECR `team3-preen`, 클러스터 `team3-preen-cluster`, 서비스 `team3-preen-service`, Task 정의 `team3-preen-td`, 대상 그룹 `team3-preen-tg`, 로그 그룹 `/ecs/team3-preen-td`
- `<계정ID>`처럼 꺾쇠로 감싼 값은 예시다. 실제 값으로 바꿔서 실행한다.
- AWS 키, DB 비밀번호 같은 비밀값은 이 문서·채팅·Git에 적지 않는다. AWS 키는 각자 PC의 AWS CLI 프로필에만 둔다.

## 0. 배포가 필요한 변경인지 확인

- `src/main` 코드·설정, `build.gradle`, `Dockerfile`이 바뀌었을 때만 새 이미지가 필요하다.
- `.github/`, `docs/`, `*.md`만 바뀐 merge는 CD가 배포하지 않는다(`paths-ignore`). 이때는 릴리스 PR과 태그만 한다.
- 확인: `git fetch && git diff --stat origin/main origin/develop`

## 1. 릴리스 순서 (평소)

1. GitHub에서 PR 생성: base `main` ← compare `develop`, 제목 `release: v0.1.x <요약>`
2. 리뷰어 2명 승인 후 **Merge commit** 방식으로 merge한다 (squash 금지: develop과 main 이력이 어긋난다)
3. Actions 탭에서 **Backend CD**가 성공했는지 확인한다 (테스트 → 이미지 빌드 → ECR push → ECS 배포 → 안정화 대기)
4. Releases → Draft a new release → 태그 `v0.1.x`, 대상 `main` → Publish

- 버전 규칙: 버그 수정 `v0.1.x`, 새 기능 묶음 `v0.2.0`
- CD가 만드는 이미지 태그는 커밋 앞 7자리다. 릴리스 태그의 커밋과 이미지 태그로 어떤 코드가 배포됐는지 맞춰 볼 수 있다.

## 2. 배포 확인

- ECS 서비스 → 배포 탭: 상태 `완료`, 회로 차단기 롤백 없음
- 대상 그룹 `team3-preen-tg`: 새 Task가 `healthy`
- `curl https://<API 도메인>/actuator/health` → `{"status":"UP"}`
- CloudWatch 로그 그룹 `/ecs/team3-preen-td`에 오류가 없는지 훑어본다
- 프론트에서 로그인·목록 같은 핵심 화면을 한 번씩 열어 본다

## 3. CD가 실패했을 때

먼저 Actions 로그에서 실패한 단계를 확인한다.

| 실패 단계 | 원인 후보 | 할 일 |
| --- | --- | --- |
| 테스트 | 코드·테스트 오류 | develop에서 고친 뒤 다시 릴리스. 배포는 진행되지 않았으므로 서비스는 그대로다 |
| AWS 임시 자격 증명 받기 | `AWS_ROLE_ARN` Secret 누락, 역할 신뢰 정책(main 전용) | Secret 확인, 강사님께 역할 상태 문의 |
| 서비스 업데이트·안정화 대기 | 헬스체크 실패, 메모리 부족 | 아래 "롤백" 후 로그 확인 |

일시적인 문제로 보이면 Actions 탭에서 **Backend CD → Run workflow → main**으로 다시 실행한다.
CD를 쓸 수 없는 상황이 이어질 때만 아래 수동 배포를 한다.

## 4. 수동 배포 (CD를 쓸 수 없을 때만)

CD와 수동 배포를 동시에 하지 않는다. 팀에 "지금 수동 배포 중"이라고 먼저 알린다.

### 4-1. 준비

```bash
git checkout main && git pull
git log -1 --format=%h          # 이 커밋 앞 7자리를 이미지 태그로 쓴다 (CD와 같은 규칙)
aws sts get-caller-identity --profile <내 프로필>   # 학원 계정이 맞는지 확인
export AWS_PROFILE=<내 프로필> AWS_REGION=ap-northeast-2
```

### 4-2. 이미지 빌드 → ECR push

```bash
ECR=<계정ID>.dkr.ecr.ap-northeast-2.amazonaws.com/team3-preen
TAG=$(git log -1 --format=%h)
aws ecr get-login-password | docker login --username AWS --password-stdin ${ECR%/*}
docker build --platform linux/amd64 -t $ECR:$TAG .   # M칩 맥은 --platform 필수 (ECS 인스턴스 t3는 amd64)
docker push $ECR:$TAG
aws ecr describe-images --repository-name team3-preen --image-ids imageTag=$TAG
```

- ECR 수명 주기 규칙이 최근 10개만 남긴다. 롤백에 쓸 직전 이미지는 지우지 않는다.

### 4-3. Task 정의 새 개정 → 서비스 업데이트 (콘솔)

1. ECS → 태스크 정의 → `team3-preen-td` → 최신 개정 → **새 개정 생성**
2. 컨테이너 이미지 URI의 태그만 위 `TAG`로 바꾼다. 환경 변수와 태스크 역할 `ecsTaskRole`은 그대로인지 확인한다
3. 클러스터 `team3-preen-cluster` → 서비스 `team3-preen-service` → 업데이트 → 새 개정 선택 → **새 배포 강제** → 업데이트
4. "2. 배포 확인"을 똑같이 한다

- 컨테이너 인스턴스가 t3.small 1대라 배포 중 잠깐 Task 2개가 필요할 수 있다. 새 Task가 메모리 부족으로 `PENDING`에 머물면 서비스의 최소 정상 비율을 0%로 낮추는 방법이 있지만, 그동안 잠깐 서비스가 멈춘다.

## 5. 롤백

- ECS 서비스 → 업데이트 → **이전 Task 정의 개정** 선택 → 새 배포 강제. 코드·이미지를 다시 만들지 않고 되돌린다.
- 회로 차단기가 자동으로 롤백했다면 CloudWatch 로그에서 원인부터 확인한다.
- CD는 항상 **가장 최신 개정**을 바탕으로 이미지만 바꾼다. 환경 변수를 바꿀 때는 콘솔에서 최신 개정을 기준으로 새 개정을 만들어야 다음 CD에도 반영된다.

## 6. 배포 후

- 팀에 공지: 버전, 포함된 PR 번호, 문제가 있을 때 연락할 사람
- 노션 인프라 진행 현황에 Task 정의 개정 번호와 이미지 태그를 기록한다
