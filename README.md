# 無shinsa (Soo-Shinsa)

> 무신사·쿠팡을 모티브로 한 **멀티 브랜드 패션 이커머스**.
> Spring Boot 백엔드 + 같은 포트에서 서빙되는 바닐라 JS SPA 프론트까지 한 저장소에서 완성한 풀스택 포트폴리오입니다.

<p>
<img src="https://img.shields.io/badge/Java-17-007396?style=flat-square&logo=openjdk&logoColor=white">
<img src="https://img.shields.io/badge/Spring_Boot-3.4-6DB33F?style=flat-square&logo=springboot&logoColor=white">
<img src="https://img.shields.io/badge/Spring_Security-JWT-6DB33F?style=flat-square&logo=springsecurity&logoColor=white">
<img src="https://img.shields.io/badge/JPA-QueryDSL-59666C?style=flat-square&logo=hibernate&logoColor=white">
<img src="https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white">
<img src="https://img.shields.io/badge/Redis-Lettuce·Redisson-DC382D?style=flat-square&logo=redis&logoColor=white">
<img src="https://img.shields.io/badge/WebSocket-Redis_Pub/Sub-010101?style=flat-square&logo=socketdotio&logoColor=white">
<img src="https://img.shields.io/badge/Spring_Batch-MyBatis-6DB33F?style=flat-square">
<img src="https://img.shields.io/badge/JUnit5-Mockito-25A162?style=flat-square&logo=junit5&logoColor=white">
<img src="https://img.shields.io/badge/JMeter-Load_Test-D22128?style=flat-square&logo=apachejmeter&logoColor=white">
<img src="https://img.shields.io/badge/GitHub_Actions-CI-2088FF?style=flat-square&logo=githubactions&logoColor=white">
</p>

| 항목 | 내용 |
|---|---|
| 기간 | 2024.01 ~ 2024.02 (팀 MVP1) → 2025 ~ 2026.11 (개인 MVP2·프론트·성능·실시간 기능) |
| 역할 | **황상익** — Image, Report, Product/Option, CartItem, Coupon, Review, Category/Brand 리팩토링, AWS, 동적 쿼리, 그리고 MVP2 이후 전체(프론트 SPA·보안·성능·찜/포인트/채팅) |
| 팀 (MVP1) | 이해욱 Order·Toss / 권진석 Category·Brand / 김민경 User·통계 |
| ERD | https://www.erdcloud.com/d/vHWtykYujZaDJdLpc |
| 규모 | Java 소스 235 파일 · HTTP 엔드포인트 73개 + WebSocket 1개 · 프론트 SPA 1 파일(app.js) |
| 테스트 | 단위 109 · 계약(프론트↔백) 391 · 통합(동시성) · JMeter 부하 · Playwright E2E |

---

## 목차

1. [한눈에 보기](#1-한눈에-보기)
2. [아키텍처](#2-아키텍처)
3. [기능](#3-기능)
4. [기술적으로 집중한 부분](#4-기술적으로-집중한-부분)
5. [성능 — 병목을 찾고 4배 개선](#5-성능--병목을-찾고-4배-개선)
6. [테스트 전략](#6-테스트-전략)
7. [실행 방법](#7-실행-방법)
8. [API 요약](#8-api-요약)
9. [트러블슈팅 기록](#9-트러블슈팅-기록)
10. [포트폴리오 보완 내역 (2026-11-30)](#포트폴리오-보완-내역-2026-11-30)

---

## 1. 한눈에 보기

- **고객**: 카테고리 → 브랜드 → 상품 탐색, 옵션 선택 장바구니, 쿠폰·포인트 적용 주문, Toss 결제, 리뷰·신고, 찜, 입점사와 실시간 상담 채팅
- **입점사(VENDOR)**: 내 브랜드 상품·옵션 관리, 내 브랜드가 포함된 주문의 결제/배송 상태 처리, 고객 상담 응대, 매출 통계
- **관리자(ADMIN)**: 카테고리/브랜드/쿠폰 관리, 신고 처리(승인/반려 사유), 전체 주문·통계, 통계 즉시 집계
- **운영 품질**: DB 조회 없는 JWT 세션(30분 슬라이딩), 사용자 친화적 오류 코드, 커넥션 풀/OSIV 튜닝, 분산 락 쿠폰, 야간 배치 통계, CI

<p align="center">
<img src="docs/screenshots/chat-customer.png" width="48%" alt="고객 화면 — 상품·찜·상담 채팅">
<img src="docs/screenshots/chat-vendor.png" width="48%" alt="입점사 화면 — 주문 관리·상담 답변">
</p>

---

## 2. 아키텍처

### 시스템 구성

```mermaid
flowchart LR
    subgraph Client["Browser"]
        SPA["Vanilla JS SPA<br/>index.html · app.js · app.css<br/>(hash router, no build step)"]
    end

    subgraph App["Spring Boot 3.4 · :8080"]
        direction TB
        Static["Static Resources<br/>(same origin → CORS 불필요)"]
        Filter["JwtAuthFilter<br/>서명 검증 + Redis 세션 TTL 갱신<br/>(DB 조회 없음)"]
        WS["ChatWebSocketHandler<br/>/ws/chat"]
        subgraph Domain["Domain Layer"]
            direction LR
            U["user · auth"] ~~~ C["catalog<br/>category · brand<br/>product · option"]
            O["order · cart<br/>coupon · point"] ~~~ R["review · report<br/>wish · chat"]
        end
        Batch["Spring Batch<br/>일일 매출 집계 Job<br/>(00:00 스케줄)"]
        Ex["GlobalExceptionController<br/>{httpStatus, code, message}"]
    end

    subgraph Data["Infra"]
        MySQL[("MySQL 8<br/>HikariCP pool 30<br/>JPA · QueryDSL · MyBatis")]
        Redis[("Redis<br/>세션 · 블랙리스트 · refresh<br/>쿠폰 분산락 · 채팅 Pub/Sub · 히스토리")]
    end

    subgraph Ext["External"]
        Toss["Toss Payments"]
        S3["AWS S3<br/>(local: mock URL)"]
    end

    SPA -- "GET /" --> Static
    SPA -- "fetch JSON<br/>Bearer JWT" --> Filter --> Domain
    SPA -- "WebSocket" --> WS
    Domain --> MySQL
    Domain --> Redis
    WS <--> Redis
    Batch --> MySQL
    Domain -. "결제 승인/취소" .-> Toss
    Domain -. "이미지 업로드" .-> S3
    Domain --> Ex
```

### 요청 흐름 — 로그인 세션과 자동 로그아웃

```mermaid
sequenceDiagram
    participant B as Browser (SPA)
    participant F as JwtAuthFilter
    participant R as Redis
    participant S as Service / DB

    B->>S: POST /users/login
    S->>R: SET access_Token{token} TTL 30m · refresh token
    S-->>B: access + refresh JWT (uid, role, name 클레임)

    loop 매 API 요청
        B->>F: Authorization: Bearer access
        F->>F: 서명·만료 검증 (DB 조회 없음)
        F->>R: GET access_Token{token} → EXPIRE 30m 갱신
        alt 세션 있음
            F->>S: principal(uid, role) 로 진행
            S-->>B: 200
        else 30분 유휴로 세션 소멸
            F->>R: 블랙리스트 등록 · refresh 삭제
            F-->>B: 401 {code: SESSION_EXPIRED}
            B->>B: "30분 동안 활동이 없어 로그아웃되었습니다" 안내 카드
        end
    end

    B->>F: access 만료 (TOKEN_EXPIRED)
    B->>S: POST /users/refresh (single-flight)
    S-->>B: 새 access → 원 요청 1회 재시도
```

### 요청 흐름 — 입점사 상담 채팅 (다중 인스턴스 대응)

```mermaid
sequenceDiagram
    participant C as 고객 Browser
    participant A1 as App 1
    participant R as Redis
    participant A2 as App 2
    participant V as 입점사 Browser

    C->>A1: WS /ws/chat?token=&room=1 (브랜드 1)
    A1->>A1: HandshakeInterceptor: JWT + 세션 확인, 방을 1:{고객 id} 로 고정
    V->>A2: WS /ws/chat?token=&room=1:{고객 id}
    A2->>A2: VENDOR → 자기 브랜드의 고객별 방만 허용
    A1->>R: LRANGE chat:history:1:{고객 id} (최근 50개)
    A1-->>C: 히스토리 리플레이

    C->>A1: "배송 언제 되나요?"
    A1->>R: RPUSH chat:history:1:{고객 id} · HSET chat:rooms:1 · PUBLISH chat:room:1:{고객 id}
    R-->>A1: onMessage
    R-->>A2: onMessage (PatternTopic chat:room:*)
    A1-->>C: echo
    A2-->>V: 메시지 전달
    V->>A2: "내일 출고됩니다"
    A2->>R: PUBLISH
    R-->>A1: onMessage
    A1-->>C: 답변 수신
```

- **프론트를 백엔드와 같은 origin**에서 서빙 → CORS·빌드 도구·Node 없이 `./gradlew bootRun` 하나로 전체 데모
- 도메인 패키지 단위 구성: `user · auth · brand · category · product · cartitem · order · coupon · review · report · statistics · wish · chat · image`
- 결제는 Toss Payments 테스트 연동(`#/pay/{orderId}`), 이미지는 local 프로필에서 S3 대신 mock URL

---

## 3. 기능

| 영역 | 내용 |
|---|---|
| 회원 | 가입/로그인/탈퇴/재가입 구분(`EMAIL_DELETED`), 등급(ROOKIE→BRONZE→SILVER→GOLD)별 포인트 적립률, 관리자 셀프 가입 차단(로컬 시드만 허용) |
| 인증 | JWT Access + Refresh, 로그아웃 블랙리스트, 30분 유휴 시 자동 로그아웃, 탭 간 로그아웃 동기화 |
| 카탈로그 | 카테고리 → 서브카테고리 → 브랜드 → 상품 → 옵션, 페이지네이션, 상품 상태 |
| 장바구니·주문 | 옵션별 담기, 쿠폰(%) + 포인트 동시 적용, 단건/장바구니 주문, 상태 전이 규칙(고객은 취소/반품/교환 신청만, 결제·배송은 스태프만) |
| 결제 | Toss 결제 승인 → `PAYMENTCOMPLETED` 전이, 결제 생성·승인 콜백 멱등, 승인 금액 서버 대조 |
| 포인트 | 결제 완료 시 등급 적립률로 적립, 취소/반품 시 1회만 환급(멱등 플래그), 주문 총액 초과·잔액 부족 검증 |
| 쿠폰 | Redisson 분산 락 + AOP로 한정 수량 발급, 사용 쿠폰 제외 드롭다운, 내 쿠폰 내역 |
| 리뷰·신고 | 본인 리뷰만 수정/삭제, 별점 조회, 신고 → 관리자 승인/반려(사유) → 내 신고 내역 |
| 찜 | 상품 ♡ 토글, 찜 목록, 상품 삭제 시 연쇄 정리 |
| 상담 채팅 | (브랜드, 고객)별 1:1 채팅방, WebSocket + Redis Pub/Sub(다중 인스턴스 대응), 최근 50개 히스토리 리플레이, VENDOR는 자기 브랜드의 고객별 방 목록 |
| 백오피스 | 입점사 상품/옵션 관리, 주문 관리(ADMIN 전체 / VENDOR 자기 브랜드 포함 주문), 통계 탭 즉시 집계 |
| 통계 | Spring Batch 야간 집계(전날 주문) + MyBatis 조회, 브랜드×날짜 매출/수량 매트릭스 |
| 프론트 UX | 로딩 바, 오류 사유 카드(세션 만료/권한 없음), 모바일 ≤640px 2열 레이아웃, 페이지 제목 |

---

## 4. 기술적으로 집중한 부분

### 4-1. DB 조회 없는 JWT 세션 + 30분 슬라이딩 만료
- 기존: 필터에서 매 요청 사용자 조회 → 부하 시 커넥션 경합의 주범.
- 변경: 토큰에 `uid / role / name` 클레임을 넣고 **필터는 서명 검증만** 수행. 세션 존재 여부는 Redis 키(`TTL 30분`)로 확인하고 요청마다 TTL 갱신.
- 30분 동안 요청이 없으면 다음 요청에서 토큰을 **블랙리스트**에 넣고 refresh token을 삭제 → 강제 로그아웃. 로그아웃도 같은 블랙리스트 경로.
- 구버전 토큰(클레임 누락)은 500이 아니라 `INVALID_TOKEN` 401로 안전하게 거절.

### 4-2. 사용자가 이해할 수 있는 오류 응답
- 모든 오류는 `{httpStatus, code, message}`. 401은 **이유별 코드**로 나눔: `NO_TOKEN · TOKEN_EXPIRED(→자동 갱신) · SESSION_EXPIRED · LOGGED_OUT · INVALID_TOKEN`, 권한 부족은 403 `NO_AUTHORITY`.
- 프론트는 코드별 안내 카드(“30분 동안 활동이 없어 로그아웃되었습니다” 등)를 띄우고, `TOKEN_EXPIRED`는 **single-flight refresh**로 한 번만 갱신 후 원 요청을 재시도.

### 4-3. OSIV off + 필요한 곳에만 읽기 트랜잭션
- `spring.jpa.open-in-view=false`로 뷰 렌더링까지 커넥션을 쥐는 문제 제거.
- 그 대신 `LazyInitializationException`이 나는 **조회 메서드 5곳에만** `@Transactional(readOnly = true)`를 둠(주문 조회, 장바구니 조회). 쓰기 경로(주문 생성, 포인트 정산)는 기존 `@Transactional` 유지. 전 서비스 일괄 적용은 하지 않음.

### 4-4. 포인트 정산의 멱등성
- `Orders.pointSettled / pointRefunded` 플래그로 결제 완료 적립·취소 환급이 **상태 전이가 여러 번 호출돼도 1회만** 반영.
- 사용 포인트는 `totalPrice = max(0, 상품합 − 쿠폰 − 포인트)`로 주문 엔티티가 스스로 재계산.
- 잔액 변경(사용·적립·되돌리기) 전에 사용자 행을 `PESSIMISTIC_WRITE`(SELECT … FOR UPDATE)로 다시 읽어 동시 주문의 이중 사용·갱신 유실을 막음. H2 동시성 테스트로 검증.

### 4-5. 쿠폰 발급 동시성
- 4,000 동시 요청 / 발급 한도 10개 시나리오에서 `issuedCount` 꼬임 → **Redisson 분산 락을 AOP로 트랜잭션 바깥에서 선점**하고 내부에서 트랜잭션 시작. 통합 테스트로 재현·검증.

### 4-6. 실시간 상담 채팅
- `TextWebSocketHandler` + Redis `PatternTopic("chat:room:*")` 구독. 메시지는 Redis로 publish → 모든 서버 인스턴스가 해당 방 세션에 전달 → 수평 확장 가능.
- 방 키는 `{brandId}:{customerId}`. 핸드셰이크 인터셉터에서 JWT 검증 + Redis 세션 확인 후, **고객은 항상 자기 방으로 고정**, **VENDOR는 자기 브랜드의 고객별 방만** 허용(그 외 403).
- 히스토리는 Redis List(`chat:history:{room}`, 최근 50개)로 재접속 시 리플레이. 입점사 방 목록은 Redis Hash `chat:rooms:{brandId}`(고객 id → 이름).
- 세션은 `ConcurrentWebSocketSessionDecorator`로 감싸 Redis 리스너 스레드와 요청 스레드의 동시 전송을 직렬화.

### 4-7. QueryDSL 동적 조회
- 동적 조건을 Service가 아닌 `CustomRepository`로 이동, `Projections.constructor`로 필요한 컬럼만 DTO 프로젝션.
- QueryDSL 기본 path depth(2) 때문에 `orderItem.product.brand.user`가 null이 되는 문제 → 명시적 join으로 해결.

---

## 5. 성능 — 병목을 찾고 4배 개선

JMeter(`scripts/jmeter/run-ramp.sh`)로 스레드당 로그인 1회 후 “브랜드 둘러보기 → 장바구니 → 주문내역” 루프, 50 → 100 → 200 → 400 스레드 램프.

| 단계 | 결과 |
|---|---|
| 1차 (Hikari 10, OSIV on, 필터에서 DB 조회) | 200 스레드에서 커넥션 타임아웃 **259건**, 모든 요청이 커넥션 대기 → 병목 = **DB 커넥션 풀** |
| 2차 (Hikari 30, OSIV off, 읽기 트랜잭션 5곳) | 타임아웃 0, `LazyInitializationException` 잡아가며 범위 최소화 |
| 3차 (JWT 세션화: 필터 DB 조회 제거) | 혼합 시나리오 **~400–500 TPS** 플래토, 앱 CPU ~450% (bcrypt 로그인 ~22/s가 지배) |

- 결론: 단일 노트북 서버 기준 400 TPS 플래토는 서버 자원 한계이며, 애플리케이션 레벨 병목(커넥션 대기·필터 DB 조회)은 제거됨.
- 측정 결과는 `build/jmeter/` 에 저장.

---

## 6. 테스트 전략

| 종류 | 명령 | 내용 |
|---|---|---|
| 단위 (109) | `./gradlew test` | Mockito(+ 포인트 락 동시성 1건은 인메모리 H2), MySQL/Redis 불필요. 주문 상태 전이·소유권, 주문 항목 수정/삭제, 쿠폰 적용·락 키, 결제 멱등·금액 검증·취소 소유권, 브랜드/카테고리 권한, 관리자 가입 차단, 포인트 적립/환급 멱등, 찜 중복, 채팅 핸드셰이크 권한·Pub/Sub 라우팅, JWT 필터 세션, 통계 집계, 예외 응답 |
| 통합 | `./gradlew test -Pintegration` | MySQL/Redis 필요. 쿠폰 동시 발급 경합 |
| 계약 (391) | `python3 scripts/contract-test.py` | 서버 기동 후 **프론트가 실제로 읽는 필드/PK ↔ 백엔드 응답**을 전부 대조. 페이지네이션, 주문 관리, 찜, 포인트(적립·중복 적립 없음·사용·취소 환급 1회), 채팅(raw RFC6455 클라이언트로 핸드셰이크·권한·Pub/Sub·히스토리) |
| 부하 | `scripts/jmeter/run-ramp.sh [초] ["50 100 200 400"]` | 위 5장 |
| E2E | Playwright | 고객/입점사 두 컨텍스트로 찜 토글, 포인트 사용 주문(19,900 → 19,400원), 양방향 채팅, 모바일 390px 레이아웃 확인 |
| CI | `.github/workflows/ci.yml` | 푸시마다 단위 테스트 |

---

## 7. 실행 방법

```bash
brew services start redis                    # Redis 필수
cp src/main/resources/application-local.properties.example \
   src/main/resources/application-local.properties   # DB 비밀번호·JWT 시크릿·Toss 테스트 키 입력 (git 미추적)
./gradlew bootRun                            # http://localhost:8080 · API 문서 /swagger-ui.html
python3 scripts/seed-local.py                # 테스트 계정 + 카테고리/브랜드/상품 시드
python3 scripts/seed-stats.py                # (선택) 브랜드별 30일 mock 주문 → 통계 탭 즉시 확인
python3 scripts/reset-local.py --yes         # 로컬 DB/Redis 초기화
```

테스트 계정: `ADMIN@test.com` / `VENDOR@test.com` / `CUSTOMER@test.com` (비밀번호 `Passw0rd!`)

- 고객: 브랜드 둘러보기 → 상품 ♡ 찜 → 장바구니(쿠폰·포인트 입력) → 주문 → `#/pay/{orderId}` Toss 테스트 결제 → 리뷰/신고 → 우측 하단 💬 상담
- 입점사/관리자: 상단 `관리` 메뉴(카테고리 → 서브카테고리 → 브랜드 → 상품 → 옵션), `주문 관리`, `통계 > 이 날짜 집계`
- 프론트(`static/app.js`)만 고친 경우 `./gradlew processResources` 로 재배치(서버 재시작 불필요)

---

## 8. API 요약

| 도메인 | 엔드포인트 |
|---|---|
| 인증/회원 | `POST /users/signin` `POST /users/login` `POST /users/logout` `POST /users/refresh` `GET/PATCH /users` `POST /users/leave` |
| 카탈로그 | `GET /categories` `GET /sub-categories` `GET /brands` `GET /brands/{id}` `GET /products/brands/{brandId}` `GET /products/{id}` `GET /options/{id}` (스태프: `POST/PATCH/DELETE`) |
| 장바구니 | `POST /carts` `GET /carts/users` `PATCH/DELETE /carts/{id}` `POST /carts/{id}/apply-coupon` |
| 주문 | `POST /orders/carts {usePoint}` `POST /orders/single` `GET /orders/users` `GET /orders/{id}` `PATCH /orders` `GET /orders/manage` |
| 결제(Toss) | `GET /api/client-key` `POST /api/create` `POST /api/cancel` `GET /api/success` `GET /api/fail` |
| 쿠폰 | `POST /coupons` `GET /coupons` `GET /coupons/me` |
| 리뷰 | `POST /reviews/order-item/{orderItemId}` `GET /reviews/products/{productId}` `PATCH/DELETE /reviews/{id}` |
| 신고 | `POST /reports` `GET /reports/me` `GET /reports` `PATCH /reports/{id}/status` |
| 찜 | `GET /wishes` `POST/DELETE /wishes/{productId}` |
| 채팅 | `GET /chat/rooms` · WebSocket `/ws/chat?token=&room={brandId}:{customerId}` (고객은 `room={brandId}`도 가능) |
| 통계 | `GET /admin/statistics/sales` `GET /admin/statistics/count` `POST /admin/statistics/aggregate?date=` |

오류 응답 형식: `{ "httpStatus": "UNAUTHORIZED", "code": "SESSION_EXPIRED", "message": "30분 동안 활동이 없어 로그인 세션이 만료되었습니다. 다시 로그인해주세요." }` (`httpStatus`는 Spring `HttpStatus` enum 이름으로 직렬화)

전체 명세는 서버 기동 후 **Swagger UI** `http://localhost:8080/swagger-ui.html` (OpenAPI JSON: `/v3/api-docs`). 로그인 응답의 `accessToken`을 우측 상단 Authorize에 넣으면 인증 API도 바로 호출할 수 있습니다.

---

## 9. 트러블슈팅 기록

MVP1/MVP2 개발 과정에서 부딪힌 문제와 해결 과정은 별도 문서로 정리했습니다.

👉 **[docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md)**

- MVP1: QueryDSL DTO 프로젝션, 쿠폰 발급 Deadlock(비관적 락), 쿠폰 재고, Redis 토큰 관리
- MVP2: 연관관계 재설계(Category → SubCategory → Brand), 쿠폰 AOP 분산 락, BlackList/Refresh Token, Security 필터·SecurityContext 이슈

---

## 포트폴리오 보완 내역 (2026-11-30)

제출 전 점검에서 발견한 보안 이슈와 리뷰어가 바로 찾을 만한 빈틈을 최소 변경으로 메웠습니다.

### 추가·변경

| 항목 | 기술 | 이유 |
|---|---|---|
| API 문서(Swagger UI) | springdoc-openapi 2.7.0 (`springdoc-openapi-starter-webmvc-ui`) | 73개 엔드포인트를 README 표만으로 설명하기 어려움. 코드에서 명세를 자동 생성해 문서와 구현이 어긋나지 않음. Boot 3.4(Spring 6.2) 호환 버전으로 선택. `OpenApiConfig`에 JWT Bearer 인증 스킴 등록, `/swagger-ui/**`·`/v3/api-docs/**`는 화이트리스트 |
| 오류 응답 일관화 | `@RestControllerAdvice` | 깨진 JSON → 400, 경로 값 타입 불일치(`/orders/abc`) → 400, 404/405 등 프레임워크 예외 → 원래 상태 코드, 그 외 예외 → `INTERNAL_ERROR` 500. 모두 `{httpStatus, code, message}` 형태이며 500은 내부 메시지를 노출하지 않고 서버 로그에만 남김 |
| 요청 검증 누락 보완 | Bean Validation `@Valid` | `LoginRequestDto`·`LeaveRequestDto`·`SubCategoryRequestDto`에 제약 조건은 있었지만 컨트롤러에 `@Valid`가 없어 검증이 동작하지 않던 3곳 수정 |
| 로컬 설정 템플릿 | `application-local.properties.example` | 새로 클론한 사람이 어떤 키를 채워야 하는지 바로 알 수 있도록 |
| 단위 테스트 6개 추가 | JUnit5 · Mockito · MockMvc standalone | 결제 금액 위변조 거절, 남의 결제 취소 거절, 없는 결제키 404, 예외 핸들러 3종. 단위 테스트 87 → 93 |

### 보안 수정

- **결제 금액 위변조 검증**: Toss 승인 콜백(`/api/success`)의 `amount`는 클라이언트가 보내는 값인데 서버에 저장된 주문 금액과 대조하지 않고 그대로 승인 요청하고 있었습니다. 승인 전에 `Payment.amount`와 비교해 다르면 `PAYMENT_AMOUNT_MISMATCH`(400)로 거절합니다.
- **결제 취소 소유권 검사**: `/api/cancel`은 로그인만 하면 남의 `paymentKey`로 결제를 취소할 수 있었습니다. 주문 소유자만 취소하도록 기존 `EntityValidator.validateAndOrders`를 재사용했고, 없는 키는 NPE 대신 `NOT_FOUND_PAYMENT`(404)를 반환합니다.
- **결제 키 외부화**: 추적 중인 `application.properties`에 Toss 테스트 시크릿 키가 평문으로 있었습니다. `${TOSS_SECRET_KEY:}`·`${TOSS_CLIENT_KEY:}` 환경변수 참조로 바꾸고 실제 값은 git 미추적 `application-local.properties`로 옮겼습니다. 배포 워크플로(`main.yml`)가 이미 같은 이름의 환경변수를 내보내고 있어 그대로 연결됩니다.
- DB 비밀번호·JWT 시크릿은 처음부터 `application-local.properties`(git 미추적)에 있었고, 소스·스크립트에서 다른 하드코딩된 키는 발견되지 않았습니다.

### 알려진 한계

- **git 히스토리**: 초기 커밋(2025-01)에 로컬 DB 비밀번호·JWT 시크릿, 이후 커밋에 Toss 테스트 키가 남아 있습니다. 모두 로컬/테스트용 값이지만 저장소를 공개하기 전에 **Toss 테스트 키 재발급**을 권장합니다. 히스토리 재작성은 하지 않았습니다.
- 결제 승인 실패 시 `/api/success`는 결제 결과 페이지 대신 JSON 오류를 돌려줍니다(기존 동작 유지).
- 일부 DTO(쿠폰 생성, 옵션 수정, 장바구니 쿠폰 적용, refresh 요청)는 제약 조건 자체가 없어 서비스 계층 검증에 의존합니다.
- Toss 결제 취소는 주문 상태를 먼저 바꾼 뒤 외부 API를 호출하므로, 외부 호출이 실패하면 트랜잭션 롤백에 의존합니다. 외부 호출 결과 확인 후 상태 반영으로 바꾸는 것이 다음 개선 과제입니다.

### 2차 전체 점검

1차 보완 후 **저장소 전체를 다시 읽었습니다.** 범위는 `src/main/java` 235개, `src/main/resources` 11개(정적 프론트·템플릿·MyBatis 매퍼·설정·`sql/data.sql`), `src/test/java` 18개로 **총 264개 파일**입니다. 컨트롤러마다 엔드포인트별 인증·입력 검증·오류 경로를, 서비스마다 트랜잭션 경계·null 처리·동시성을 확인했습니다. 저장소 쿼리는 N+1·무제한 조회를, 엔티티는 cascade·orphan 설정을 봤습니다. README의 수치·기능·다이어그램·API 표도 코드와 하나씩 대조했습니다.

1차에서 바꾼 항목(Swagger, 예외 핸들러, `@Valid` 3곳, 결제 금액 대조, 결제 취소 소유권, Toss 키 외부화)은 모두 올바르다고 판단해 유지했습니다.

#### 수정한 항목

| 심각도 | 위치 | 문제 | 수정 (기술) |
|---|---|---|---|
| HIGH | `UserServiceImpl.create` | 회원가입 요청의 `role`을 그대로 저장해 누구나 **ADMIN으로 가입**할 수 있었음 | `app.signup.allow-admin`(기본 false)일 때 ADMIN 가입을 403 `ADMIN_SIGNUP_FORBIDDEN`으로 거절. 로컬 시드용으로 `application-local.properties.example`에만 true (Spring `@Value`) |
| HIGH | `BrandServiceImpl.update` | `PATCH /brands/{id}`가 역할만 확인해 **입점사가 남의 브랜드를 수정**하고 자기 브랜드를 `OPEN`으로 **셀프 승인**할 수 있었음 | 기존 `EntityValidator.validateBrandOwner` 재사용, 상태 변경은 관리자만, 보내지 않은 필드는 유지(PATCH 의미) |
| HIGH | `CategoryServiceImpl.update` | 권한 검사 없음 + `@Transactional` 없음(OSIV off라 변경이 저장되지도 않음) | 관리자 검사 + `@Transactional` |
| HIGH | 장바구니·주문 DTO 3종 | 수량에 음수·0 허용. 음수 수량 항목을 섞으면 **결제 금액을 깎을 수 있었음** | Bean Validation `@Positive` |
| HIGH | `OrderItemServiceImpl.delete` | 주문 항목 하나를 지우면 **주문 전체를 삭제**. 결제 후에도 가능 | 결제 전 주문만 허용, 해당 항목만 삭제하고 총액 재계산 (JPA orphan 제거) |
| MED | `OrderItemServiceImpl.update/findById` | 결제 후에도 수량 변경 가능, 변경해도 결제 금액 미갱신. 조회는 트랜잭션 없이 lazy 로딩 | 결제 전만 허용 + `calculateTotalPrice()`, 조회에 `@Transactional(readOnly = true)` |
| MED | `CouponLockAspect` | 락 키 식(`'lock:coupon:' + #id`)을 평가하지 않고 문자열 그대로 써서 **모든 쿠폰이 전역 락 하나를 공유**. 장바구니 쪽 식은 없는 파라미터명을 참조. 락·트랜잭션 순서가 정해지지 않아 커밋 전에 락이 풀릴 수 있었음 | SpEL(`MethodBasedEvaluationContext`)로 쿠폰별 키 평가, `@Order(LOWEST_PRECEDENCE - 1)`로 트랜잭션 바깥에서 락 획득·해제 (README 4-5장 설명이 이제 사실) |
| MED | `CouponServiceImpl.createCoupon` | 최대 수량을 비우면(프론트 안내는 "무제한") NPE 500, 중복 발급·한도 초과도 500 | 최대 수량 필수(400 `COUPON_MAX_COUNT_REQUIRED`, 프론트 입력도 required), 중복·한도는 기존 `DUPLICATED_COUPON`/`COUPON_OUT_OF_STOCK` 400 |
| MED | `CartItemCustomRepositoryImpl` | 쓰지 않는 옵션 left join 때문에 옵션이 여러 개인 상품은 **장바구니에 중복 표시** | 불필요한 join 제거 |
| MED | `UserServiceImpl.refreshAccessToken` | 만료·위조·빈 refresh token이 500 | `INVALID_REFRESH_TOKEN` 400 |
| MED | `TossPaymentsServiceImpl.approvePayment` | 승인 콜백 재전송 시 Toss 재호출·상태 재변경 (README의 "멱등"과 불일치) | 이미 `DONE`이면 즉시 반환 |
| MED | `ReportServiceImpl.createReport` | 신고자가 초기 상태(`RESOLVED` 등)를 직접 지정 가능 | 항상 `OPEN` |
| LOW | 주문·주문항목·장바구니 기간 조회 | 종료일 당일 데이터가 빠짐 (`<= 종료일 00:00`) | `< 종료일+1 00:00` |
| LOW | `ReviewUpdateDto` | 수정 시 별점 범위 검증 없음 | `@Min(1) @Max(5)` |
| LOW | `UserServiceImpl.leave` | 비밀번호가 틀려도 "이미 삭제된 회원" 오류 | `WRONG_PASSWORD` |
| LOW | `UserServiceImpl.logout`, `JwtProvider` | 액세스 토큰 원문을 로그에 기록 | 로그에서 토큰 제거 |
| LOW | `S3Uploader.removeNewFile` | 성공/실패 로그 메시지가 뒤바뀜 | 교정 |

README도 코드와 맞췄습니다. 엔드포인트 수는 79개에서 실제 HTTP 73개와 WebSocket 1개로 고쳤습니다. 등급명은 ROOKIE→BRONZE→SILVER→GOLD로 바꾸고, 기능 표의 '주소'와 '재고 차감'은 실재하지 않아 지웠습니다. 결제 성공 콜백 경로를 `/api/success`로, 세션 키를 `access_Token{token}`으로 바로잡았습니다. 오류 응답 예시의 `httpStatus`는 enum 이름으로 직렬화되므로 `"UNAUTHORIZED"`로 표기했습니다.

테스트 10개를 추가하거나 보강해 단위 테스트가 93개에서 **103개**가 됐고 전부 통과합니다. 추가 범위는 주문 항목 3, 브랜드·카테고리 권한 3, 쿠폰 락 키 1(Spring auto-proxy로 검증), 관리자 가입·refresh 오류 2, 승인 멱등 1입니다.

#### 남은 권장 사항

| 심각도 | 위치 | 내용 |
|---|---|---|
| MED | `ProductServiceImpl.deleteProduct` | 상품 삭제가 다른 사용자의 **주문 항목까지 삭제**해 주문 이력과 결제 금액이 어긋나고, 그 상품이 담긴 장바구니가 있으면 FK 오류가 납니다. 상태를 `UNAVAILABLE`로 바꾸는 soft delete를 권장합니다 |
| MED | `ReviewServiceImpl.createReview` | 결제 전 주문 항목에도 리뷰를 쓸 수 있고, 같은 항목에 중복 리뷰를 쓸 수 있습니다 |
| MED | `CouponServiceImpl.createCoupon` | 특정 브랜드 쿠폰의 대상 브랜드 소유권을 확인하지 않아 입점사가 남의 브랜드 쿠폰 수량을 차감할 수 있습니다 |
| LOW | `TossPaymentsServiceImpl.cancelPayment` | 주문 상태를 먼저 바꾼 뒤 외부 API를 호출하며, 이미 취소된 결제도 다시 취소를 요청합니다 (1차에서 기록한 한계와 같음) |
| LOW | `ProductCustomRepositoryImpl` | `categoryId`·`status` 검색 조건을 받지만 적용하지 않습니다 |
| LOW | `ProductRequestDto` | 가격 하한과 상태 필수 검증이 없어 상태가 null인 상품이 생기면 장바구니 담기에서 NPE가 납니다 |
| LOW | `OrderCustomRepositoryImpl`, `CartItemCustomRepositoryImpl`, `CouponServiceImpl.findAvailable` | 페이지당 사용자·항목·상품 lazy 로딩으로 N+1이 발생합니다 (페이지 크기로 제한되지만 fetch join이나 batch size를 권장합니다) |
| LOW | 설정 | `RedisConfig`의 호스트가 `localhost`로 고정돼 배포 워크플로의 `REDIS_HOST`가 쓰이지 않습니다. `spring.jpa.show-sql=true`가 기본값이고, Swagger UI가 운영에서도 공개됩니다 |
| LOW | 채팅 핸드셰이크 | 토큰이 `?token=` 쿼리로 전달돼 접근 로그에 남을 수 있습니다 (브라우저 WebSocket 제약). 짧은 수명의 일회용 티켓 발급을 권장합니다 |

위 표에서 3차에 수정한 항목(채팅 방 분리, 포인트 동시성, 결제 완료 주문 취소, 탈퇴 후 토큰, WebSocket 동시 전송, `UrlGet`, `sql/data.sql`)은 지웠습니다. 남은 행은 아직 수정하지 않은 항목입니다.

### 3차 심층 수정 (2026-12-02)

2차 점검의 권장 사항 중 설계 변경이 필요한 HIGH/MED 항목을 실제로 고쳤습니다. 단위 테스트는 103개에서 **109개**가 됐고 전부 통과합니다.

| 심각도 | 위치 | 수정 (기술) |
|---|---|---|
| HIGH | `chat/*`, `app.js` | **룸 키 재설계.** 방을 브랜드 단위에서 `{brandId}:{customerId}` 단위로 나눴습니다. 핸드셰이크에서 고객은 `room={brandId}`만 보내도 자기 방으로 고정되고, 다른 고객 id가 든 키는 403입니다. 입점사는 자기 브랜드의 `{brandId}:{customerId}`만, 관리자는 아무 방이나 들어갑니다. 고객이 처음 말을 걸면 Redis Hash `chat:rooms:{brandId}`에 기록하고, `GET /chat/rooms`는 입점사·관리자에게 고객별 방을 최근 대화 순으로 돌려줍니다. WebSocket + Redis Pub/Sub 흐름은 그대로입니다 |
| MED | `PointService` | **비관적 락.** 사용·적립·되돌리기 전에 `EntityManager.refresh(user, PESSIMISTIC_WRITE)`로 사용자 행을 FOR UPDATE로 다시 읽습니다. 이미 읽어 둔 엔티티도 최신 잔액으로 덮어쓰고, 같은 트랜잭션에서 이미 잠갔으면 다시 읽지 않습니다. 세 호출 경로(주문 생성, 상태 변경, Toss 승인·취소)가 모두 이 서비스를 거치므로 한 곳에서 막힙니다 |
| MED | `OrdersServiceImpl.updateOrder` | **기존 Toss 취소 재사용.** Toss 결제가 `DONE`인 주문을 고객이 `CANCEL`하면 같은 트랜잭션에서 `TossPaymentsService.cancelPayment`를 호출합니다. Toss 환불, 주문 `RETURN`(취소 완료), 포인트 되돌리기가 한 번에 일어나고 Toss 호출이 실패하면 전부 롤백됩니다. 관리자·입점사가 `DONE` 결제 주문을 `CANCEL`/`RETURN`으로 바꾸려 하면 400 `PAID_ORDER_REFUND_REQUIRED`입니다 |
| MED | `UserServiceImpl.leave` | **Redis 블랙리스트.** 탈퇴 시 로그아웃과 같은 방식으로 현재 액세스 토큰을 남은 수명만큼 블랙리스트에 넣고 세션 키와 refresh token을 지웁니다 |
| MED | `ChatWebSocketHandler` | 세션을 `ConcurrentWebSocketSessionDecorator`(전송 제한 5초, 버퍼 64KB)로 감싸 방에 등록합니다. Redis 리스너 스레드와 요청 스레드가 동시에 보내도 전송이 직렬화됩니다 |
| LOW | `address/UrlGet`, `sql/data.sql` | 하드코딩된 주소 API 승인키가 든 미사용 엔드포인트와, 평문 비밀번호가 든 로드되지 않는 옛 시드를 삭제했습니다 |

추가한 테스트는 6개입니다. 포인트 동시 사용 1(H2, 5개 스레드), 결제 완료 주문 취소 2, 탈퇴 토큰 폐기 1, 채팅 방 목록·인덱스 1, WebSocket 데코레이터 1입니다. 채팅 핸드셰이크 테스트는 새 방 규칙으로 바꿨습니다. 포인트 동시성 테스트는 락 호출을 빼면 5건이 모두 성공해 실패하는 것을 확인했습니다.

#### 운영자가 알아야 할 동작 변경

- **채팅 방 키 형식이 바뀌었습니다.** 기존 브랜드 공용 히스토리 `chat:history:{brandId}`는 더 이상 어느 화면에도 노출되지 않습니다. 여러 고객의 대화가 섞여 있어 새 방으로 옮기지 않았습니다. 필요하면 `redis-cli --scan --pattern 'chat:history:*'` 결과 중 콜론이 하나뿐인 키를 지우면 됩니다.
- 입점사·관리자 방 목록에는 3차 배포 이후 고객이 먼저 말을 건 방만 나옵니다. 입점사가 고객 없이 브랜드 방(`room={brandId}`)에 들어가는 것은 이제 403입니다.
- **결제 완료 주문의 고객 취소는 즉시 환불됩니다.** 버튼 이름이 '취소 신청'에서 '결제 취소(환불)'로 바뀌었고, 결과 상태는 `CANCEL`이 아니라 `RETURN`(취소 완료)입니다. 이전에 환불 없이 `CANCEL`된 결제 완료 주문은 관리자가 `RETURN`으로 바꿀 수 없으므로 Toss 콘솔에서 직접 환불해야 합니다.
- 테스트 의존성에 `com.h2database:h2`(testRuntimeOnly)를 추가했습니다. 운영 런타임에는 포함되지 않습니다.
- 탈퇴 시 폐기되는 것은 요청에 쓴 액세스 토큰과 refresh token입니다. 다른 기기의 액세스 토큰은 서버가 사용자별로 찾을 방법이 없어 30분 유휴 만료까지 남지만, refresh token이 없어 연장되지 않습니다.
