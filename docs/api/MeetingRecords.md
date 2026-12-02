# 교학회의 출석 API

교학 회의록 ID인 `recordId`로 회차를 지정합니다. 두 API 모두 JWT 인증이 필요하며, 활성 `VOLUNTEER`, `MANAGER`, `ADMIN`이 사용할 수 있습니다.

## 본인 출석 등록

`POST /api/v1/meeting-records/{recordId}/attendances`

요청 본문 없이 호출하면 로그인한 사용자의 출석을 등록합니다. 담당 요일, 수업 배정, 회의록의 회의 전·후 상태와 관계없이 삭제되지 않은 회의록에 등록할 수 있습니다.

`201 Created` 응답 예시

```json
{
  "volunteerId": 12,
  "name": "홍길동",
  "attended": true
}
```

## 회차별 출석 조회

`GET /api/v1/meeting-records/{recordId}/attendances`

현재 활성 스태프 목록을 이름순으로 반환합니다. `attended`는 그 사용자의 출석이 해당 회차에 등록됐는지를 나타냅니다. `false`는 미등록을 뜻하며, 불참 신고 여부는 기존 회의록 기능에서 확인합니다.

`200 OK` 응답 예시

```json
[
  {
    "volunteerId": 12,
    "name": "홍길동",
    "attended": true
  },
  {
    "volunteerId": 27,
    "name": "홍길순",
    "attended": false
  }
]
```

화면에서 회차별 참석 인원을 표시할 때는 응답 목록에서 `attended: true`인 항목을 셉니다. 수업 봉사 시간은 [하루 일정의 봉사 시간 조회](./DailySchedules.md#봉사-시간-정책)를 사용합니다.

## 대표 오류

| HTTP 상태 | 조건 |
|---|---|
| `401 Unauthorized` | 인증 정보가 없거나 유효하지 않음 |
| `403 Forbidden` | 스태프 권한이 없는 사용자 |
| `404 Not Found` (`MR-001`) | 회의록이 없거나 삭제됨 |
| `409 Conflict` (`BIZ001`) | 해당 회차에 본인 출석이 이미 등록됨. 등록 요청에 적용 |

공통 오류 형식은 [에러 코드 문서](../error_codes.md), 저장 구조는 [데이터 모델](../data_model.md#318-교학회의-출석-meeting_attendances)을 참고합니다.
