package geumjeongyahak.e2e.meeting_record;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;

import geumjeongyahak.domain.auth.enums.RoleType;
import geumjeongyahak.domain.meeting_record.entity.MeetingRecord;
import geumjeongyahak.domain.meeting_record.repository.MeetingAbsenceReportRepository;
import geumjeongyahak.domain.meeting_record.repository.MeetingRecordRepository;
import geumjeongyahak.domain.meeting_record.v1.dto.request.CreateAbsenceReportRequest;
import geumjeongyahak.domain.meeting_record.v1.dto.request.CreateMeetingRecordRequest;
import geumjeongyahak.domain.meeting_record.v1.dto.request.UpdateAbsenceReportRequest;
import geumjeongyahak.e2e.BaseE2ETest;
import geumjeongyahak.e2e.TestStorageConfig;
import geumjeongyahak.e2e.util.AdminSessionHelper;
import geumjeongyahak.e2e.util.AdminSessionHelper.AdminSession;
import io.restassured.http.ContentType;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Tag("meeting-record")
@DisplayName("E2E: 교학 회의록 API")
class MeetingRecordApiTest extends BaseE2ETest {

    private static final String AUTHOR = "meeting-author@test.com";
    private static final String OTHER = "meeting-other@test.com";
    private static final String MANAGER = "meeting-manager@test.com";
    private static final String GUEST = "meeting-guest@test.com";

    private String adminToken;
    private String authorToken;
    private String otherToken;
    private String guestToken;

    @Autowired
    private MeetingRecordRepository meetingRecordRepository;

    @Autowired
    private MeetingAbsenceReportRepository absenceReportRepository;

    @Autowired
    private TestStorageConfig.ControlledStorageService storageService;

    @Autowired
    private TestStorageConfig.ControlledDriveStorageService driveStorageService;

    @BeforeEach
    @Override
    protected void setUp() {
        super.setUp();
        userTestHelper.createTestUser(AUTHOR, "회의록 작성자", "password", RoleType.VOLUNTEER);
        userTestHelper.createTestUser(OTHER, "다른 스태프", "password", RoleType.VOLUNTEER);
        userTestHelper.createTestUser(MANAGER, "매니저", "password", RoleType.MANAGER);
        userTestHelper.createTestUser(GUEST, "게스트", "password", RoleType.GUEST);

        adminToken = userTestHelper.generateAccessTokenByUserKey(TEST_ADMIN_EMAIL);
        authorToken = userTestHelper.generateAccessTokenByUserKey(AUTHOR);
        otherToken = userTestHelper.generateAccessTokenByUserKey(OTHER);
        guestToken = userTestHelper.generateAccessTokenByUserKey(GUEST);
    }

    @AfterEach
    @Override
    protected void tearDown() {
        absenceReportRepository.deleteAll();
        meetingRecordRepository.deleteAll();
        super.tearDown();
    }

    @Test
    @DisplayName("스태프는 회의록을 생성하고 상세 응답을 받을 수 있다")
    void createMeetingRecord_asStaff_returnsDetail() {
        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .contentType(ContentType.JSON)
            .body(new CreateMeetingRecordRequest("5월 교학 회의", "안건"))
        .when()
            .post("/api/v1/meeting-records")
        .then()
            .statusCode(201)
            .body("title", equalTo("5월 교학 회의"))
            .body("author", equalTo("회의록 작성자"))
            .body("status", equalTo("BEFORE_MEETING"))
            .body("viewCount", equalTo(0))
            .body("agenda", equalTo("안건"))
            .body("absenceReports", hasSize(0));
    }

    @Test
    @DisplayName("회의록을 열면 조회수만 오르고 수정 시각은 바뀌지 않는다")
    void getMeetingRecord_incrementsViewCountWithoutTouchingUpdatedAt() {
        Long recordId = given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .contentType(ContentType.JSON)
            .body(new CreateMeetingRecordRequest("조회수 회의", "안건"))
        .when()
            .post("/api/v1/meeting-records")
        .then()
            .statusCode(201)
            .extract()
            .jsonPath()
            .getLong("id");
        MeetingRecord before = meetingRecordRepository.findById(recordId).orElseThrow();

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
        .when()
            .get("/api/v1/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(200)
            .body("viewCount", equalTo(1));

        MeetingRecord after = meetingRecordRepository.findById(recordId).orElseThrow();
        assertThat(after.getViewCount()).isEqualTo(1);
        assertThat(after.getUpdatedAt()).isEqualTo(before.getUpdatedAt());
    }

    @Test
    @DisplayName("GUEST는 회의록 목록을 조회할 수 없다")
    void getMeetingRecords_asGuest_returns403() {
        given()
            .header(AUTH_HEADER, getAuthHeader(guestToken))
        .when()
            .get("/api/v1/meeting-records")
        .then()
            .statusCode(403);
    }

    @Test
    @DisplayName("GUEST의 잘못된 회의록 status 조회 파라미터도 권한 없음으로 처리된다")
    void getMeetingRecords_invalidStatusAsGuest_returns403() {
        given()
            .header(AUTH_HEADER, getAuthHeader(guestToken))
            .queryParam("status", "before")
        .when()
            .get("/api/v1/meeting-records")
        .then()
            .statusCode(403);
    }

    @Test
    @DisplayName("목록 조회는 title 검색과 mineOnly 필터를 지원한다")
    void getMeetingRecords_filtersByKeywordAndMineOnly() {
        createRecord(authorToken, "나의 교학 회의", "안건");
        createRecord(otherToken, "다른 교학 회의", "안건");

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .queryParam("keyword", "교학")
            .queryParam("mineOnly", true)
            .queryParam("size", 9)
        .when()
            .get("/api/v1/meeting-records")
        .then()
            .statusCode(200)
            .body("content", hasSize(1))
            .body("content[0].title", equalTo("나의 교학 회의"))
            .body("content[0].authorId", not(equalTo(null)))
            .body("content[0].viewCount", equalTo(0));
    }

    @Test
    @DisplayName("목록 조회는 keyword 없이도 전체 회의록을 조회한다")
    void getMeetingRecords_withoutKeyword_returnsRecords() {
        createRecord(authorToken, "나의 교학 회의", "안건");
        createRecord(otherToken, "다른 교학 회의", "안건");

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .queryParam("size", 9)
        .when()
            .get("/api/v1/meeting-records")
        .then()
            .statusCode(200)
            .body("content", hasSize(2));
    }

    @Test
    @DisplayName("목록 조회는 공백 keyword를 검색 조건으로 사용하지 않는다")
    void getMeetingRecords_blankKeyword_ignoresKeywordFilter() {
        createRecord(authorToken, "나의 교학 회의", "안건");
        createRecord(otherToken, "다른 교학 회의", "안건");

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .queryParam("keyword", "   ")
            .queryParam("size", 9)
        .when()
            .get("/api/v1/meeting-records")
        .then()
            .statusCode(200)
            .body("content", hasSize(2));
    }

    @Test
    @DisplayName("잘못된 회의록 status 조회 파라미터는 400을 반환한다")
    void getMeetingRecords_invalidStatus_returns400() {
        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .queryParam("status", "before")
        .when()
            .get("/api/v1/meeting-records")
        .then()
            .statusCode(400)
            .body("code", equalTo("VAL001"));
    }

    @Test
    @DisplayName("작성자 또는 ADMIN만 회의록을 수정할 수 있고 PATCH는 상세 DTO를 반환한다")
    void updateMeetingRecord_ownerOrAdminOnly() {
        Long recordId = createRecord(authorToken, "수정 전", "안건");

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
            .contentType(ContentType.JSON)
            .body(Map.of("title", "권한 없음"))
        .when()
            .patch("/api/v1/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(403);

        given()
            .header(AUTH_HEADER, getAuthHeader(adminToken))
            .contentType(ContentType.JSON)
            .body(Map.of(
                "title", "회의 후 회의록",
                "agenda", "수정된 안건",
                "discussion", "논의 사항",
                "suggestion", "제안 사항",
                "status", "AFTER_MEETING"
            ))
        .when()
            .patch("/api/v1/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(200)
            .body("id", equalTo(recordId.intValue()))
            .body("title", equalTo("회의 후 회의록"))
            .body("agenda", equalTo("수정된 안건"))
            .body("discussion", equalTo("논의 사항"))
            .body("suggestion", equalTo("제안 사항"))
            .body("status", equalTo("AFTER_MEETING"));

        given()
            .header(AUTH_HEADER, getAuthHeader(adminToken))
            .contentType(ContentType.JSON)
            .body(Map.of("status", "BEFORE_MEETING"))
        .when()
            .patch("/api/v1/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(409)
            .body("code", equalTo("MR-005"));
    }

    @Test
    @DisplayName("AFTER_MEETING에서는 불참 사유서를 생성, 수정, 삭제할 수 없다")
    void absenceReport_afterMeeting_blocksAllWrites() {
        Long recordId = createRecord(authorToken, "회의록", "안건");
        Long reportId = createAbsenceReport(recordId, otherToken, "기존 사유", "기존 의견");

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .contentType(ContentType.JSON)
            .body(Map.of("status", "AFTER_MEETING", "discussion", "논의", "suggestion", "제안"))
        .when()
            .patch("/api/v1/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(200)
            .body("status", equalTo("AFTER_MEETING"));

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
            .contentType(ContentType.JSON)
            .body(new CreateAbsenceReportRequest("추가 사유", null))
        .when()
            .post("/api/v1/meeting-records/{recordId}/absence-reports", recordId)
        .then()
            .statusCode(409)
            .body("code", equalTo("MR-005"));

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
            .contentType(ContentType.JSON)
            .body(new UpdateAbsenceReportRequest("수정 사유", "수정 의견"))
        .when()
            .patch("/api/v1/meeting-records/{recordId}/absence-reports/{reportId}", recordId, reportId)
        .then()
            .statusCode(409)
            .body("code", equalTo("MR-005"));

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
        .when()
            .delete("/api/v1/meeting-records/{recordId}/absence-reports/{reportId}", recordId, reportId)
        .then()
            .statusCode(409)
            .body("code", equalTo("MR-005"));
    }

    @Test
    @DisplayName("BEFORE_MEETING에서는 본인 불참 사유서만 수정 삭제할 수 있다")
    void absenceReport_beforeMeeting_ownerOnly() {
        Long recordId = createRecord(authorToken, "회의록", "안건");
        Long reportId = createAbsenceReport(recordId, otherToken, "불참", "의견");

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .contentType(ContentType.JSON)
            .body(new UpdateAbsenceReportRequest("권한 없음", null))
        .when()
            .patch("/api/v1/meeting-records/{recordId}/absence-reports/{reportId}", recordId, reportId)
        .then()
            .statusCode(403);

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
            .contentType(ContentType.JSON)
            .body(new UpdateAbsenceReportRequest("수정된 사유", null))
        .when()
            .patch("/api/v1/meeting-records/{recordId}/absence-reports/{reportId}", recordId, reportId)
        .then()
            .statusCode(200)
            .body("reason", equalTo("수정된 사유"))
            .body("authorId", not(equalTo(null)));

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
        .when()
            .delete("/api/v1/meeting-records/{recordId}/absence-reports/{reportId}", recordId, reportId)
        .then()
            .statusCode(204);
    }

    @Test
    @DisplayName("작성자 또는 ADMIN은 등록된 파일을 회의록 첨부파일로 연동하고 삭제할 수 있다")
    void meetingRecordAttachment_ownerOrAdminOnly() {
        Long recordId = createRecord(authorToken, "첨부 회의록", "안건");
        String driveUrl = "https://drive.google.com/file/d/meeting-record-file-123/view?usp=sharing";
        driveStorageService.putFile("meeting-record-file-123", "회의 자료.pdf", "application/pdf", 1024L);
        String fileId = registerDriveFile(driveUrl, "회의 자료.pdf");

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
            .contentType(ContentType.JSON)
            .body(Map.of("fileId", fileId, "sortOrder", 2))
        .when()
            .post("/api/v1/meeting-records/{recordId}/attachments", recordId)
        .then()
            .statusCode(403);

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .contentType(ContentType.JSON)
            .body(Map.of("fileId", fileId, "sortOrder", 2))
        .when()
            .post("/api/v1/meeting-records/{recordId}/attachments", recordId)
        .then()
            .statusCode(200)
            .body("fileId", equalTo(fileId))
            .body("isGoogleDrive", equalTo(true))
            .body("url", equalTo(driveUrl));

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .get("/api/v1/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(200)
            .body("attachments", hasSize(1))
            .body("attachments[0].fileId", equalTo(fileId))
            .body("attachments[0].downloadUrl", equalTo(driveUrl))
            .body("attachments[0].sortOrder", equalTo(2));

        given()
            .header(AUTH_HEADER, getAuthHeader(adminToken))
        .when()
            .delete("/api/v1/meeting-records/{recordId}/attachments/{fileId}", recordId, UUID.fromString(fileId))
        .then()
            .statusCode(204);

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .get("/api/v1/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(200)
            .body("attachments", hasSize(0));
    }

    @Test
    @DisplayName("작성자가 아닌 사용자의 첨부파일 업로드 시 스토리지 업로드를 수행하지 않는다")
    void meetingRecordAttachment_uploadByNonOwner_doesNotUploadFile() {
        Long recordId = createRecord(authorToken, "첨부 업로드 권한", "안건");
        storageService.resetFailPaths();

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
            .contentType(ContentType.MULTIPART)
            .multiPart("file", "unauthorized.pdf", "fake-pdf".getBytes(StandardCharsets.UTF_8), "application/pdf")
        .when()
            .post("/api/v1/meeting-records/{recordId}/attachments", recordId)
        .then()
            .statusCode(403);

        assertThat(storageService.getUploadedPaths()).isEmpty();
    }

    @Test
    @DisplayName("관리자는 관리자 화면에서 회의록 목록과 상세를 조회할 수 있다")
    void adminView_listAndDetail_returns200() {
        Long recordId = createRecord(authorToken, "관리자 조회 테스트", "안건");
        createAbsenceReport(recordId, otherToken, "불참 사유", "의견");
        AdminSession adminSession = loginAdminSession(TEST_ADMIN_EMAIL, TEST_ADMIN_PASSWORD);

        given()
            .cookie("JSESSIONID", adminSession.sessionId())
        .when()
            .get("/admin/meeting-records")
        .then()
            .statusCode(200)
            .body(containsString("관리자 조회 테스트"));

        given()
            .cookie("JSESSIONID", adminSession.sessionId())
        .when()
            .get("/admin/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(200)
            .body(containsString("관리자 조회 테스트"))
            .body(containsString("불참 사유"));
    }

    @Test
    @DisplayName("관리자 회의록 목록은 keyword 없이도 조회할 수 있다")
    void adminView_withoutKeyword_returns200() {
        createRecord(authorToken, "관리자 keyword 없음", "안건");
        AdminSession adminSession = loginAdminSession(TEST_ADMIN_EMAIL, TEST_ADMIN_PASSWORD);

        given()
            .cookie("JSESSIONID", adminSession.sessionId())
        .when()
            .get("/admin/meeting-records")
        .then()
            .statusCode(200)
            .body(containsString("관리자 keyword 없음"));
    }

    @Test
    @DisplayName("관리자 회의록 목록의 잘못된 status 파라미터는 400을 반환한다")
    void adminView_invalidStatus_returns400() {
        AdminSession adminSession = loginAdminSession(TEST_ADMIN_EMAIL, TEST_ADMIN_PASSWORD);

        given()
            .cookie("JSESSIONID", adminSession.sessionId())
            .queryParam("status", "before")
        .when()
            .get("/admin/meeting-records")
        .then()
            .statusCode(400)
            .body("code", equalTo("VAL002"));
    }

    @Test
    @DisplayName("MANAGER의 잘못된 관리자 회의록 status 조회 파라미터도 권한 없음으로 처리된다")
    void adminView_invalidStatusAsManager_returns403() {
        AdminSession managerSession = loginAdminSession(MANAGER, "password");

        given()
            .cookie("JSESSIONID", managerSession.sessionId())
            .queryParam("status", "before")
            .redirects()
            .follow(false)
        .when()
            .get("/admin/meeting-records")
        .then()
            .statusCode(403);
    }

    @Test
    @DisplayName("관리자 수정 화면 조회는 조회수를 증가시키지 않는다")
    void adminEditForm_doesNotIncrementViewCount() {
        Long recordId = createRecord(authorToken, "조회수 테스트", "안건");
        AdminSession adminSession = loginAdminSession(TEST_ADMIN_EMAIL, TEST_ADMIN_PASSWORD);

        given()
            .cookie("JSESSIONID", adminSession.sessionId())
        .when()
            .get("/admin/meeting-records/{recordId}/edit", recordId)
        .then()
            .statusCode(200)
            .body(containsString("조회수 테스트"));

        assertThat(meetingRecordRepository.findById(recordId).orElseThrow().getViewCount()).isZero();
    }

    @Test
    @DisplayName("매니저는 관리자 화면으로 회의록을 조회하거나 생성할 수 없다")
    void adminView_Manager_Forbidden() {
        AdminSession managerSession = loginAdminSession(MANAGER, "password");

        given()
            .cookie("JSESSIONID", managerSession.sessionId())
            .redirects()
            .follow(false)
        .when()
            .get("/admin/meeting-records")
        .then()
            .statusCode(403);

        given()
            .cookie("JSESSIONID", managerSession.sessionId())
            .contentType(ContentType.URLENC)
            .formParam("_csrf", managerSession.csrfToken())
            .formParam("title", "매니저 작성")
            .formParam("agenda", "안건")
            .redirects()
            .follow(false)
        .when()
            .post("/admin/meeting-records")
        .then()
            .statusCode(403);

        assertThat(meetingRecordRepository.findAll()).isEmpty();
    }

    @Test
    @DisplayName("수업 배정이 없는 봉사자도 본인 출석을 등록하고 회차별 출석 여부를 조회할 수 있다")
    void attendance_isIndependentOfClassAssignmentAndScopedByMeeting() {
        Long firstRecordId = createRecord(authorToken, "첫 교학회의", "안건");
        Long secondRecordId = createRecord(authorToken, "다음 교학회의", "안건");
        int attendeeId = userTestHelper.getUser(OTHER).getId().intValue();
        int authorId = userTestHelper.getUser(AUTHOR).getId().intValue();
        int guestId = userTestHelper.getUser(GUEST).getId().intValue();

        given()
            .header(AUTH_HEADER, getAuthHeader(otherToken))
        .when()
            .post("/api/v1/meeting-records/{recordId}/attendances", firstRecordId)
        .then()
            .statusCode(201)
            .body("volunteerId", equalTo(attendeeId))
            .body("attended", equalTo(true));

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .get("/api/v1/meeting-records/{recordId}/attendances", firstRecordId)
        .then()
            .statusCode(200)
            .body("find { it.volunteerId == %d }.attended".formatted(attendeeId), equalTo(true))
            .body("find { it.volunteerId == %d }.attended".formatted(authorId), equalTo(false))
            .body("findAll { it.volunteerId == %d }".formatted(guestId), hasSize(0));

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .get("/api/v1/meeting-records/{recordId}/attendances", secondRecordId)
        .then()
            .statusCode(200)
            .body("find { it.volunteerId == %d }.attended".formatted(attendeeId), equalTo(false));
    }

    @Test
    @DisplayName("동일 회차에 중복 출석을 등록하면 409를 반환한다")
    void registerAttendance_twice_returnsConflict() {
        Long recordId = createRecord(authorToken, "교학회의", "안건");

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .post("/api/v1/meeting-records/{recordId}/attendances", recordId)
        .then()
            .statusCode(201);

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .post("/api/v1/meeting-records/{recordId}/attendances", recordId)
        .then()
            .statusCode(409)
            .body("code", equalTo("BIZ001"));
    }

    @Test
    @DisplayName("게스트는 교학회의 출석을 등록하거나 조회할 수 없다")
    void attendance_asGuest_returnsForbidden() {
        Long recordId = createRecord(authorToken, "교학회의", "안건");

        given()
            .header(AUTH_HEADER, getAuthHeader(guestToken))
        .when()
            .post("/api/v1/meeting-records/{recordId}/attendances", recordId)
        .then()
            .statusCode(403);

        given()
            .header(AUTH_HEADER, getAuthHeader(guestToken))
        .when()
            .get("/api/v1/meeting-records/{recordId}/attendances", recordId)
        .then()
            .statusCode(403);
    }

    @Test
    @DisplayName("삭제된 회의록의 출석 등록과 조회는 404를 반환한다")
    void attendance_forDeletedMeeting_returnsNotFound() {
        Long recordId = createRecord(authorToken, "삭제할 교학회의", "안건");
        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .delete("/api/v1/meeting-records/{recordId}", recordId)
        .then()
            .statusCode(204);

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .post("/api/v1/meeting-records/{recordId}/attendances", recordId)
        .then()
            .statusCode(404)
            .body("code", equalTo("MR-001"));

        given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
        .when()
            .get("/api/v1/meeting-records/{recordId}/attendances", recordId)
        .then()
            .statusCode(404)
            .body("code", equalTo("MR-001"));
    }

    private Long createRecord(String token, String title, String agenda) {
        return given()
            .header(AUTH_HEADER, getAuthHeader(token))
            .contentType(ContentType.JSON)
            .body(new CreateMeetingRecordRequest(title, agenda))
        .when()
            .post("/api/v1/meeting-records")
        .then()
            .statusCode(201)
            .extract()
            .jsonPath()
            .getLong("id");
    }

    private Long createAbsenceReport(Long recordId, String token, String reason, String opinion) {
        return given()
            .header(AUTH_HEADER, getAuthHeader(token))
            .contentType(ContentType.JSON)
            .body(new CreateAbsenceReportRequest(reason, opinion))
        .when()
            .post("/api/v1/meeting-records/{recordId}/absence-reports", recordId)
        .then()
            .statusCode(201)
            .extract()
            .jsonPath()
            .getLong("id");
    }

    private String registerDriveFile(String driveUrl, String originalName) {
        return given()
            .header(AUTH_HEADER, getAuthHeader(authorToken))
            .contentType(ContentType.JSON)
            .body(Map.of(
                "driveUrl", driveUrl,
                "originalName", originalName,
                "mimeType", "application/pdf",
                "fileSize", 1024
            ))
        .when()
            .post("/api/v1/files/drive")
        .then()
            .statusCode(201)
            .extract()
            .jsonPath()
            .getString("fileId");
    }

    private AdminSession loginAdminSession(String username, String password) {
        return AdminSessionHelper.login(username, password);
    }
}
