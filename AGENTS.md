# preen-backend 작업 규칙

> 이 파일은 팀원과 AI 코딩 도구(Claude Code, Codex, Cursor, GitHub Copilot 등)가 함께 따르는 작업 규칙이다.
> 규칙을 바꿀 때는 이 파일(AGENTS.md)만 고친다. CLAUDE.md는 이 파일을 불러오기만 한다.

숙박 플랫폼 preen의 백엔드다. Spring Boot 4 + Java 21 + Spring Data JPA + MySQL(AWS RDS 공용 DB) + Redis + Spring Security(JWT)를 쓴다.
기본 패키지는 `com.preen.preen_backend`이고, 프론트엔드는 `../preen-frontend`(React)다.

## 작업 전후에 반드시 지킬 것

- 요청받은 범위만 수정한다. 요청받지 않은 기존 코드는 리팩터링하거나 이름을 바꾸지 않는다. 고치면 좋을 부분을 발견하면 수정하지 말고 보고한다.
- `common/` 아래 공통 코드(응답·예외·보안·설정)와 디렉터리 구조를 바꿔야 하면 먼저 사용자에게 확인을 받는다.
- 작업이 끝나면 아래 명령을 실행해서 통과하는지 확인하고 결과를 알려준다.

```bash
./gradlew test               # 기본 테스트 (DB가 필요한 integration 태그는 제외, ArchitectureTest 포함)
```

- `./gradlew integrationTest`는 DB에 테스트 데이터를 저장한다. **공용 RDS를 가리킨 상태에서는 실행하지 않는다.**

### 규칙을 검사하는 설정 파일

이 문서의 규칙 중 도구로 검사할 수 있는 것은 아래 파일에 들어 있다. 규칙을 바꾸면 이 파일들도 함께 고친다.

| 파일 | 하는 일 |
| --- | --- |
| `src/test/java/com/preen/preen_backend/ArchitectureTest.java` | ArchUnit 구조 검사: common→기능 의존 금지, 기능끼리 순환 의존 금지, enum 필드 `@Enumerated(EnumType.STRING)` 필수, `@Entity`는 `entity/` 패키지, 새 코드에서 `ResponseStatusException` 금지 |
| `.editorconfig` | 줄바꿈(LF), 파일 끝 빈 줄 (IntelliJ·VS Code 공통). Java 들여쓰기는 파일마다 기존 방식을 따른다 |
| `.gemini/settings.json` | Gemini CLI가 이 AGENTS.md를 읽도록 설정 |

## 1. 패키지 구조

```text
com.preen.preen_backend
├── common/        여러 기능이 쓰는 코드 (config, crypto, entity, exception, response, security, storage, util)
└── <기능>/        accommodation, auth, ...
    ├── controller/   HTTP 요청을 받고 Service를 호출해 ApiResponse로 반환
    ├── service/      업무 규칙, 검증, 트랜잭션
    ├── repository/   Spring Data JPA
    ├── entity/       JPA Entity
    ├── dto/          요청·응답 record
    ├── exception/    <기능>ErrorCode enum
    ├── config/       기능 전용 설정, SecurityRuleContributor 구현체
    └── event/        메일 같은 부가 작업의 Event·Listener
```

- Entity는 모든 기능에서 `<기능>/entity/`에 만든다. `domain/` 폴더는 쓰지 않는다. (예전에 `domain/`을 쓰던 `accommodation`, `inventory`, `reservation`도 `entity/`로 옮겼다)
- `common`은 기능 패키지를 import하지 않는다.
- 기능끼리 직접 의존은 최소화한다. 다른 기능의 Entity가 필요하면 Entity 대신 ID(`Long`)를 넘긴다.
- 기능끼리 서로 import하는 순환을 만들지 않는다. 의존은 한 방향으로만 둔다 (예: `payment` → `reservation`).
  반대 방향이 필요하면 필요한 쪽 기능에 인터페이스를 두고 다른 기능이 구현한다. 본보기: `reservation/service/RefundInfoProvider`, `PaidAtProvider`(`payment`가 구현).
  순환은 컴파일도 되고 서버도 켜지지만, Bean끼리 서로 주입받는 순간 서버가 켜지지 않는다.

## 2. 이름 규칙

- 메서드 이름에 동작과 대상을 드러낸다: `getDetail`, `createAccommodation`, `cancelReservation`
- 조회 전용 Service는 `~QueryService`, 생성·수정·삭제 Service는 `~CommandService`로 짓는다 (예: `AccommodationDetailQueryService`, `HostAccommodationCommandService`).
- DTO: `~Request`, `~Response`. 여러 조건을 묶은 `if`문은 의미를 드러내는 `boolean` 변수로 뺀다.

```java
// 예시 코드 (Reservation, ReservationErrorCode는 새 기능을 가정한 이름)
boolean isOwner = reservation.getUserId().equals(user.userId());
if (!isOwner) {
    throw new BusinessException(ReservationErrorCode.RESERVATION_FORBIDDEN);
}
```

## 3. Controller와 응답

- 성공 응답은 항상 `common.response.ApiResponse.ok(data)`로 감싼다. 프론트는 `ApiResponse<T>` 형식(`success`, `code`, `message`, `data`)을 기대한다.
- 목록(페이지) 응답은 `PageResponse.of(page, mapper)`를 `ApiResponse`에 담는다.
- 상태 코드만 바꾸면 `@ResponseStatus`, 헤더·쿠키가 필요하면 `ResponseEntity<ApiResponse<T>>`를 쓴다. 본문이 없는 성공은 `ResponseEntity<Void>`로 `204 No Content`를 반환한다.
- Controller에는 업무 로직을 넣지 않는다. Service 호출과 응답 변환만 한다.

```java
@GetMapping("/{accommodationId:\\d+}")
public ApiResponse<AccommodationDetailResponse> getDetail(@PathVariable("accommodationId") Long accommodationId) {
    return ApiResponse.ok(accommodationDetailQueryService.getDetail(accommodationId));
}

@PostMapping
@ResponseStatus(HttpStatus.CREATED)
public ApiResponse<HostAccommodationCreateResponse> create(@Valid @RequestBody HostAccommodationCreateRequest request, ...) {
    ...
}
```

## 4. 예외 처리

- 업무 오류는 `common.exception.BusinessException`에 `ErrorCode`를 담아 던진다. `GlobalExceptionHandler`가 `ApiResponse.failure(...)`로 바꿔 준다.
- 공통 오류는 `CommonErrorCode`(`INVALID_INPUT`, `TOO_MANY_REQUESTS`, `INTERNAL_ERROR`), 기능 오류는 `<기능>/exception/<기능>ErrorCode` enum에 정의한다. 본보기: `auth/exception/AuthErrorCode`.
- 오류 코드에는 HTTP 상태와 사용자에게 보여 줄 한국어 메시지를 함께 둔다.
- 사용자 요청 때문에 생기는 업무 오류에는 `ResponseStatusException`, `RuntimeException`, `IllegalArgumentException`을 직접 던지지 않는다. (서버 설정·암호화 실패 같은 내부 오류는 예외) Controller에서 try-catch로 오류 응답을 직접 만들지 않는다.

```java
// ErrorCode 정의
public enum ReservationErrorCode implements ErrorCode {
    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "예약을 찾을 수 없습니다."),
    ROOM_NOT_AVAILABLE(HttpStatus.CONFLICT, "선택한 날짜에 예약할 수 없는 객실입니다.");

    private final HttpStatus status;
    private final String message;
    ReservationErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }
    public HttpStatus status() { return status; }
    public String message() { return message; }
}

// ✅ 처리할 수 없는 조건을 먼저 확인하고, 그 아래에 정상 흐름
Reservation reservation = reservationRepository.findById(reservationId)
        .orElseThrow(() -> new BusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));

// ❌
throw new RuntimeException("예약 없음");
throw new ResponseStatusException(HttpStatus.NOT_FOUND, "예약 없음");
```

## 5. DTO와 Entity

- DTO는 Java `record`로 만든다. Entity를 Controller 응답으로 그대로 반환하지 않는다.
- Entity → DTO 변환은 DTO 안의 정적 메서드 `of()`로 만든다 (기존 `from()`은 그대로 둔다).
- 요청 DTO에는 `jakarta.validation` 어노테이션(`@NotBlank`, `@NotNull` 등)을 붙이고, Controller에서 `@Valid`로 검증한다.
- Entity의 생성 시각은 `BaseCreatedEntity`, 생성·수정 시각은 `BaseTimeEntity`를 상속한다.
- 의존성 주입은 `private final` 필드 + Lombok `@RequiredArgsConstructor`로 한다.

```java
public record ReservationResponse(Long id, String accommodationName, LocalDate checkIn) {
    public static ReservationResponse of(Reservation reservation, String accommodationName) {
        return new ReservationResponse(reservation.getId(), accommodationName, reservation.getCheckIn());
    }
}
```

### 날짜와 시각 (한국 시간 기준)

- 현재 시각·날짜는 한국 시간으로 만든다: `LocalDateTime.now(KST)`, `LocalDate.now(KST)` (`KST = ZoneId.of("Asia/Seoul")`). 서버 시작 시 JVM 기본 시간대도 `Asia/Seoul`로 고정하지만(`PreenBackendApplication`), 배포 서버가 UTC여도 어긋나지 않도록 코드에서도 시간대를 명시한다.
- 응답 DTO의 시각은 `OffsetDateTime`으로 `+09:00`을 붙여 보낸다 (예: `2026-12-07T12:15:00+09:00`). Entity의 `LocalDateTime`은 `atOffset(ZoneOffset.ofHours(9))`로 바꾼다 (본보기: `ReservationDtos.toKst`).
- 날짜만 있는 값(체크인·체크아웃 등)은 `LocalDate`(`2026-12-07`) 그대로 보낸다.
- `BaseCreatedEntity`의 `createdAt`(`Instant`)은 UTC(`...Z`)로 나간다. 프론트 `formatDateTime`이 `+09:00`·`Z`·시간대 없는 값을 모두 한국 시간으로 보여 주므로 그대로 보내도 된다.

```java
// 예시 코드
public record ReservationResponse(Long id, OffsetDateTime createdAt) {
    private static final ZoneOffset KST = ZoneOffset.ofHours(9);

    public static ReservationResponse of(Reservation reservation) {
        return new ReservationResponse(reservation.getId(), reservation.getCreatedAt().atOffset(KST));
    }
}
```

### 상태값은 enum으로

- 정해진 몇 가지 값(상태, 역할, 종류)은 `String`이 아니라 `enum`으로 만든다. 그 Entity만 쓰면 Entity 안에, 여러 기능이 같이 쓰면 따로 파일로 만든다.
- 그 Entity에 대해 판단하는 규칙은 Entity 안 메서드로 만든다 (예: `isListed()`). 여러 Repository를 봐야 하는 규칙은 Service에 둔다.
- **반드시 `@Enumerated(EnumType.STRING)`을 붙인다.** 빼먹으면 순서 번호(0, 1, 2)가 저장되어, `VARCHAR` 컬럼과 맞지 않아 서버가 켜지지 않거나 잘못된 값이 저장된다. 숙소 코드처럼 `@JdbcTypeCode(SqlTypes.VARCHAR)`도 함께 붙이고, DB 컬럼은 `VARCHAR(20)`으로 만든다.
- **DB에 이미 저장된 enum 값은 이름을 바꾸거나 지우지 않는다.** 남아 있는 데이터를 읽을 때 오류가 난다. 꼭 바꿔야 하면 SQL로 DB 값을 먼저 바꾼다. 새 값을 추가하는 것은 괜찮다.

```java
// 예시 코드 (Reservation은 새 기능을 가정한 이름)
@Entity
public class Reservation extends BaseTimeEntity {

    public enum ReservationStatus { PENDING, CONFIRMED, CANCELLED }

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    public boolean isCancelable() {
        return status == ReservationStatus.PENDING || status == ReservationStatus.CONFIRMED;
    }
}
```

## 6. 인증과 인가

- 모든 API는 기본적으로 로그인이 필요하다 (`SecurityConfig`의 `anyRequest().authenticated()`).
- 로그인 없이 열 API는 `SecurityConfig`를 고치지 말고, 기능의 `config/`에 `SecurityRuleContributor`를 구현한 `@Component`를 만든다. 본보기: `accommodation/config/AccommodationSecurityRules`.

```java
@Component
public class ReviewSecurityRules implements SecurityRuleContributor {
    @Override
    public String[] publicGetPaths() {
        return new String[] {"/api/reviews/**"};
    }
}
```

- 로그인 사용자 정보는 `@AuthenticationPrincipal AuthenticatedUser user`로 받는다. `user.userId()`, `user.role()`(`UserRole.GUEST/HOST/ADMIN`)을 쓴다.
- 요청 본문·헤더·쿼리로 받은 회원 ID는 믿지 않는다. 항상 `AuthenticatedUser`의 ID를 쓴다.
- 본인 리소스만 다루는 기능은 Service에서 요청 사용자 ID와 리소스 소유자 ID를 비교한다.
- HOST·ADMIN 전용 기능은 `user.role()`을 확인해서 권한이 없으면 `BusinessException`을 던진다. (전용 어노테이션은 아직 없다.)
- JWT·CORS·CSRF 설정은 `common/security`를 따른다. 요청 횟수 제한은 `common.util.RateLimiter`의 `check(key, limit)`을 쓴다.

## 7. 설정과 비밀값

- 설정 파일은 `src/main/resources/application.properties`다.
- 기능 설정은 `app.<기능명>.*` 키로 두고 `@ConfigurationProperties("app.<기능명>")` 클래스로 읽는다. 본보기: `auth/config/AuthProperties`.
- DB 비밀번호, JWT 키, 메일 계정 같은 비밀값은 코드나 `application.properties`에 적지 않는다. `${환경변수}`로 읽고 실제 값은 `.env`에 넣는다. 새 환경변수를 추가하면 `.env.example`에 이름과 설명을 추가한다(값은 비운다).
- `.env`는 Git에 올리지 않는다(이미 `.gitignore`에 있다).

## 8. DB 변경 (공용 RDS)

팀 전체가 AWS RDS 공용 DB 하나를 쓴다. 그래서 Flyway는 쓰지 않는다 (라이브러리·설정 없음). 자세한 절차는 `docs/db-migration-guide.md`를 따른다.

- `spring.jpa.hibernate.ddl-auto=validate`다. Entity와 RDS 테이블 구조가 다르면 서버가 켜지지 않는다. JPA가 테이블을 자동으로 만들게(`update`, `create`) 바꾸지 않는다.
- 테이블 변경 SQL은 `src/main/resources/db/migration`에 `V<번호>__<설명>.sql`로 기록한다. 번호는 폴더의 가장 큰 번호 + 1이다 (날짜 형식은 쓰지 않는다). 예: `V106__add_reservation_memo.sql`
- SQL 파일을 만들면 사용자에게 알리고, 사용자가 팀에 공유한 뒤 RDS에 직접 실행한다. AI 도구는 RDS에 SQL을 직접 실행하지 않는다.
- **순서: RDS에 SQL 실행 → 그다음 Entity 코드를 develop에 merge.** 순서가 반대면 코드를 받은 팀원 모두의 서버가 켜지지 않는다.
- 새 컬럼에 `NOT NULL`을 붙이면 `DEFAULT` 값도 함께 넣는다. 기본값이 없으면 아직 옛날 코드를 쓰는 팀원의 저장 기능에서 오류가 난다.
- 이미 RDS에 실행하고 develop에 올라간 SQL 파일은 수정하지 않는다. 바꿀 내용은 `ALTER TABLE`이 들어간 새 파일로 추가한다.
- Flyway를 다시 추가하지 않는다. `DROP DATABASE`, `DROP TABLE`, `TRUNCATE` 같은 SQL은 만들지도 권하지도 않는다.
- Entity의 컬럼 이름·타입을 SQL과 똑같이 맞춘다.
- SQL은 🟢 추가(새 테이블, NULL 허용·DEFAULT 있는 컬럼)와 🔴 변경·삭제(컬럼 삭제·이름·타입 변경, DEFAULT 없는 NOT NULL)로 나눠서 사용자에게 알린다. 🔴는 팀원 모두가 그 컬럼을 쓰지 않는 코드로 바꾼 뒤에 실행해야 한다. 가능하면 🟢 추가 방식으로 설계한다.
- 공용 데이터(메인용 예시 숙소 1~36번, 카테고리·지역)는 수정·삭제하는 SQL이나 코드를 만들지 않는다.
- SQL 파일 번호가 다른 브랜치와 겹치면 develop에 나중에 merge하는 쪽이 다음 번호로 바꾼다.

## 9. 기존 유틸리티

- 이메일을 저장·비교하기 전에 `EmailUtil.normalize(email)`을 쓴다.
- 랜덤 토큰은 `TokenUtil.randomToken()`, 인증번호는 `TokenUtil.verificationCode()`를 쓴다. 직접 만들지 않는다.

## 10. 코드 스타일

- 들여쓰기는 수정하는 파일의 기존 방식(탭 또는 공백 4칸)을 따른다.
- 주석은 한국어로, 클래스와 공개 메서드에 무엇을 하는지 한 줄로 단다.
- 새 Service·기능에는 `src/test/java`에 같은 패키지 구조로 테스트를 추가한다. DB가 필요한 테스트에는 `@Tag("integration")`을 붙인다. 가능하면 DB 없이 도는 Mockito 단위 테스트로 만든다 (본보기: `accommodation/service/*Test`).

## 11. Git

- `main`(배포)과 `develop`(통합)에 직접 커밋하지 않는다. `develop`에서 `feature/<작업-내용>` 브랜치를 만든다. 예: `feature/reservation-api`
- 커밋 제목은 `type: 제목` 형식으로, 콜론(`:`) 뒤에 한 칸 띄운다. 본문에는 무엇을 왜 바꿨는지 적는다.
  type: `feat` `fix` `docs` `style` `refactor` `test` `build` `ci` `perf` `chore`

```text
feat: 예약 생성 API 추가

객실 재고를 확인한 뒤 예약을 생성하고, 재고가 없으면 ROOM_NOT_AVAILABLE 오류를 반환한다.
```

- PR 본문 순서: 1. 작업 내용 2. 변경 사항 3. 확인 포인트(확인한 방법·결과) 4. 관련 이슈·API 명세. 리뷰어 2명 승인 후 머지한다.
- SQL 파일이 들어간 PR은 확인 포인트에 "RDS 실행 완료"와 SQL 종류(🟢 추가 / 🔴 변경·삭제)를 적는다. 리뷰어는 RDS 실행 여부를 확인하고 승인한다.
- 커밋·푸시·PR 생성은 사용자가 요청했을 때만 한다.
