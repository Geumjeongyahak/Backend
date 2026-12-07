package geumjeongyahak.domain.notification.event;

import geumjeongyahak.common.event.dto.BaseEventDto;
import geumjeongyahak.domain.notification.enums.PushRequestType;
import lombok.Getter;
import lombok.NonNull;

import java.util.Map;

@Getter
public final class RequestCreatedPushEvent extends BaseEventDto {

    private final Long requestId;
    private final PushRequestType requestType;

    private RequestCreatedPushEvent(@NonNull Long requestId, PushRequestType requestType) {
        this.requestId = requestId;
        this.requestType = requestType;
    }

    public static RequestCreatedPushEvent absence(Long requestId) {
        return new RequestCreatedPushEvent(requestId, PushRequestType.ABSENCE);
    }

    public static RequestCreatedPushEvent lessonExchange(Long requestId) {
        return new RequestCreatedPushEvent(requestId, PushRequestType.LESSON_EXCHANGE);
    }

    @Override
    public Map<String, Object> getEventData() {
        return Map.of("requestId", requestId, "requestType", requestType);
    }
}
