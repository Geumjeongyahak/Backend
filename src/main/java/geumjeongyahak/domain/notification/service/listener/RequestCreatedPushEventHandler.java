package geumjeongyahak.domain.notification.service.listener;

import geumjeongyahak.domain.notification.event.RequestCreatedPushEvent;
import geumjeongyahak.domain.notification.service.PushNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Service
@RequiredArgsConstructor
public class RequestCreatedPushEventHandler {

    private final PushNotificationService pushNotificationService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handle(RequestCreatedPushEvent event) {
        log.info(
            "신청 등록 Push 알림 이벤트 수신 (requestType={}, requestId={})",
            event.getRequestType(),
            event.getRequestId()
        );
        pushNotificationService.sendRequestCreatedPush(event);
    }
}
