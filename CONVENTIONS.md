# 코딩 컨벤션 / 개발 규칙

## 1. 필수 규칙

1. **기능 = 코드 + 테스트.** 기능을 추가·수정하면 그 기능을 검증하는 테스트를 같이 작성한다. 테스트 없는 기능 코드는 완료가 아니다.
2. **완료 기준은 `./gradlew test` 전체 통과.** 실패한 테스트가 있으면 완료로 보고하지 않고, 실패 내용을 그대로 공유한다.
3. **버그 수정은 실패하는 테스트부터.** 버그를 재현하는 테스트를 먼저 만들고, 그 테스트가 통과하도록 고친다.
4. **운영 값 하드코딩 금지 (HELP.md #11).** 폴링 주기, 재시도 횟수, 지연 시간, 제한 개수 등은 settings / sources 테이블에서 읽는다. 코드에는 기본값만 둔다.
5. **보류 항목 확인.** 개발하는 기능이 HELP.md "보류"와 관련 있으면 먼저 꺼내서 다시 결정한다.
6. **결정 기록.** 설계 선택(A vs B)이 생기면 HELP.md 결정 기록에 남긴다.

## 2. 테스트

| 종류 | 대상 | 도구 |
|---|---|---|
| 단위 | 도메인 로직 (매칭, 분류, 가격 추출, 백오프 계산 등) | JUnit 5, AssertJ |
| 통합 | Repository, 네이티브 쿼리, 트랜잭션, 전체 흐름 | `@SpringBootTest` / `@DataJpaTest` + Testcontainers MariaDB |
| 외부 HTTP | 소스 수집, 알림 발송 | 로컬 Mock 서버 (MockRestServiceServer / WireMock) |

- **DB 테스트는 실제 MariaDB(Testcontainers)로 한다.** H2로 대체하지 않는다. (`ON DUPLICATE KEY` 등 DB 전용 문법을 쓰기 때문)
- **테스트에서 실제 외부 사이트·메일 서버를 호출하지 않는다.** 소스 응답은 `src/test/resources/fixtures/`에 저장한 HTML/RSS 샘플을 쓴다.
- **시간은 `Clock`을 주입받는다.** `LocalDateTime.now()` 직접 호출 금지 → 테스트에서 시간 고정.
- 테스트 이름은 `@DisplayName`에 한글로 동작을 적는다. 본문은 given / when / then 순서.
- 테스트끼리 데이터를 공유하지 않는다. 각 테스트는 독립적으로 실행 가능해야 한다.

## 3. 코드 스타일

- Java 21. 들여쓰기 4칸, 한 줄 120자.
- Lombok 사용하지 않음. DTO·값 객체는 `record`.
- 생성자 주입만 사용 (`@Autowired` 필드 주입 금지).
- `Optional`은 반환 타입에만. 파라미터·필드에 쓰지 않음.
- 매직 넘버·문자열 금지 → 상수, enum, settings 값.
- 주석은 "왜"만 적는다. 코드가 "무엇"을 하는지는 이름으로 드러낸다.

## 4. 패키지 구조

기능 단위로 나눈다.

```
com.example.hotdeal
├── source        소스, 폴링, 파서
├── post          수집 글, 새 글 감지
├── category      카테고리, 소스 카테고리 연결
├── subscription  구독, 매칭
├── notification  Outbox, 발송 워커, 채널
├── user          회원, 알림 채널
├── setting       운영 값
└── common        공통 (예외, 시간, 설정)
```

각 기능 안에서는 `domain` / `application`(서비스) / `infrastructure`(DB·외부 연동) / `api`(컨트롤러)로 나눈다. 필요한 것만 만든다.

## 5. DB

- 스키마는 Flyway 마이그레이션(`src/main/resources/db/migration`)으로만 변경한다. JPA `ddl-auto`는 `validate`.
- 이미 적용된 마이그레이션 파일은 수정하지 않는다. 변경은 새 버전 파일로.
- 테이블·컬럼은 snake_case, 엔티티·필드는 camelCase.
- 엔티티를 API 응답으로 바로 내보내지 않는다. DTO(record)로 변환.

## 6. 예외 / 로그

- 예상 가능한 흐름(Unique 충돌, 이미 본 글)은 예외로 처리하지 않는다 (HELP.md #2-1).
- 외부 호출 실패는 일시 / 영구로 구분한다 (HELP.md #15).
- 로그에 비밀번호, 토큰, 메일 주소 전체를 남기지 않는다.

## 7. Git

- 커밋 메시지: `type: 요약` (feat, fix, refactor, test, docs, chore)
- 한 커밋에 한 가지 변경. 테스트가 통과하는 상태로만 커밋.
