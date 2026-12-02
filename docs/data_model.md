# 데이터 모델 설계 명세서

## 1. 개요

### 1.1 목적
- 프로젝트의 데이터 구조와 관계를 정의
- 데이터베이스 설계의 기초 자료 제공
- 개발팀 간 데이터 구조 공유 및 일관성 확보

### 1.2 범위
- 비즈니스 요구사항에 따른 엔티티 정의
- 엔티티 간 관계 설정
- 데이터 유형 및 제약조건 명시

### 1.3 참조 문서
- [PRD (Product Requirements Document)](./prd.md)
- [API 흐름 문서](./api-spec/api_spec.md)
- [도메인별 API 문서](./api/README.md)
- [기술 명세서](./tech_spec.md)
- [에러 코드 문서](./error_codes.md)

## 2. 데이터 모델 아키텍처

### 2.1 엔티티 관계 요약

#### 1:N 관계

| 부모 엔티티 | 자식 엔티티 | FK 필드 | 설명 |
|-------------|-------------|---------|------|
| Users | User Roles | user_id | 사용자별 역할 |
| Classrooms | Subjects | class_id | 분반별 과목 |
| Subjects | Lessons | subject_id | 과목별 수업 |
| Users | Subjects | teacher_id | 봉사자가 담당하는 과목 |
| Users | Lessons | teacher_id | 봉사자가 진행하는 수업 |
| Classrooms | Users | classroom_id | 사용자 대표 분반 |
| Daily Schedules | Absence Requests | daily_schedule_id | 하루 일정별 결석 요청 |
| Meeting Records | Meeting Attendances | meeting_record_id | 교학회의 회차별 출석 |
| Users | Meeting Attendances | volunteer_id | 사용자별 교학회의 출석 |
| Lesson Exchange Requests | Lesson Exchange Proposals | request_id | 교환 요청별 제안 |
| Classrooms | Purchase Requests | classroom_id | 분반별 기자재 구입 요청 |
| Departments | Purchase Requests | department_id | 부서별 기자재 구입 요청 |
| Purchase Requests | Purchase Request Items | purchase_request_id | 구입 요청별 품목 |
| Purchase Requests | Purchase Request Payment Transactions | purchase_request_id | 구입 요청별 구매 완료 거래 |
| Vendors | Purchase Request Payment Transactions | vendor_id | 구매 완료 거래의 거래처 |
| Purchase Requests | Purchase Request Proposals | purchase_request_id | 구입 요청별 품의 정보 |
| Purchase Request Proposals | Proposal Budgets/Items/Receipts/Approval Lines | proposal_id | 품의 예산·품목·영수증·결재선 |
| Vendors | Vendor Balance Histories | vendor_id | 거래처 충전/차감 이력 |
| Users | 각종 요청들 | requested_by | 요청자 |
| Users | 각종 요청들 | approval_by | 승인자 |
| Files | Post Files | file_id | 게시글 이미지 파일 |
| Files | Post Attachments | file_id | 게시글 첨부 파일 |
| Files | Purchase Request Payment Transactions | receipt_file_id | 구매 완료 거래 영수증 파일 |
| Files | Purchase Request Proposal Receipts | file_id | 품의 단계 영수증 파일 |

#### 1:1 관계

| 엔티티 A | 엔티티 B | FK 필드 | 설명 |
|----------|----------|---------|------|
| Classrooms | Users | homeroom_classroom_id | 분반별 담임 업무분장, 분반당 최대 한 명 |

#### N:M 관계

| 엔티티 A | 엔티티 B | 조인 테이블 | 설명 |
|----------|----------|-------------|------|
| Students | Classrooms | student_classrooms | 학생 분반 소속 |
| Students | Subjects | student_enrollments | 학생 과목 등록 |

### 2.2 ERD 다이어그램

```mermaid
erDiagram
    %% 사용자 및 권한 관리
    users ||--o{ user_permissions : "has"
    departments ||--o{ department_permissions : "grants by role"
    departments ||--o{ users : "has members"
    classrooms ||--o{ users : "represents"
    classrooms o|--o| users : "homeroom assignment"

    %% 분반 및 과목
    classrooms ||--o{ subjects : "contains"
    users ||--o{ subjects : "teaches"

    %% 수업
    subjects ||--o{ lessons : "generates"
    users ||--o{ lessons : "conducts"

    %% 교학회의 출석
    meeting_records ||--o{ meeting_attendances : "has"
    users ||--o{ meeting_attendances : "registers"

    %% 학생 관련
    students ||--o{ student_classrooms : "belongs to"
    classrooms ||--o{ student_classrooms : "has"
    students ||--o{ student_enrollments : "enrolls"
    subjects ||--o{ student_enrollments : "has"
    %% 요청들
    daily_schedules ||--o{ absence_requests : "has"
    users ||--o{ lesson_exchange_requests : "requests"
    lesson_exchange_requests ||--o{ lesson_exchange_proposals : "has"
    users ||--o{ lesson_exchange_proposals : "proposes"
    classrooms ||--o{ purchase_requests : "has"
    departments ||--o{ purchase_requests : "requests"
    vendors ||--o{ vendor_balance_histories : "has"
    purchase_requests ||--o{ purchase_requests_items : "has"
    purchase_requests ||--o{ purchase_request_payment_transactions : "reports"
    vendors ||--o{ purchase_request_payment_transactions : "paid to"
    purchase_request_payment_transactions ||--o{ purchase_request_payment_transaction_item_names : "contains"
    purchase_requests ||--o| purchase_request_proposals : "has"
    departments ||--o{ purchase_request_proposals : "requested by"
    purchase_request_proposals ||--o| purchase_request_proposal_budgets : "has"
    purchase_request_proposals ||--o{ purchase_request_proposal_items : "contains"
    purchase_request_proposals ||--o{ purchase_request_proposal_receipts : "attaches"
    purchase_request_proposals ||--o{ purchase_request_proposal_approval_lines : "defines"
    files ||--o{ post_files : "used as image"
    files ||--o{ post_attachments : "used as attachment"
    files ||--o{ purchase_request_payment_transactions : "used as receipt"
    files ||--o{ purchase_request_proposal_receipts : "used as proposal receipt"

    %% 엔티티 정의
      users {
          bigint id PK
          varchar name
          varchar primary_email UK
          varchar phone_number
          varchar role
          bigint department_id FK
          bigint classroom_id FK
          bigint homeroom_classroom_id FK
          boolean is_deleted
          timestamp deleted_at
      }

    user_permissions {
        bigint id PK
        bigint user_id FK
        varchar permission_code
    }

    department_permissions {
        bigint id PK
        bigint department_id FK
        varchar role_type
        varchar permission_code
    }

    classrooms {
        bigint id PK
        varchar name
        varchar type
    }

    students {
        bigint id PK
        varchar name
        varchar phone_number
    }

    student_classrooms {
        bigint id PK
        bigint student_id FK
        bigint classroom_id FK
        boolean is_deleted
    }

    subjects {
        bigint id PK
        bigint class_id FK
        bigint teacher_id FK
        varchar name
        date start_at
        date end_at
    }

    lessons {
        bigint id PK
        bigint subject_id FK
        bigint teacher_id FK
        date date
        time start_time
        time end_time
        varchar status
        text note
    }

    student_enrollments {
        bigint id PK
        bigint student_id FK
        bigint subject_id FK
    }

    absence_requests {
        bigint id PK
        bigint daily_schedule_id FK
        bigint requested_by FK
        varchar title
        text reason
        timestamp expires_at
        varchar status
        timestamp approval_at
        bigint approval_by FK
        text note
    }

    lesson_exchange_requests {
        bigint id PK
        date lesson_date
        bigint requested_by FK
        varchar title
        varchar status
    }

    lesson_exchange_proposals {
        bigint id PK
        bigint request_id FK
        bigint proposed_by FK
        varchar proposal_type
        varchar status
    }

    purchase_requests {
        bigint id PK
        bigint classroom_id FK
        bigint department_id FK
        bigint requested_by FK
        varchar payment_type
        varchar title
        text content
        bigint total_price
        varchar status
        timestamp approval_at
        bigint approval_by FK
        timestamp purchased_at
        text note
        boolean is_deleted
        timestamp deleted_at
    }

    purchase_requests_items {
        bigint id PK
        bigint purchase_request_id FK
        varchar name
        text reason
        integer quantity
    }

    purchase_request_payment_transactions {
        bigint id PK
        bigint purchase_request_id FK
        bigint vendor_id FK
        bigint amount
        varchar payment_method
        uuid receipt_file_id FK
    }

    purchase_request_payment_transaction_item_names {
        bigint transaction_id FK
        integer sort_order
        varchar item_name
    }

    purchase_request_proposals {
        bigint id PK
        bigint purchase_request_id FK,UK
        varchar proposal_title
        varchar resolution_title
        date completion_date
        text overview
        varchar policy_project
        varchar unit_project
        varchar detail_project
        bigint request_department_id FK
        date proposal_date
        bigint proposal_amount
        varchar payment_account
    }

    purchase_request_proposal_budgets {
        bigint id PK
        bigint proposal_id FK,UK
        varchar item_category
        varchar custom_item_category
        varchar calculation_detail
        varchar custom_calculation_detail
    }

    purchase_request_proposal_items {
        bigint id PK
        bigint proposal_id FK
        text content
        varchar specification
        integer quantity
        bigint estimated_unit_price
        integer sort_order
    }

    purchase_request_proposal_receipts {
        bigint id PK
        bigint proposal_id FK
        uuid file_id FK
        integer sort_order
        boolean is_deleted
        timestamp deleted_at
    }

    purchase_request_proposal_approval_lines {
        bigint id PK
        bigint proposal_id FK
        varchar line_type
        varchar position
        varchar name
        integer sort_order
    }

    vendors {
        bigint id PK
        varchar name
        text description
        bigint balance
        boolean is_active
    }

    vendor_balance_histories {
        bigint id PK
        bigint vendor_id FK
        varchar type
        bigint amount
        bigint balance_after
        text memo
        uuid receipt_file_id FK
        bigint purchase_request_id FK
        bigint created_by FK
        timestamp occurred_at
    }

    files {
        uuid id PK
        varchar storage_key
        varchar bucket
        varchar public_url UK
        varchar original_name
        varchar content_type
        bigint file_size
        varchar ext
        boolean is_google_drive
        boolean is_deleted
        timestamp deleted_at
    }
```

## 3. 엔티티 정의

### 3.1 사용자 (Users)

금정야학 플랫폼 서비스를 관리 혹은 이용하는 사용자입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 사용자 고유 ID |
| name | VARCHAR(50) | NOT NULL | 사용자 실명 |
| primary_email | VARCHAR(100) | UNIQUE, NULL | 사용자 기본 이메일 |
| phone_number | VARCHAR(20) | NULL | 전화번호 |
| profile_image_url | VARCHAR(255) | NULL | 프로필 이미지 URL |
| role | VARCHAR(20) | NOT NULL | 사용자 기본 역할 |
| department_id | BIGINT | FOREIGN KEY, NULL | 부서 업무분장 ID |
| classroom_id | BIGINT | FOREIGN KEY, NULL | 대표 분반 ID |
| homeroom_classroom_id | BIGINT | FOREIGN KEY, UNIQUE, NULL | 담임 업무분장 분반 ID |
| resident_registration_number_prefix | VARCHAR(6) | NULL | 생년월일 변환용 주민등록번호 앞자리 |
| teacher_start_at | DATE | NULL | 교원 활동 시작일 |
| teacher_end_at | DATE | NULL | 교원 활동 종료일 |
| is_deleted | BOOLEAN | NOT NULL, DEFAULT FALSE | 계정 비활성화 여부 |
| deleted_at | TIMESTAMP | NULL | 계정 비활성화 처리 시각 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

**업무분장 제약:**

- `department_id`와 `homeroom_classroom_id`는 동시에 지정할 수 없습니다.
- `homeroom_classroom_id`는 UNIQUE이므로 한 분반에는 담임을 한 명만 지정할 수 있습니다.
- `classroom_id`는 대표 분반이며 업무분장과 독립적입니다.
- 담임으로 배정된 분반은 삭제할 수 없습니다.

### 3.2 역할 (RoleType)

사용자의 기본 역할은 `users.role` 컬럼에 저장되며, `RoleType` Enum으로 관리됩니다.

**역할 목록:**
- `ADMIN`: 관리자
- `MANAGER`: 매니저
- `VOLUNTEER`: 봉사자
- `GUEST`: 게스트

**Spring Security 권한 매핑:**
- 모든 역할은 `ROLE_` prefix를 가진 권한으로 매핑됩니다.
- 예: `ADMIN` -> `ROLE_ADMIN`, `MANAGER` -> `ROLE_MANAGER`, `VOLUNTEER` -> `ROLE_VOLUNTEER`

### 3.3 사용자 직접 권한 (user_permissions)

역할 및 부서 권한 외에 사용자별로 수동 부여한 예외 권한을 관리하는 테이블입니다.
ADMIN이 특정 사용자에게 직접 권한을 부여해야 할 때 사용하며, 사용자 상세 응답에서는 `source=MANUAL`로 표시됩니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| user_id | BIGINT | FOREIGN KEY, NOT NULL | 사용자 ID |
| permission_code | VARCHAR(100) | NOT NULL | 권한 코드 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

### 3.4 부서 직책별 권한 (department_permissions)

부서와 부서 내 직책에 따라 자동 적용되는 권한을 관리하는 테이블입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| department_id | BIGINT | FOREIGN KEY, NOT NULL | 부서 ID |
| role_type | VARCHAR(20) | NOT NULL | 부서 직책 유형 (`MEMBER`, `MANAGER`) |
| permission_code | VARCHAR(100) | NOT NULL | 권한 코드 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

**정책:**
- 같은 부서, 같은 직책, 같은 권한 코드는 중복 저장할 수 없습니다.
- `role_type=MEMBER` 권한은 해당 부서 소속 `VOLUNTEER`, `MANAGER`에게 적용됩니다.
- `role_type=MANAGER` 권한은 해당 부서 소속 `MANAGER`에게 추가 적용됩니다.
- 사용자 상세 응답에서는 `source=MEMBER` 또는 `source=MANAGER`로 표시됩니다.

### 3.5 분반(classrooms)

분반을 관리하는 엔티티입니다. 관리자가 추가 및 수정을 관리합니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| name | VARCHAR(50) | NOT NULL | 분반 이름 |
| type | VARCHAR(20) | NOT NULL | 주중반, 주말반 등 |
| description | TEXT | NULL | 추가 정보 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

### 3.6 학생 (students)

학생을 관리하는 엔티티입니다. 현재로서는 관리자가 추가 및 등록을 관리합니다. 학생은 `student_classrooms`를 통해 0개 이상의 분반에 소속될 수 있습니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| name | VARCHAR(50) | NOT NULL | 학생 이름 |
| phone_number | VARCHAR(20) | NULL | 학생 전화번호 |
| description | TEXT | NULL | 추가 정보 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |


### 3.7 학생 분반 소속 (student_classrooms)

학생과 분반의 소속 관계를 관리하는 엔티티입니다. 같은 학생-분반 조합은 하나의 행으로 관리하며, 해제 시 `is_deleted`를 사용하는 soft delete 방식을 따릅니다. 해제된 동일 관계를 다시 추가하면 기존 행을 활성화합니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| student_id | BIGINT | FOREIGN KEY, NOT NULL | 학생 ID |
| classroom_id | BIGINT | FOREIGN KEY, NOT NULL | 분반 ID |
| is_deleted | BOOLEAN | NOT NULL, DEFAULT FALSE | 삭제 여부 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |


### 3.8 과목(subjects)

학생이 수업할 과목입니다. 학생과 봉사에 대한 협의 후 관리자가 추가 및 수정을 관리합니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| class_id | BIGINT | FOREIGN KEY | 분반 ID |
| teacher_id | BIGINT | FOREIGN KEY | 선생님 ID |
| start_at | DATE | NOT NULL | 과목 시작일 |
| end_at | DATE | NOT NULL | 과목 종료일 |
| day_of_week | VARCHAR(20) | NOT NULL | 요일 |
| start_time | TIME | NOT NULL | 시작 시간 |
| end_time | TIME | NOT NULL | 종료 시간 |
| period | INT | NOT NULL | 수업 시간 |
| name | VARCHAR(50) | NOT NULL | 과목 이름 |
| description | TEXT | NULL | 추가 정보 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |


### 3.9 수업 (lessons)

수업을 관리하는 엔티티입니다. 봉사자가 관리자와 협의하여 수업을 생성할 때, 시작일, 종료일, 요일, 시간 등을 기반으로 자동 생성됩니다.
이 수업은 캘린더 뷰 형태로 일별 / 월별로 조회할 수 있습니다. 

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| subject_id | BIGINT | FOREIGN KEY | 과목 ID |
| teacher_id | BIGINT | FOREIGN KEY | 선생님 ID |
| date | DATE | NOT NULL | 수업 날짜 |
| start_time | TIME | NOT NULL | 수업 시작 시간 |
| end_time | TIME | NOT NULL | 수업 종료 시간 |
| status | VARCHAR(20) | NOT NULL | 수업 상태 |
| note | TEXT | NULL | DailySchedule 수업 일지에서 저장한 교시별 수업 내용 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

### 3.10 학생 과목 등록 (student_enrollments)

학생이 과목에 등록하는 엔티티입니다. 등록된 학생은 해당 과목이 속한 분반의 DailySchedule 학생 출석부 초기화 대상이 됩니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| student_id | BIGINT | FOREIGN KEY | 학생 ID |
| subject_id | BIGINT | FOREIGN KEY | 과목 ID |
| enrollment_request_id | BIGINT | FOREIGN KEY, NULL | 등록 요청 ID |
| status | VARCHAR(20) | NOT NULL | 등록 상태 |
| enrolled_at | TIMESTAMP | NOT NULL | 등록 시각 |
| withdrawn_at | TIMESTAMP | NULL | 철회 시각 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |


### 3.11 결석 요청 (absence_requests)

교사(봉사자)는 하루 일정에 부득이하게 결석할 때 이를 요청하기 위해 사용하는 엔티티입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| daily_schedule_id | BIGINT | FOREIGN KEY | 하루 일정 ID |
| requested_by | BIGINT | FOREIGN KEY | 결석 요청자 ID |
| title | VARCHAR(255) | NOT NULL | 결석 요청 제목 |
| reason | TEXT | NOT NULL | 결석 이유 |
| expires_at | TIMESTAMP | NOT NULL | 결석 요청 만료 시각. 대상 하루 일정의 실제 수업 시작 시각으로 자동 설정 |
| status | VARCHAR(20) | NOT NULL | 결석 요청 상태 |
| approval_at | TIMESTAMP | NULL | 결석 요청 승인일시 |
| approval_by | BIGINT | FOREIGN KEY | 결석 요청 승인자 ID |
| note | TEXT | NULL | 추가 정보(관리자가 기입) |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

**상태 규칙:**
- `PENDING` → `APPROVED`, `REJECTED`, `CANCELLED`, `EXPIRED`
- `APPROVED`, `REJECTED`, `CANCELLED`, `EXPIRED` 상태는 재처리할 수 없음

**정책:**
- 요청자는 대상 하루 일정의 담당 교사여야 함. 관리자/매니저도 담당 교사가 아니면 대리 생성할 수 없음
- 같은 하루 일정과 같은 요청자 기준으로 `PENDING`, `APPROVED` 요청이 있으면 중복 생성 불가
- `REJECTED`, `CANCELLED` 요청은 재요청 가능
- 취소는 물리 삭제가 아니라 `CANCELLED` 상태 변경이며 요청자 본인만 가능
- 만료 시각이 지난 `PENDING` 요청은 스케줄러가 `EXPIRED`로 변경함

### 3.12 수업 교환 요청 (lesson_exchange_requests)

교사(봉사자)는 특정 날짜의 자신의 수업 전체에 대해 하루 단위 수업 교환을 요청할 때 사용하는 엔티티입니다.
현재 수업 교환 요청은 `lesson_date`와 요청자 기준 활성 Lesson 목록으로 대상을 계산합니다. 장기적으로는 DailySchedule 기반 전환을 검토할 수 있지만, 현 구현에서는 제안 수락 시 실제 교시별 Lesson 담당 교사를 변경해야 하므로 Lesson 기반 구조를 유지합니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| lesson_date | DATE | NOT NULL | 교환 대상 수업 날짜 |
| requested_by | BIGINT | FOREIGN KEY | 수업 교환 요청자 ID |
| title | VARCHAR(255) | NOT NULL | 수업 교환 요청 제목 |
| classroom_name_snapshot | VARCHAR(255) | NOT NULL | 생성/수정 시점 반 이름 snapshot |
| content | TEXT | NOT NULL | 수업 교환 요청 내용 |
| status | VARCHAR(20) | NOT NULL | 수업 교환 요청 상태 |
| expires_at | TIMESTAMP | NOT NULL | 제안 가능 만료 시각. 요청의 만료일이 없거나 수업일과 같으면 수업 시작 시각, 이전 날짜이면 해당 날짜 23:59:59로 변환 |
| processed_at | TIMESTAMP | NULL | 승인/반려 처리 시각 |
| processed_by | BIGINT | FOREIGN KEY | 승인/반려 처리자 ID |
| completed_at | TIMESTAMP | NULL | 제안 수락 완료 시각 |
| cancelled_at | TIMESTAMP | NULL | 요청 취소 시각 |
| rejection_note | TEXT | NULL | 반려 사유 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

**상태 규칙:**
- `PENDING` → `APPROVED`, `REJECTED`, `CANCELLED`, `EXPIRED`
- `APPROVED` → `COMPLETED`, `EXPIRED`

### 3.12.1 수업 교환 제안 (lesson_exchange_proposals)

승인된 수업 교환 요청에 대해 다른 봉사자가 교환형 또는 대체형 제안을 등록할 때 사용하는 엔티티입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| request_id | BIGINT | FOREIGN KEY, NOT NULL | 대상 수업 교환 요청 ID |
| proposed_by | BIGINT | FOREIGN KEY, NOT NULL | 제안자 ID |
| proposal_type | VARCHAR(20) | NOT NULL | 제안 타입 (`EXCHANGE`, `SUBSTITUTION`) |
| lesson_date | DATE | NULL | 교환형 제안 수업 날짜 (`SUBSTITUTION`이면 NULL) |
| content | TEXT | NOT NULL | 제안 내용 |
| classroom_name_snapshot | VARCHAR(255) | NULL | 교환형 제안의 반 이름 snapshot |
| status | VARCHAR(20) | NOT NULL | 제안 상태 |
| accepted_at | TIMESTAMP | NULL | 제안 수락 시각 |
| withdrawn_at | TIMESTAMP | NULL | 제안 철회 시각 |
| closed_at | TIMESTAMP | NULL | 제안 종료 시각 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

**상태 규칙:**
- `ACTIVE` → `WITHDRAWN`, `ACCEPTED`, `CLOSED`

### 3.13 거래처 (vendors)

거래처 선금 결제 방식에서 사용할 거래처와 현재 잔액을 관리하는 엔티티입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 거래처 고유 ID |
| name | VARCHAR(255) | NOT NULL | 거래처명 |
| description | TEXT | NULL | 거래처 설명 |
| balance | BIGINT | NOT NULL, DEFAULT 0 | 현재 선금 결제 잔액 |
| is_active | BOOLEAN | NOT NULL, DEFAULT TRUE | 사용 가능 여부 |
| is_deleted | BOOLEAN | NOT NULL, DEFAULT FALSE | 삭제 여부 |
| deleted_at | TIMESTAMP | NULL | 삭제 시각 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

### 3.14 기자재 구입 요청 (purchase_requests)

봉사자 혹은 관리자가 수업이나 부서에 필요한 기자재를 구입하기 위해 사용하는 엔티티입니다. 최초 요청에는 예상 금액을 저장하지 않고, 구매 완료 보고 거래 라인의 금액 합산으로 총액을 계산합니다.

요청 생성·수정 시 `classroom_id`와 `department_id` 중 정확히 하나를 지정하도록 애플리케이션 계층에서 검증합니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 엔티티 고유 ID |
| classroom_id | BIGINT | FOREIGN KEY, NULL | 분반 ID |
| department_id | BIGINT | FOREIGN KEY, NULL | 부서 ID |
| requested_by | BIGINT | FOREIGN KEY, NOT NULL | 기자재 구입 요청자 ID |
| payment_type | VARCHAR(20) | NOT NULL | 결제 유형 (`PREPAID`, `ACTUAL`) |
| title | VARCHAR(255) | NOT NULL | 기자재 구입 요청 제목 |
| content | TEXT | NULL | 기자재 구입 요청 내용 |
| total_price | BIGINT | NOT NULL | 구매 완료 거래 금액 합산 총액 |
| status | VARCHAR(20) | NOT NULL | 기자재 구입 요청 상태 |
| approval_at | TIMESTAMP | NULL | 기자재 구입 요청 승인일시 |
| approval_by | BIGINT | FOREIGN KEY | 기자재 구입 요청 승인자 ID |
| purchased_at | TIMESTAMP | NULL | 구매 완료 보고 시각 |
| note | TEXT | NULL | 추가 정보(관리자가 기입) |
| is_deleted | BOOLEAN | NOT NULL, DEFAULT FALSE | 삭제 여부 |
| deleted_at | TIMESTAMP | NULL | 삭제 시각 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 수정일시 |

**상태 규칙:**
- `PENDING` → `APPROVED` 또는 `REJECTED`
- `APPROVED` → `PURCHASED`
- `PURCHASED` → `CONFIRMED`

**결재 확인 규칙:**
- 구매 완료 거래에 거래처, 신청 품목과 일치하는 품목명, 양수 결제 금액이 있어야 `CONFIRMED` 전환이 가능합니다.
- 지급 구분은 선금 결제에서만 필수이며 실 결제에서는 저장하지 않습니다.
- 선금 결제는 단일 거래와 활성 영수증을 필수로 검증하고, 거래 금액을 `CHARGE` 이력으로 저장하며 잔액에 충전합니다.
- 실 결제는 품목별 단일 거래를 검증하고, 거래처별 총 결제 금액을 `DEDUCT` 이력으로 저장하며 잔액에서 차감합니다.
- 거래처 비활성 또는 실 결제 잔액 부족 시 결재 확인은 실패하며 요청 상태와 거래처 잔액은 변경되지 않습니다.

### 3.15 기자재 구입 요청 품목 (purchase_requests_items)

구입 요청의 신청 품목을 관리하는 엔티티입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 품목 고유 ID |
| purchase_request_id | BIGINT | FOREIGN KEY, NOT NULL | 기자재 구입 요청 ID |
| name | VARCHAR(255) | NOT NULL | 품명 |
| reason | TEXT | NULL | 구입 사유 |
| quantity | INTEGER | NOT NULL | 개수 |

### 3.15.1 구매 완료 거래 (purchase_request_payment_transactions)

구매 완료 보고 단계에서 거래처, 실제 결제 금액, 지급 구분과 선택 영수증을 관리하는 엔티티입니다. 선금 결제는 모든 품목을 포함한 단일 거래, 실 결제는 품목별 단일 거래로 저장합니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 거래 라인 ID |
| purchase_request_id | BIGINT | FOREIGN KEY, NOT NULL | 기자재 구입 요청 ID |
| vendor_id | BIGINT | FOREIGN KEY, NOT NULL | 거래처 ID |
| amount | BIGINT | NOT NULL | 총 결제 금액 |
| payment_method | VARCHAR(20) | NULL | 선금 결제 지급 구분 (`CASH`, `CARD`, `TRANSFER`, `AUTO_TRANSFER`, `OTHER`) |
| receipt_file_id | UUID | FOREIGN KEY, NULL | 영수증 파일 ID |

### 3.15.2 구매 완료 거래 품목명 (purchase_request_payment_transaction_item_names)

각 구매 완료 거래가 포함하는 신청 품목명을 순서대로 저장하는 컬렉션 테이블입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| transaction_id | BIGINT | FOREIGN KEY, NOT NULL | 구매 완료 거래 ID |
| sort_order | INTEGER | NOT NULL | 품목명 표시 순서 |
| item_name | VARCHAR(255) | NOT NULL | 신청 품목명 |

### 3.15.3 품의 정보 (purchase_request_proposals)

구입 요청별 품의서·결의서 공통 정보를 관리합니다. 구입 요청과 1:1 관계이며, 저장 API는 결제 유형을 제한하지 않습니다. 프론트엔드는 `ACTUAL` 요청에서 이 정보를 저장하지 않고, 문서 출력은 `PREPAID` 요청에만 허용합니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 품의 정보 ID |
| purchase_request_id | BIGINT | FOREIGN KEY, UNIQUE, NOT NULL | 구입 요청 ID |
| proposal_title | VARCHAR(255) | NULL | 품의서 제목 |
| resolution_title | VARCHAR(255) | NULL | 결의서 제목 |
| completion_date | DATE | NULL | 완료 요청일 |
| overview | TEXT | NULL | 품의 개요 |
| policy_project | VARCHAR(255) | NULL | 정책 사업 |
| unit_project | VARCHAR(255) | NULL | 단위 사업 |
| detail_project | VARCHAR(255) | NULL | 세부 사업 |
| request_department_id | BIGINT | FOREIGN KEY, NULL | 요구 부서 ID |
| proposal_date | DATE | NULL | 품의일자 |
| proposal_amount | BIGINT | NULL, 0 이상 | 품의금액 |
| payment_account | VARCHAR(40) | NULL | 결제 통장 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 수정일시 |

### 3.15.4 품의 예산 (purchase_request_proposal_budgets)

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 품의 예산 ID |
| proposal_id | BIGINT | FOREIGN KEY, UNIQUE, NOT NULL | 품의 정보 ID |
| item_category | VARCHAR(40) | NULL | 예산 세부항목 |
| custom_item_category | VARCHAR(255) | NULL | 직접 입력한 세부항목 |
| calculation_detail | VARCHAR(60) | NULL | 산출내역 |
| custom_calculation_detail | VARCHAR(255) | NULL | 직접 입력한 산출내역 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 수정일시 |

### 3.15.5 품의 품목 (purchase_request_proposal_items)

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 품의 품목 ID |
| proposal_id | BIGINT | FOREIGN KEY, NOT NULL | 품의 정보 ID |
| content | TEXT | NULL | 품목 내용 |
| specification | VARCHAR(255) | NULL | 규격 |
| quantity | INTEGER | NULL, 1 이상 | 수량 |
| estimated_unit_price | BIGINT | NULL, 0 이상 | 예상 단가 |
| sort_order | INTEGER | NOT NULL | 표시 순서 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 수정일시 |

### 3.15.6 품의 단계 영수증 (purchase_request_proposal_receipts)

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 품의 영수증 ID |
| proposal_id | BIGINT | FOREIGN KEY, NOT NULL | 품의 정보 ID |
| file_id | UUID | FOREIGN KEY, NOT NULL | 파일 ID |
| sort_order | INTEGER | NOT NULL | 표시 순서 |
| is_deleted | BOOLEAN | NOT NULL, DEFAULT FALSE | 삭제 여부 |
| deleted_at | TIMESTAMP | NULL | 삭제 시각 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 수정일시 |

품의서에는 영수증 이미지를 첨부하지 않으며, 결의서에는 활성 품의 단계 영수증과 구매 완료 거래 영수증을 각각 한 페이지로 첨부합니다.

### 3.15.7 품의·결의 결재선 (purchase_request_proposal_approval_lines)

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 결재선 ID |
| proposal_id | BIGINT | FOREIGN KEY, NOT NULL | 품의 정보 ID |
| line_type | VARCHAR(40) | NOT NULL | 결재선 구분 |
| position | VARCHAR(255) | NULL | 직위 |
| name | VARCHAR(255) | NULL | 이름 |
| sort_order | INTEGER | NOT NULL | 표시 순서 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 수정일시 |

### 3.16 거래처 잔액 이력 (vendor_balance_histories)

거래처 충전과 결재 확인 차감을 기록하는 엔티티입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, AUTO_INCREMENT | 이력 고유 ID |
| vendor_id | BIGINT | FOREIGN KEY, NOT NULL | 거래처 ID |
| type | VARCHAR(20) | NOT NULL | 이력 타입 (`CHARGE`, `DEDUCT`) |
| amount | BIGINT | NOT NULL | 충전/차감 금액 |
| balance_after | BIGINT | NOT NULL | 처리 후 잔액 |
| memo | TEXT | NULL | 메모 |
| receipt_file_id | UUID | FOREIGN KEY, NULL | 충전 영수증 파일 ID |
| purchase_request_id | BIGINT | FOREIGN KEY, NULL | 차감과 연결된 구입 요청 ID |
| created_by | BIGINT | FOREIGN KEY, NOT NULL | 처리자 ID |
| occurred_at | TIMESTAMP | NOT NULL | 발생 시각 |
| is_deleted | BOOLEAN | NOT NULL, DEFAULT FALSE | 삭제 여부 |
| deleted_at | TIMESTAMP | NULL | 삭제 시각 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

### 3.17 파일 메타데이터 (files)

업로드된 이미지와 첨부파일의 저장소 위치 및 메타데이터를 관리하는 엔티티입니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | UUID | PRIMARY KEY | 파일 고유 ID |
| storage_key | VARCHAR(500) | NOT NULL | 스토리지 내부 객체 경로 |
| bucket | VARCHAR(100) | NOT NULL | 스토리지 버킷 이름 |
| public_url | VARCHAR(1000) | UNIQUE, NOT NULL | 공개 접근 URL |
| original_name | VARCHAR(255) | NULL | 원본 파일명 |
| content_type | VARCHAR(100) | NOT NULL | MIME 타입 |
| file_size | BIGINT | NULL | 파일 크기 |
| ext | VARCHAR(20) | NOT NULL | 파일 확장자 |
| is_google_drive | BOOLEAN | NOT NULL, DEFAULT FALSE | Google Drive 파일 여부 |
| is_deleted | BOOLEAN | NOT NULL, DEFAULT FALSE | Soft delete 여부 |
| deleted_at | TIMESTAMP | NULL | Soft delete 처리 시각 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP | 생성일시 |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE | 수정일시 |

**정책:**
- 파일 삭제 요청 시 즉시 DB 레코드를 제거하지 않고 `is_deleted = true`, `deleted_at = now()`로 표시합니다.
- 파일 정리 스케줄러는 보관 기간이 지난 soft deleted 파일을 스토리지와 DB에서 최종 삭제합니다.
- `documents/purchase-items/` 경로의 영수증 파일이 일정 시간 동안 구매 완료 거래 또는 활성 품의 단계 영수증에 연결되지 않으면 스케줄러가 soft delete 처리합니다.
- hard delete는 storage 삭제에 성공한 파일에만 수행합니다. storage 삭제 실패 시 DB 레코드를 유지해 다음 주기에 재시도합니다.

### 3.18 교학회의 출석 (meeting_attendances)

행 하나가 특정 교학회의 회차에 대한 사용자 한 명의 출석 등록을 나타냅니다. 회차는 기존 `meeting_records.id`로 식별합니다.

| 필드명 | 데이터 타입 | 제약조건 | 설명 |
|--------|-------------|----------|------|
| id | BIGINT | PRIMARY KEY, GENERATED BY DEFAULT AS IDENTITY | 출석 기록 ID |
| meeting_record_id | BIGINT | NOT NULL, FK → `meeting_records.id`, ON DELETE CASCADE | 교학회의 회차 ID |
| volunteer_id | BIGINT | NOT NULL, FK → `users.id` | 출석한 사용자 ID |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 출석 등록 시각 |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP | 기록 수정 시각 |

- `uk_meeting_attendances_record_volunteer`는 `(meeting_record_id, volunteer_id)` 조합을 한 건으로 제한합니다.
- 등록된 행으로 출석 여부를 판단합니다. 개최일이나 출석 상태를 별도 컬럼에 두지 않습니다.
- 회의록을 논리 삭제하면 출석 행은 보존되고, API에서 해당 회차의 출석 등록과 조회는 `404`를 반환합니다. 회의록을 물리 삭제하면 연결된 출석 행도 삭제됩니다.

API와 권한은 [교학회의 출석 API](./api/MeetingRecords.md)를 참고합니다.
