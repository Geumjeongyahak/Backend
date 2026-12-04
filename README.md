# 금정야학 API

금정열린배움터 교육 봉사 관리 시스템 백엔드 API입니다. 수업 일정, 출석, 요청 처리, 자료/게시글, 사용자 권한을 Spring Boot 기반으로 제공합니다.

## Quick Start

```bash
cp .env-example .env
./gradlew test
./gradlew bootRun
```

- Java 21+
- 로컬 테스트 DB: H2
- dev/prod DB: PostgreSQL
- Swagger UI: `http://localhost:8080/swagger-ui.html`

로컬에서 앱과 PostgreSQL을 함께 띄울 때:

```bash
make up-local
make logs-local
make down-local
```

## Architecture

```mermaid
flowchart TB
    subgraph edge["Client Edge"]
        Client["Frontend client"]
        Swagger["Swagger UI"]
    end

    subgraph api["Spring Boot API"]
        Security["Spring Security and JWT"]
        Controller["Controller and DTO"]
        Service["Domain service"]
        Event["ApplicationEvent"]
        Repository["Spring Data repository"]
    end

    subgraph data["Data and Operations"]
        DB[("PostgreSQL or H2")]
        Actuator["Spring Actuator"]
        Monitoring["Cloud Monitoring via Ops Agent"]
    end

    Client --> Security --> Controller --> Service --> Repository --> DB
    Swagger --> Controller
    Service -. publish .-> Event
    Event -. handle .-> Service
    Actuator --> Monitoring

    classDef edgeStyle fill:#e7f5ff,stroke:#1971c2,color:#0b3558
    classDef apiStyle fill:#e5dbff,stroke:#5f3dc4,color:#2b165c
    classDef dataStyle fill:#fff4e6,stroke:#e67700,color:#5f3200
    class Client,Swagger edgeStyle
    class Security,Controller,Service,Event,Repository apiStyle
    class DB,Actuator,Monitoring dataStyle
```

```text
src/main/java/geumjeongyahak/
├── common/          # advice, config, event, exception, security, validation
└── domain/          # auth, users, classroom, student, subject, lesson, request...
```

도메인 간 직접 호출은 피하고 Spring `ApplicationEvent`로 통신합니다.

## Docs

- [Docs index](docs/README.md)
- [PRD](docs/prd.md)
- [Tech spec](docs/tech_spec.md)
- [Data model](docs/data_model.md)
- [API docs](docs/api/README.md)
- [API guide](docs/api-spec/api_spec.md)
- [Error codes](docs/error_codes.md)
- [Deployment runbook](docs/deployment/deploy.md)
- [작업 흐름 (하네스 v2)](harness/v2/2026-08-08/README.md)

## Deployment

dev/prod 배포는 GCE App VM + DB VM 구성입니다. App VM은 Spring Boot `bootJar` + systemd, DB VM은 apt PostgreSQL + systemd를 사용합니다. 운영 상세 절차는 [deploy runbook](docs/deployment/deploy.md)을 기준으로 합니다.

관측성은 각 VM의 Google Cloud Ops Agent가 localhost의 Actuator(`9090`)·PostgreSQL exporter(`9187`) 핵심 지표를 Cloud Monitoring으로 보내고, App WARN/ERROR 로그를 Cloud Logging에 30일 보관합니다. Tailscale은 운영자 접근용으로 App VM만 붙이며 DB VM은 private IP만 가집니다. 자세한 것은 [Tailscale 운영 접근과 Cloud 관측성](docs/deployment/tailscale-observability-deploy.md)을 봅니다.

```mermaid
flowchart LR
    Work["feature or fix branch"] --> Checks["status and tests"]
    Checks --> Dev["dev branch"]
    Dev --> DevDeploy["deploy-dev.yml"]
    DevDeploy --> DevApp["dev App GCE"]
    Dev --> PR["PR from dev to main"]
    PR --> Main["main branch"]
    Main --> ProdDeploy["deploy-prod.yml"]
    ProdDeploy --> ProdApp["prod App GCE"]
    Main --> Tag["annotated tag v0.0.1"]

    classDef branch fill:#e7f5ff,stroke:#1971c2,color:#0b3558
    classDef action fill:#e5dbff,stroke:#5f3dc4,color:#2b165c
    classDef env fill:#d3f9d8,stroke:#2f9e44,color:#103b1a
    classDef release fill:#ffe8cc,stroke:#d9480f,color:#5c2500
    class Work,Dev,Main branch
    class Checks,PR,DevDeploy,ProdDeploy action
    class DevApp,ProdApp env
    class Tag release
```

v0.0.1 릴리스 흐름:

```bash
git status --short
./gradlew test
git push origin dev
# open PR: dev -> main, merge after review
git checkout main
git pull --ff-only
git tag -a v0.0.1 -m "v0.0.1"
git push origin v0.0.1
```

## 권한 체계

### 기본 역할

| 역할 | Authority | 설명 |
|------|-----------|------|
| ADMIN | ROLE_ADMIN | 관리자 - 시스템 전체 관리, 요청 승인/거절 |
| MANAGER | ROLE_MANAGER | 매니저 - 중간 관리자 |
| VOLUNTEER | ROLE_VOLUNTEER | 봉사자 - 수업 진행, 출결 관리, 요청 생성 |
| GUEST | ROLE_GUEST | 게스트 - 제한적 접근 |

기본 역할은 위 넷이 전부입니다 (`RoleType`). **한 사용자는 역할을 하나만 갖습니다**
(`User.role` 단일 필드). 전부 `ROLE_` prefix가 붙습니다 (`hasRole('ADMIN')`).

세밀한 접근 제어는 아래 권한 코드가 담당하며, 사용자별 예외 권한은 `user_permissions`,
부서 단위 권한은 `department_permissions`로 부여합니다.

### 세밀 권한

역할과 별개로 `PermissionCode`가 `resource:action:target` 형태의 권한을 표현합니다.

| 자리 | Enum | 값 |
|------|------|-----|
| resource | `ResourceType` | channel, subject, student, department, lesson, daily_schedule, user, absence_request, purchase_request, vendor, event, teacher_application, lesson_exchange_request |
| action | `ActionType` | read, write, grant, manage, review |
| target | - | `*` (global) 또는 대상 ID |

```java
@PreAuthorize("hasAuthority('user:manage:*')")
@PreAuthorize("hasAuthority('subject:write:*')")
```

등록되지 않은 resource·action 조합은 `PermissionRegistry.validate`가 거절합니다.

## 개발 컨벤션

### 커밋 메시지

```
<type>(<scope>): <subject>
```

- **Type**: `feat`, `fix`, `docs`, `style`, `refactor`, `test`, `chore`
- **Scope**: 도메인 폴더 이름을 하이픈으로 (`purchase_request` → `purchase-request`)

```
feat(lesson): 수업 캘린더 조회 API 추가
fix(auth): 로그인 시 세션 만료 오류 수정
feat(purchase-request): 품의 단계 영수증 관리 API 추가
```

### 브랜치 전략

```
main
 └── dev
      ├── feat/{issue-number}-{slug}     [FEAT] 이슈
      ├── fix/{issue-number}-{slug}      [FIX] 이슈
      └── docs/{issue-number}-{slug}

main
 └── hotfix/{slug}                       긴급 프로덕션 수정만
```

통합 브랜치는 `dev`입니다. 기능 브랜치 접두사는 `feat/`입니다.

### Issue · PR

- 이슈 제목 `[FEAT] …` / `[FIX] …`, 라벨 `enhancement` / `bug`
- **PR 제목은 이슈 제목을 그대로** 씁니다. base는 `dev`입니다

자세한 것은 [개발 컨벤션](docs/convention/convention.md)을 봅니다.
