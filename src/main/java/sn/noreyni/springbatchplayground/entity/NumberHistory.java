package sn.noreyni.springbatchplayground.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;
import sn.noreyni.springbatchplayground.enums.HistoryAction;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table("number_history")
public class NumberHistory {

    @Id
    private UUID id;

    @Column("msisdn")
    private String msisdn;

    @Column("action")
    private HistoryAction action;

    @Column("timestamp")
    private OffsetDateTime timestamp;

    public NumberHistory() {}

    public NumberHistory(String msisdn, HistoryAction action) {
        this.msisdn = msisdn;
        this.action = action;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getMsisdn() { return msisdn; }
    public void setMsisdn(String msisdn) { this.msisdn = msisdn; }

    public HistoryAction getAction() { return action; }
    public void setAction(HistoryAction action) { this.action = action; }

    public OffsetDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(OffsetDateTime timestamp) { this.timestamp = timestamp; }
}
