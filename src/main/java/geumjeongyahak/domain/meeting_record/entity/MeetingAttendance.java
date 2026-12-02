package geumjeongyahak.domain.meeting_record.entity;

import geumjeongyahak.domain.base.entity.BaseEntity;
import geumjeongyahak.domain.users.entity.User;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;

@Entity
@Getter
@Table(name = "meeting_attendances", uniqueConstraints = @UniqueConstraint(
    name = "uk_meeting_attendances_record_volunteer",
    columnNames = {"meeting_record_id", "volunteer_id"}
))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MeetingAttendance extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_record_id", nullable = false)
    private MeetingRecord meetingRecord;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "volunteer_id", nullable = false)
    private User volunteer;

    public MeetingAttendance(@NonNull MeetingRecord meetingRecord, @NonNull User volunteer) {
        this.meetingRecord = meetingRecord;
        this.volunteer = volunteer;
    }
}
