package sn.noreyni.springbatchplayground.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;
import sn.noreyni.springbatchplayground.enums.RangeStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table("msisdn_range")
public class MsisdnRange {

    @Id
    private UUID id;

    @Column("block_name")
    private String blockName;

    @Column("national_destination_code")
    private int nationalDestinationCode;

    @Column("start_subscriber_number")
    private long startSubscriberNumber;

    @Column("end_subscriber_number")
    private long endSubscriberNumber;

    @Column("status")
    private RangeStatus status;

    @Column("progress_position")
    private long progressPosition;

    @Column("total_count")
    private long totalCount;

    @Column("created_count")
    private long createdCount;

    @Column("created_at")
    private OffsetDateTime createdAt;

    @Column("updated_at")
    private OffsetDateTime updatedAt;

    @Column("duration")
    private Long duration;

    public MsisdnRange() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getBlockName() { return blockName; }
    public void setBlockName(String blockName) { this.blockName = blockName; }

    public int getNationalDestinationCode() { return nationalDestinationCode; }
    public void setNationalDestinationCode(int nationalDestinationCode) { this.nationalDestinationCode = nationalDestinationCode; }

    public long getStartSubscriberNumber() { return startSubscriberNumber; }
    public void setStartSubscriberNumber(long startSubscriberNumber) { this.startSubscriberNumber = startSubscriberNumber; }

    public long getEndSubscriberNumber() { return endSubscriberNumber; }
    public void setEndSubscriberNumber(long endSubscriberNumber) { this.endSubscriberNumber = endSubscriberNumber; }

    public RangeStatus getStatus() { return status; }
    public void setStatus(RangeStatus status) { this.status = status; }

    public long getProgressPosition() { return progressPosition; }
    public void setProgressPosition(long progressPosition) { this.progressPosition = progressPosition; }

    public long getTotalCount() { return totalCount; }
    public void setTotalCount(long totalCount) { this.totalCount = totalCount; }

    public long getCreatedCount() { return createdCount; }
    public void setCreatedCount(long createdCount) { this.createdCount = createdCount; }

    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }

    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }

    public Long getDuration() { return duration; }
    public void setDuration(Long duration) { this.duration = duration; }
}
