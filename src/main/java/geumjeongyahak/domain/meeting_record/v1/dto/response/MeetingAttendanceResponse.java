package geumjeongyahak.domain.meeting_record.v1.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record MeetingAttendanceResponse(
    @Schema(description = "봉사자 사용자 ID", example = "12")
    Long volunteerId,

    @Schema(description = "봉사자 이름", example = "홍길동")
    String name,

    @Schema(description = "해당 교학회의 회차에 출석이 등록되었는지 여부", example = "true")
    boolean attended
) {
}
