package sn.noreyni.springbatchplayground.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;
import sn.noreyni.springbatchplayground.enums.PhoneNumberStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table("phone_number")
public class PhoneNumber {

    @Id
    private UUID id;

    @Column("msisdn")
    private String msisdn;

    @Column("status")
    private PhoneNumberStatus status;

    @Column("range_id")
    private UUID rangeId;

    @Column("created_at")
    private OffsetDateTime createdAt;

    public PhoneNumber() {}

    public PhoneNumber(String msisdn, PhoneNumberStatus status, UUID rangeId) {
        this.msisdn = msisdn;
        this.status = status;
        this.rangeId = rangeId;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getMsisdn() { return msisdn; }
    public void setMsisdn(String msisdn) { this.msisdn = msisdn; }

    public PhoneNumberStatus getStatus() { return status; }
    public void setStatus(PhoneNumberStatus status) { this.status = status; }

    public UUID getRangeId() { return rangeId; }
    public void setRangeId(UUID rangeId) { this.rangeId = rangeId; }

    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
}
