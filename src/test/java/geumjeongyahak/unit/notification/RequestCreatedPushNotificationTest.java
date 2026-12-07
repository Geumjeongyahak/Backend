package geumjeongyahak.unit.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import geumjeongyahak.domain.base.model.PermissionCode;
import geumjeongyahak.domain.notification.dto.PushNotificationMessage;
import geumjeongyahak.domain.notification.dto.PushSendResult;
import geumjeongyahak.domain.notification.entity.PushSubscription;
import geumjeongyahak.domain.notification.enums.PushDeviceType;
import geumjeongyahak.domain.notification.event.RequestCreatedPushEvent;
import geumjeongyahak.domain.notification.repository.PushSubscriptionRepository;
import geumjeongyahak.domain.notification.service.PushNotificationService;
import geumjeongyahak.domain.notification.service.sender.PushNotificationSender;
import geumjeongyahak.domain.users.entity.User;
import geumjeongyahak.domain.users.service.UserProxyService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RequestCreatedPushNotificationTest {

    private final PushSubscriptionRepository repository = mock(PushSubscriptionRepository.class);
    private final PushNotificationSender sender = mock(PushNotificationSender.class);
    private final UserProxyService users = mock(UserProxyService.class);
    private final PushNotificationService service = new PushNotificationService(repository, sender, users);

    @Test
    void sendsToEveryActiveSubscriptionInOneLookupEvenWhenEarlierSendsFail() {
        List<Long> recipients = List.of(1L, 2L);
        RequestCreatedPushEvent event = RequestCreatedPushEvent.lessonExchange(42L);
        PushNotificationMessage message = PushNotificationMessage.from(event);
        User firstUser = User.builder().name("담당자 1").build();
        User secondUser = User.builder().name("담당자 2").build();
        PushSubscription failed = new PushSubscription(firstUser, "failed", PushDeviceType.WEB);
        PushSubscription invalid = new PushSubscription(firstUser, "invalid", PushDeviceType.ANDROID);
        PushSubscription successful = new PushSubscription(secondUser, "successful", PushDeviceType.WEB);
        given(users.findActiveRecipientIds(new PermissionCode("lesson-exchange-request:manage:*")))
            .willReturn(recipients);
        given(repository.findAllByUserIdInAndActiveTrue(recipients))
            .willReturn(List.of(failed, invalid, successful));
        given(sender.send("failed", message)).willReturn(PushSendResult.failed(false, "temporary failure"));
        given(sender.send("invalid", message)).willReturn(PushSendResult.failed(true, "invalid token"));
        given(sender.send("successful", message)).willReturn(PushSendResult.succeeded());

        service.sendRequestCreatedPush(event);

        verify(repository).findAllByUserIdInAndActiveTrue(recipients);
        assertThat(message.data()).isEqualTo(Map.of(
            "eventType", "REQUEST_CREATED", "requestType", "LESSON_EXCHANGE", "requestId", "42"
        ));
        assertThat(failed.getFailureCount()).isEqualTo(1);
        assertThat(failed.isActive()).isTrue();
        assertThat(invalid.isActive()).isFalse();
        assertThat(invalid.getFailureCount()).isEqualTo(1);
        assertThat(successful.getLastUsedAt()).isNotNull();
    }

    @Test
    void doesNotSendWhenAbsenceRecipientsHaveNoActiveSubscriptions() {
        List<Long> recipients = List.of(1L);
        RequestCreatedPushEvent event = RequestCreatedPushEvent.absence(42L);
        given(users.findActiveRecipientIds(new PermissionCode("absence-request:manage:*"))).willReturn(recipients);
        given(repository.findAllByUserIdInAndActiveTrue(recipients)).willReturn(List.of());

        service.sendRequestCreatedPush(event);

        verify(repository).findAllByUserIdInAndActiveTrue(recipients);
        assertThat(PushNotificationMessage.from(event).data()).isEqualTo(Map.of(
            "eventType", "REQUEST_CREATED", "requestType", "ABSENCE", "requestId", "42"
        ));
        verifyNoInteractions(sender);
    }

    @Test
    void skipsSubscriptionLookupWhenThereAreNoRecipients() {
        given(users.findActiveRecipientIds(new PermissionCode("absence-request:manage:*"))).willReturn(List.of());

        service.sendRequestCreatedPush(RequestCreatedPushEvent.absence(42L));

        verifyNoInteractions(repository, sender);
    }
}
