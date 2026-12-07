package geumjeongyahak.domain.notification.dto;

import geumjeongyahak.domain.notification.event.PurchaseStatusChangedPushEvent;
import geumjeongyahak.domain.notification.event.RequestCreatedPushEvent;
import geumjeongyahak.domain.notification.event.RequestReviewedPushEvent;

import java.util.HashMap;
import java.util.Map;

public record PushNotificationMessage(
    String title,
    String body,
    Map<String, String> data
) {
    public static PushNotificationMessage from(RequestCreatedPushEvent event) {
        String requestName = switch (event.getRequestType()) {
            case ABSENCE -> "결강 신청";
            case LESSON_EXCHANGE -> "수업 교환 신청";
            case PURCHASE -> throw new IllegalArgumentException("지원하지 않는 신청 등록 알림 유형입니다.");
        };
        return new PushNotificationMessage(
            "새로운 " + requestName + "이 등록되었습니다.",
            requestName + " 내용을 확인하고 처리해주세요.",
            Map.of(
                "eventType", "REQUEST_CREATED",
                "requestType", event.getRequestType().name(),
                "requestId", event.getRequestId().toString()
            )
        );
    }

    public static PushNotificationMessage from(RequestReviewedPushEvent event) {
        Map<String, String> data = new HashMap<>();
        data.put("eventType", "REQUEST_REVIEWED");
        data.put("requestId", String.valueOf(event.getRequestId()));
        data.put("requestType", event.getRequestType().name());
        data.put("reviewResult", event.getReviewResult().name());
        data.put("reviewerId", String.valueOf(event.getReviewerId()));
        if (event.getNote() != null) {
            data.put("note", event.getNote());
        }

        return new PushNotificationMessage(event.getTitle(), event.getBody(), data);
    }

    public static PushNotificationMessage from(PurchaseStatusChangedPushEvent event) {
        Map<String, String> data = new HashMap<>();
        data.put("eventType", "PURCHASE_STATUS_CHANGED");
        data.put("requestId", String.valueOf(event.getRequestId()));
        data.put("newStatus", event.getNewStatus());
        return new PushNotificationMessage(event.getTitle(), event.getBody(), data);
    }
}
