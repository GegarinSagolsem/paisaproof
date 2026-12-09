package dev.gegarin.paisaproof.ledger;

import jakarta.persistence.*;
import java.time.Instant;

/** One side of a transfer. Every completed transfer writes exactly one DEBIT and one CREDIT of the same amount. */
@Entity
@Table(name = "ledger_entry")
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long transferId;

    private Long accountId;

    @Enumerated(EnumType.STRING)
    private Direction direction;

    private long amountPaise;

    private long balanceAfterPaise;

    private Instant createdAt;

    protected LedgerEntry() {}

    public LedgerEntry(Long transferId, Long accountId, Direction direction, long amountPaise, long balanceAfterPaise) {
        this.transferId = transferId;
        this.accountId = accountId;
        this.direction = direction;
        this.amountPaise = amountPaise;
        this.balanceAfterPaise = balanceAfterPaise;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getTransferId() { return transferId; }
    public Long getAccountId() { return accountId; }
    public Direction getDirection() { return direction; }
    public long getAmountPaise() { return amountPaise; }
    public long getBalanceAfterPaise() { return balanceAfterPaise; }
    public Instant getCreatedAt() { return createdAt; }
}
