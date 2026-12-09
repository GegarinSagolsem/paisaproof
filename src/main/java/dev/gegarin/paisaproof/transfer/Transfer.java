package dev.gegarin.paisaproof.transfer;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "transfer")
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long requestedBy;

    private String idempotencyKey;

    private String requestHash;

    private Long fromAccountId;

    private Long toAccountId;

    private long amountPaise;

    private String note;

    @Enumerated(EnumType.STRING)
    private TransferStatus status;

    @Enumerated(EnumType.STRING)
    private RejectReason rejectReason;

    private Instant createdAt;

    protected Transfer() {}

    private Transfer(Long requestedBy, String idempotencyKey, String requestHash, Long fromAccountId,
                     Long toAccountId, long amountPaise, String note, TransferStatus status, RejectReason reason) {
        this.requestedBy = requestedBy;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amountPaise = amountPaise;
        this.note = note;
        this.status = status;
        this.rejectReason = reason;
        this.createdAt = Instant.now();
    }

    static Transfer completed(TransferCommand c, Long fromId, Long toId) {
        return new Transfer(c.requestedBy(), c.idempotencyKey(), c.requestHash(), fromId, toId,
                c.amountPaise(), c.note(), TransferStatus.COMPLETED, null);
    }

    static Transfer rejected(TransferCommand c, Long fromId, Long toId, RejectReason reason) {
        return new Transfer(c.requestedBy(), c.idempotencyKey(), c.requestHash(), fromId, toId,
                c.amountPaise(), c.note(), TransferStatus.REJECTED, reason);
    }

    public Long getId() { return id; }
    public Long getRequestedBy() { return requestedBy; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestHash() { return requestHash; }
    public Long getFromAccountId() { return fromAccountId; }
    public Long getToAccountId() { return toAccountId; }
    public long getAmountPaise() { return amountPaise; }
    public String getNote() { return note; }
    public TransferStatus getStatus() { return status; }
    public RejectReason getRejectReason() { return rejectReason; }
    public Instant getCreatedAt() { return createdAt; }
}
