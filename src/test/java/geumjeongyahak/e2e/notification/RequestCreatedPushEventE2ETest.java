package geumjeongyahak.e2e.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import geumjeongyahak.domain.notification.enums.PushRequestType;
import geumjeongyahak.domain.notification.service.PushNotificationService;
import geumjeongyahak.domain.request.repository.AbsenceRequestRepository;
import geumjeongyahak.domain.request.repository.LessonExchangeRequestRepository;
import geumjeongyahak.domain.request.service.AbsenceRequestService;
import geumjeongyahak.domain.request.service.LessonExchangeRequestService;
import geumjeongyahak.domain.request.v1.dto.request.CreateAbsenceRequestRequest;
import geumjeongyahak.domain.request.v1.dto.request.CreateLessonExchangeRequestRequest;
import geumjeongyahak.e2e.request.RequestBaseTest;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@Import(RequestCreatedPushEventE2ETest.ExecutorConfig.class)
class RequestCreatedPushEventE2ETest extends RequestBaseTest {

    @TestConfiguration
    static class ExecutorConfig {
        @Bean
        SyncTaskExecutor taskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private AbsenceRequestService absenceRequestService;
    @Autowired
    private LessonExchangeRequestService lessonExchangeRequestService;
    @Autowired
    private AbsenceRequestRepository absenceRequestRepository;
    @Autowired
    private LessonExchangeRequestRepository lessonExchangeRequestRepository;
    @MockitoBean
    private PushNotificationService pushNotificationService;

    private Long subjectId;
    private Long lessonId;
    private Long absenceRequestId;
    private Long exchangeRequestId;

    @AfterEach
    void cleanUpRequestAndLesson() {
        if (absenceRequestId != null) {
            absenceRequestRepository.deleteById(absenceRequestId);
        }
        if (exchangeRequestId != null) {
            lessonExchangeRequestRepository.deleteById(exchangeRequestId);
        }
        if (lessonId != null) {
            lessonHelper.deleteLesson(getAuthHeader(adminToken), lessonId);
        }
        if (subjectId != null) {
            lessonHelper.deleteSubject(getAuthHeader(adminToken), subjectId);
        }
    }

    @ParameterizedTest
    @EnumSource(value = PushRequestType.class, names = {"ABSENCE", "LESSON_EXCHANGE"})
    void dispatchesSavedRequestIdOnlyAfterCommit(PushRequestType type) {
        LocalDate lessonDate = createLesson();

        Long requestId = transactionTemplate.execute(status -> {
            Long savedId = createRequest(type, lessonDate);
            verifyNoInteractions(pushNotificationService);
            return savedId;
        });
        if (type == PushRequestType.ABSENCE) {
            absenceRequestId = requestId;
        } else {
            exchangeRequestId = requestId;
        }

        verify(pushNotificationService).sendRequestCreatedPush(argThat(event ->
            event.getRequestType() == type && event.getRequestId().equals(requestId)
        ));
    }

    @ParameterizedTest
    @EnumSource(value = PushRequestType.class, names = {"ABSENCE", "LESSON_EXCHANGE"})
    void doesNotDispatchWhenCreationRollsBack(PushRequestType type) {
        LocalDate lessonDate = createLesson();

        Long requestId = transactionTemplate.execute(status -> {
            Long savedId = createRequest(type, lessonDate);
            status.setRollbackOnly();
            return savedId;
        });

        boolean requestExists = type == PushRequestType.ABSENCE
            ? absenceRequestRepository.existsById(requestId)
            : lessonExchangeRequestRepository.existsById(requestId);
        assertThat(requestExists).isFalse();
        verifyNoInteractions(pushNotificationService);
    }

    private LocalDate createLesson() {
        String adminAuth = getAuthHeader(adminToken);
        subjectId = lessonHelper.createSubjectAndGetId(adminAuth, CLASSROOM_ID, TEACHER_ID);
        lessonId = lessonHelper.createLessonAndGetId(adminAuth, subjectId, TEACHER_ID);
        return LocalDate.parse(lessonHelper.getLessonDate(adminAuth, lessonId));
    }

    private Long createRequest(PushRequestType type, LocalDate date) {
        return switch (type) {
            case ABSENCE -> absenceRequestService.createAbsenceRequest(
                TEACHER_ID, new CreateAbsenceRequestRequest(date, "결강 신청", "개인 사정")
            ).id();
            case LESSON_EXCHANGE -> lessonExchangeRequestService.createLessonExchangeRequest(
                TEACHER_ID, new CreateLessonExchangeRequestRequest(date, "교환 신청", "개인 사정", null)
            ).id();
            case PURCHASE -> throw new IllegalArgumentException("지원하지 않는 신청 유형");
        };
    }
}
