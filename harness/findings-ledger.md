# Findings Ledger

codex 리뷰 지적 한 건이 한 행이다. **반려한 것도 적는다** — 반려한 지적이 나중에
사고로 돌아오는지가 이 원장을 두는 이유의 절반이다.

기록하는 자리와 읽는 법은 [observability.md](v2/2026-08-08/observability.md#harnessfindings-ledgermd)에
있다. 리뷰 절차는 [codex-review.md](v2/2026-08-08/codex-review.md)다.

- `심각도` — `P1` 병합을 막는다 · `P2` 고쳐야 한다 · `P3` 알아두면 좋다
- `위험도` — `blast` 넓게 번진다 · `blocking` 막힌다 · `local` 그 자리뿐 · `speculative` 확인 안 됨
- `판단` — `수용` 또는 `반려`. **`반려`면 `사유`가 필수다**

| 날짜 | 이슈 | 심각도 | 위험도 | 지적 | 판단 | 사유 |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-09-28 | #225 | P2 | blast | 전역 예외 처리기가 락과 무관한 질의·트랜잭션 시간 초과까지 409 BIZ005 로 변환한다 (`GlobalExceptionHandler`) | 수용 | 락 획득 실패(`PessimisticLockingFailureException`)만 409 로 바꾸고 시간 초과는 5xx 로 남겼다 |
| 2026-09-28 | #225 | P3 | local | API 문서가 영수증 첨부까지 나중 요청이 409 를 받는다고 적었다. 실제로는 둘 다 201 이고 한 건만 저장된다 (`docs/api/PurchaseRequests.md`) | 수용 | 상태 전이·삭제와 영수증 첨부를 나눠 적었다 |
| 2026-09-29 | #231 | P2 | blast | 새 Drive 파일 정보 조회가 응답 시간 제한 없이 DB 트랜잭션 안에서 불려, Drive가 멈추면 DB 연결이 묶인다 (`DriveFileService`) | 수용 (방법은 다름) | 트랜잭션 밖으로 옮기지 않고 조회에 설정 가능한 응답 제한(`app.file.drive.metadata-timeout`, 기본 10초)을 뒀다. 등록은 드물고, #230 메일과 같은 판단이다 |
| 2026-09-29 | #231 | P2 | local | Drive가 준 파일명 · 형식이 컬럼 길이를 넘으면 DB 오류로 500 이 된다. 전에는 요청 DTO의 `@Size`가 막았다 (`DriveFileService`) | 수용 | 저장 전에 길이를 보고 400 으로 거절한다. 확장자(20자)가 넘으면 기존처럼 `drive` 로 둔다 |
| 2026-09-29 | #231 | P2 | blocking | 응답 제한이 OAuth 토큰 갱신(`refreshIfExpired`)은 덮지 못해, 토큰 서버가 느리면 트랜잭션이 10초를 넘어 연결을 잡는다 (`GoogleDriveStorageService`) | 수용 (1회차 지적의 방법을 바꿈) | 등록 메서드를 `NOT_SUPPORTED`로 트랜잭션 밖에 두었다. 조회 · 저장은 저장소 호출마다 짧게 끝나고, Drive 대역이 호출 시점에 트랜잭션이 없음을 기록해 E2E가 확인한다 |
| 2026-10-01 | #240 | P2 | local | 시간만 바꿀 때 과목 전체를 겹침 검사에서 빼서, 같은 과목·같은 날짜에 수업이 둘 이상이면 서로 겹치게 바뀌어도 통과한다. 전에는 수업 id만 빼서 잡혔다 (`LessonProxyService`) | 수용 | 바꾼 뒤 같은 날 같은 과목 수업끼리의 겹침을 `TeacherLessonConflictChecker.overlapAmong`으로 먼저 보고, 다른 과목 수업과의 겹침은 과목 제외로 본다. E2E로 재현 후 수정 |
| 2026-10-01 | #241 | P2 | local | 새 E2E가 테스트와 서버에서 각자 오늘 날짜를 읽어, KST 자정을 사이에 두고 돌면 날짜가 갈려 실패한다 (`SubjectScheduleUpdateTest`) | 수용 (방법은 다름) | 고정 Clock 주입 대신 자정 직전 1분은 `assumeTrue`로 건너뛴다. 서버 쪽 Clock 전환은 SubjectService의 `LocalDate.now()` 다섯 곳 전체와 별도 테스트 컨텍스트가 필요해 후속으로 둔다 |
| 2026-10-01 | #241 | P2 | local | 재생성을 내일부터 하는데 분반 과목 중복 검사(`validateSubjectDuplicate`)는 새 시작일(오늘 포함)부터 봐서, 오늘 끝나는 같은 칸의 다른 과목과 겹친다며 409를 낸다 (`SubjectService`) | 반려 | 과목 기간 자체의 겹침(분반×요일×교시당 과목 하나)을 지키는 검사라 수업 생성 시작일과 무관하다. 과목 기간은 오늘을 포함한다. 이번 diff 이전과 같은 동작 |
| 2026-10-01 | #241 | P2 | blast | (#240 창 리뷰) 교사 해제·과목 삭제도 `today`부터 수업을 지워 수업 당일 저녁에 하면 당일 수업·DailySchedule·출석이 soft delete된다. 교사 교체도 당일 수업 교사를 바꾼다 (`SubjectService`) | 수용 | 적용 시작일을 `lessonChangeFrom()`(내일) 한 곳으로 모아 해제·삭제·교체·미배정 배정·재생성이 같이 쓴다. 시간만 변경·생성은 오늘부터. 해제 후 같은 날 재배정의 `existsFutureActiveLessonBySubjectId`도 내일부터 본다. E2E 4건 |
| 2026-10-01 | #241 | P3 | local | (#240 창 리뷰) 요일을 오늘 요일로 바꾸면 오늘 수업이 생기지 않는다 | 수용 (문서) | 의도. plan 개정 2와 PR `리뷰어에게`에 적는다 |
| 2026-10-01 | #241 | P3 | local | (#240 창 리뷰) 자정 직전 건너뛰기 대신 `SubjectService`에 `Clock` 빈을 주입해 테스트가 시각을 고정하게 하라 | 수용 | `SubjectService`의 `now()`를 모두 `clock`으로, E2E는 `@Primary` 고정 Clock 클래스(`SubjectTodayLessonTest`)로 옮기고 `assumeTrue`를 지웠다. 날짜 경계는 자정 유지(사람 결정) |
| 2026-10-01 | #241 | P2 | local | 수업 시작 뒤 과목 시각을 늦추면 오늘 수업은 옛 시각으로 남는데, 같은 날 이어지는 교사 교체·해제·삭제가 과목 시각만 보고 오늘을 적용일로 잡아 시작한 수업을 바꾼다 (`SubjectService.lessonChangeFrom`) | 수용 | 오늘 남아 있는 그 과목 수업의 실제 시작 시각도 함께 본다(`LessonProxyService.getActiveLessonStartTimesBySubjectIdAndDate`). E2E로 재현 후 수정 |
| 2026-10-01 | #244 | P2 | local | 연혁 사진 `src`로 파일을 찾을 때 업로드 종류를 안 봐서, 게시글 이미지 URL을 연혁에 썼다 빼면 게시글 원본 파일이 soft delete되고 정리 스케줄러가 객체까지 지운다 (`SiteHistoryService`) | 수용 | 사이트 콘텐츠 이미지 업로드(`site-contents/` 저장 키)만 찾게 `FileProxyService.findActiveSiteContentImageByPublicUrl`로 제한. E2E로 재현 후 수정 |
| 2026-10-01 | #244 | P2 | local | 같은 계정 동시 로그인이 같은 토큰 목록을 읽어 계정당 5개 상한을 넘길 수 있다 (`RefreshTokenService`) | 반려 | 상한은 무한 증가를 막는 정리 장치지 보안 경계가 아니다. 넘쳐도 하나뿐이고 다음 로그인에서 정리된다. 모든 로그인에 자격증명 행 비관적 락을 거는 비용이 더 크다. plan 실패 경로에 적음 |
| 2026-10-01 | #244 | P2 | local | 임시저장 글 첨부를 작성자 여부만 보고 허용해, 채널을 읽을 수 없게 된 작성자도 받는다. 글 조회(`PostCrudService#getPost`)는 채널 read를 먼저 본다 (`PostAttachmentReadPolicy`) | 수용 | 게시 여부와 무관하게 채널 read를 요구하고, 게시 전 글은 작성자만. E2E ⑪로 재현 후 수정 |
| 2026-10-01 | #244 | P2 | local | 지운 구매 요청의 품의·결제 영수증이 계속 내려받아진다. 구매 요청 조회는 `findByIdAndIsDeletedFalse`다 (`PurchaseReceiptReadPolicy`) | 수용 | 존재 확인 질의에 `purchaseRequest.isDeleted = false` 조건. E2E ⑫로 재현 후 수정 |
| 2026-10-01 | #244 | P2 | local | post 정책이 channel 도메인 내부 `ChannelAccessChecker`를 직접 주입한다 (`PostAttachmentReadPolicy`) | 수용 | `ChannelProxyService.canRead` 추가(없거나 지운 채널은 false). 기존 `PostCrudService`의 직접 주입은 범위 밖으로 남김 |
| 2026-10-01 | #244 | P2 | blocking | 구매 영수증 정책이 역할만 봐서, 관리자 상세 조회(`purchase-request:read:*`)로 영수증 id를 보는 세밀 권한 사용자가 다운로드는 403 (`PurchaseReceiptReadPolicy`) | 수용 (3회차) | 열람 권한을 두 상세 API의 합(VOLUNTEER·MANAGER·ADMIN 또는 `purchase-request:read:*`)으로. E2E ⑬ |
| 2026-10-01 | #221 | P2 | local | 로그인 토큰 수를 출력만 하고 확인하지 않아, 로그인이 실패하면 인증 시나리오가 익명 경로로 측정된다 (`loadtest/run.sh`) | 수용 | 58개가 아니면 멈추고, k6 스크립트도 인증 시나리오에서 토큰이 비면 시작하지 않는다. 기존 측정은 인증 시나리오 요청당 SQL 5회로 실제 인증을 거쳤음을 확인 |
| 2026-10-01 | #221 | P2 | local | 환경 스냅샷이 측정한 jar 대신 저장소 HEAD 를 남겨 전·후 jar 를 구분할 수 없다 (`loadtest/run.sh`) | 수용 | jar 의 sha256 과 빌드 커밋(`JAR_COMMIT`)을 남긴다. VM 에도 해시 이름으로 올린다 |
| 2026-10-01 | #242 | P1 | local | 같은 교사가 다른 기간에 맡던 두 분반을 같은 새 기간으로 함께 복사하면, 저장 전이라 #199 검사가 서로를 못 봐 둘 다 통과하고 시간이 겹치면 한쪽 수업이 조용히 빠진 채 201 (`SubjectCopyService`) | 수용 | 보낸 과목끼리 교사별로 하루치 일정(분반·요일)이 둘 이상이면 모두 실패. E2E로 재현 후 수정 |
| 2026-10-01 | #242 | P2 | local | 같은 칸 충돌을 정렬 후 이웃끼리만 비교해 09–12 / 11:30–13 같은 참여자가 failures에서 빠진다 | 수용 | 같은 칸 안 모든 쌍 비교. 단위 테스트 |
| 2026-10-01 | #242 | P2 | local | 새 기간에 그 요일이 없어도 같은 칸 시간 겹침을 충돌로 거절해 과목 생성 판정과 다르다 | 수용 | 새 기간에 그 요일이 있을 때만 같은 칸 충돌. 단위 테스트 |
| 2026-10-01 | #242 | P2 | blocking | 복사가 교사 하루치 일정(#199)을 검사해, 같은 입력을 과목 생성 API(`createSubject`, #199 미검사)와 다르게 판정한다 (`SubjectCopyService`) | 반려 | 복사는 «생성 + 교사 배정»이고 #199는 교사 배정 규칙이다(`PATCH /teacher`·일괄 배정이 적용). 빼면 배정 API가 막는 상태를 복사가 만든다. `createSubject`가 교사 지정 시 #199를 안 보는 것은 기존 빈틈이라 범위 밖 — plan·PR에 적음 |
| 2026-12-04 | #259 | P1 | blocking | `dpkg --configure -a`가 의존 패키지 누락으로 실패하면 `set -e`로 `apt-get -f install`에 못 간다 (`01_install-app-service.sh`) | 수용 | 첫 configure 실패는 경고, -f install 뒤 다시 configure. 2026-12-04 dev VM 실제 상황과 같음 |
| 2026-12-04 | #259 | P2 | blocking | 전환 전 정리에서 dpkg가 멈춘 채면 autoremove가 거절돼 커널을 못 지우고 공간 검사에 걸린다 (`02_switch-release.sh`) | 수용 | autoremove 전에 dpkg 복구·-f install. 셸 테스트로 순서 확인 |
| 2026-12-04 | #259 | P2 | blocking | 전환 전 prune이 mtime 기준이라 실패한 업로드가 검증된 되돌리기 후보를 밀어낸다 | 수용 | 헬스 통과 릴리스를 `releases/.history`에 기록하고 그 기준으로 보관 |
| 2026-12-04 | #259 | P2 | blocking | 기본 패키지 apt를 건너뛰면 Caddy 첫 설치 전 인덱스 갱신이 없다 | 수용 | configure_caddy 안에서 apt-get update |
| 2026-12-04 | #259 | P1 | blast | `.history`가 비어 있으면(쓰기 실패) 초기화된 것으로 보고 후보를 다 지운다 | 수용 | 임시 파일에 쓴 뒤 mv, 비어 있으면 prune 건너뜀 |
| 2026-12-04 | #259 | P2 | local | 이력이 없는 VM의 첫 정리에서 방금 올린 전환 대상이 이력에 들어간다 | 수용 | seed에서 전환 대상 제외 |
| 2026-12-04 | #259 | P2 | blocking | `apt-get -f install`이 낡은 인덱스로 404면 설치 스크립트가 update 전에 멈춘다 | 수용 | 실패 시 update 후 한 번 재시도 |
| 2026-12-04 | #259 | P2 | blocking | 재시작(설치 스크립트)이 실패하면 `set -e`로 끝나 app.jar가 검증 안 된 릴리스를 가리킨 채 남는다 | 수용 | restart 실패도 헬스 실패처럼 이전 릴리스로 되돌림. 셸 테스트 |
| 2026-12-04 | #259 | P2 | blocking | 전환 전 정리에서 -f install 404 시 인덱스 갱신이 없어 autoremove까지 못 간다 | 수용 | 정리에서도 update 후 재시도 |
| 2026-12-04 | #259 | P2 | local | 이력이 없는 VM에서 첫 전환이 검증된 SHA로의 롤백이고 공간 부족으로 중단되면 그 SHA가 이력에서 빠져 이후 정리된다 | 수용(후속) | 3회차 예산 규칙: local은 원장에 적고 후속. 이력 없는 VM은 dev·prod 각 1회뿐 |
| 2026-12-04 | #259 | P2 | blocking | 업로드 뒤 전환 전에 다른 SHA로 롤백하면 prune이 대기 중인 jar를 지운다 | 반려 | 업로드와 전환은 같은 step이고 rollback.yml이 deploy-dev/prod와 같은 concurrency 그룹(`deploy-${environment}`, cancel 안 함)이라 사이에 끼지 못한다. 전환 못 한 jar는 실패한 배포의 것이라 지우는 게 의도 |
| 2026-12-04 | #259 | P2 | blocking | JRE가 자동 설치로 표시된 이미지에서는 새 autoremove가 openjdk를 지운다 | 수용 | autoremove 전에 `apt-mark manual openjdk-21-jre-headless`. dev VM은 수동 표시라 해당 없었음 |
| 2026-12-04 | #259 | P2 | local | 이력이 없는 VM에서 첫 seed가 실패한 뒤 배포가 성공하면 record_release가 새 SHA만 든 이력을 만들어 다음 정리가 이전 정상 jar를 모두 지운다 | 수용 | record_release 전에 seed_history, 실패하면 기록 안 함. 같은 자리 3회째라 사람에게 설계 판단을 받음(A: 유지 + 한 줄) |
| 2026-12-04 | #259 | P2 | speculative | 별도 /boot가 가득 차 커널 의존성이 깨지면 루트 정리로는 복구되지 않는다 | 반려 | 이번 변경이 만든 조건이 아님. dev VM /boot 881MB 중 21% 사용, 이번 장애는 루트 디스크 |
