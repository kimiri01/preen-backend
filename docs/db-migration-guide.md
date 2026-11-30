# DB 변경 팀 규칙 (공용 RDS)

팀 전체가 강사님이 만들어 준 **AWS RDS 공용 DB 하나**를 같이 씁니다.
그래서 서버가 켜질 때 SQL을 자동으로 실행하는 **Flyway는 꺼 두었습니다** (`spring.flyway.enabled=false`).
테이블 변경은 **공용 RDS에 SQL을 직접 실행**하고, 실행한 SQL은 **파일로 기록**만 남깁니다.

`spring.jpa.hibernate.ddl-auto=validate`는 그대로입니다.
Entity와 RDS 테이블 구조가 다르면 서버가 켜지지 않으니, 아래 순서를 꼭 지켜 주세요.

## 새 테이블·컬럼이 필요할 때 (모든 팀원 공통)

1. **최신 develop에서 브랜치를 만듭니다.**
   ```bash
   git switch develop
   git pull
   git switch -c feature/내-기능-이름
   ```
2. **SQL 파일을 기록용으로 만듭니다.**
   - 위치: `src/main/resources/db/migration`
   - 이름: `V<번호>__설명.sql` — 번호는 폴더에 있는 가장 큰 번호 + 1 (예: `V106__add_reservation_memo.sql`)
   - `__`(언더바 2개)를 꼭 넣습니다.
3. **팀에 먼저 공유합니다.** 어떤 테이블·컬럼을 바꾸는지, 번호가 겹치지 않는지 확인합니다.
4. **공용 RDS에 SQL을 실행합니다.** (MySQL Workbench)
5. **그다음에 Entity 코드를 develop에 merge합니다.**
   순서가 반대면 코드를 받은 팀원 모두의 서버가 켜지지 않습니다.

## SQL 종류별 위험도

여러 명이 서버를 동시에 켜는 것은 괜찮습니다. (Flyway가 꺼져 있어서 서버는 DB를 읽기만 합니다)
순서를 지켜야 하는 순간은 **RDS에 SQL을 실행할 때**입니다.

| 종류 | 예시 | 다른 팀원에게 영향 | 실행 방법 |
| --- | --- | --- | --- |
| 🟢 추가 | 새 테이블, `NULL` 허용 컬럼, `DEFAULT`가 있는 컬럼, 인덱스 | 없음 (옛날 코드도 그대로 동작) | 팀 채팅에 공지하고 실행 |
| 🔴 변경·삭제 | 컬럼 삭제·이름 변경, 타입 변경, `DEFAULT` 없는 `NOT NULL`, 테이블 삭제 | 옛날 코드를 쓰는 팀원의 서버가 안 켜지거나 저장 오류 | 팀원 모두가 그 컬럼을 쓰지 않는 코드로 바꾸고 develop을 받은 뒤 실행 |

## 공용 데이터 규칙

DB가 하나라서 내가 넣거나 지운 데이터가 다른 팀원 화면에도 바로 보입니다.

- 메인용 예시 숙소(1~36번), 카테고리·지역 같은 **공용 데이터는 수정·삭제하지 않습니다.**
- 테스트 계정은 **각자 만들어 씁니다.** (예: `test-이름@...`)
- 테스트로 만든 예약·찜·리뷰 같은 데이터는 **만든 사람이 정리합니다.**
- 특정 날짜 객실을 테스트로 모두 예약해 두지 않습니다. (다른 팀원이 그 날짜를 예약할 수 없게 됩니다)

## PR 체크

- SQL 파일(`db/migration`)이 들어간 PR은 확인 포인트에 **"RDS 실행 완료"** 와 실행한 SQL 종류(🟢 추가 / 🔴 변경·삭제)를 적습니다.
- 리뷰어는 PR에 SQL 파일이 있으면 **RDS에 실행됐는지 확인하고** 승인합니다.
  (SQL 실행을 깜빡하고 코드만 merge되면 develop을 받은 모든 팀원의 서버가 켜지지 않습니다)
- 다른 PR과 SQL 번호가 겹치면, **develop에 나중에 merge하는 사람이** 다음 번호로 파일 이름을 바꿉니다.

## 꼭 지킬 것

- **이미 RDS에 실행하고 develop에 올라간 SQL 파일은 수정하지 않습니다.**
  바꿀 내용이 있으면 `ALTER TABLE ...` 이 들어간 새 파일을 추가하고, 그 SQL도 RDS에 실행합니다.
- 이미 있는 테이블은 `CREATE TABLE`로 다시 만들지 않습니다. 필요한 컬럼만 `ALTER TABLE`로 추가합니다.
- 새 컬럼에 `NOT NULL`을 붙이면 **`DEFAULT` 값도 함께** 넣습니다.
  (기본값이 없으면, 아직 옛날 코드를 쓰는 팀원의 저장 기능에서 오류가 납니다.)
- 컬럼을 지우거나 이름을 바꾸는 SQL은 **팀원 모두가 그 컬럼을 쓰지 않는 코드로 바꾼 뒤에** 실행합니다.
- Entity(`@Entity`)의 컬럼 이름·타입을 SQL과 똑같이 맞춥니다.
- **공용 RDS에서 Flyway를 다시 켜지 않습니다.** 직접 실행한 SQL을 Flyway가 한 번 더 실행하려다 오류가 납니다.
- **공용 RDS에서 `DROP DATABASE`, `DROP TABLE`, `TRUNCATE`를 실행하지 않습니다.** 팀 전체 데이터가 사라집니다.
- 통합 테스트(`./gradlew integrationTest`)는 DB에 테스트 데이터를 저장하므로 **공용 RDS를 가리킨 상태에서 실행하지 않습니다.**

## 서버가 DB 오류로 안 켜질 때

- `Schema-validation: missing column` / `missing table` → Entity에는 있는데 RDS에는 없는 컬럼·테이블입니다.
  해당 SQL을 RDS에 실행했는지 팀에 확인합니다. **DB를 지우고 다시 만들지 않습니다.**
- 오래된 브랜치에는 Flyway가 켜져 있을 수 있습니다. **develop을 먼저 받아온 뒤** 서버를 켭니다.

## 내 SQL 파일이 RDS에 실행됐는지 확인하기

Flyway를 끄기 전에는 서버를 켜면 SQL이 자동으로 실행됐습니다. 그래서 내 SQL이 이미 실행됐을 수도 있습니다.

1. 내 브랜치에만 있는 SQL 파일 확인 (백엔드 폴더에서)
   ```bash
   git diff --name-only develop -- src/main/resources/db/migration
   ```
   아무것도 안 나오면 해당 없음입니다.
2. 파일이 있으면 RDS에 실행됐는지 확인 (MySQL Workbench)
   ```sql
   SELECT version, description, installed_on
   FROM flyway_schema_history
   ORDER BY installed_rank;
   ```
   `flyway_schema_history`는 Flyway가 그동안 자동 실행한 SQL을 적어 둔 기록표입니다.

| 내 상황 | develop을 받고 서버를 켜면 | 할 일 |
| --- | --- | --- |
| 새 SQL 파일 없음 | 잘 켜짐 | 없음 |
| 새 SQL이 있고, 기록표에 있음 (이미 실행됨) | 잘 켜짐 | SQL 파일은 기록용으로 그대로 둠 |
| 새 SQL이 있고, 기록표에 없음 (아직 실행 안 됨) | `missing table/column` 오류로 내 서버만 안 켜짐 | 팀에 공지 → RDS에 직접 실행 → 다시 켜기 |
| 다른 사람과 번호가 겹침 | 서버는 켜짐 | develop에 나중에 merge하는 사람이 다음 번호로 이름 변경 |

## 새 DB를 처음부터 만들어야 할 때 (정식 AWS 이전 등)

`db/migration`의 SQL 파일을 **V1부터 번호 순서대로** 새 DB에 실행하면 지금 구조가 재현됩니다.
그래서 기록용 SQL 파일은 지우지 않습니다.

## 로그인 없이 열어야 하는 API를 만들 때

`common/security/SecurityRuleContributor`를 구현한 `@Component`를 기능 패키지에 하나 만듭니다.
`SecurityConfig`는 고칠 필요가 없습니다. (예: `accommodation/config/AccommodationSecurityRules.java`)
