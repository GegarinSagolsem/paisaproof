package dev.gegarin.paisaproof.account;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "account")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long ownerUserId;

    private String upiHandle;

    private String displayName;

    @Enumerated(EnumType.STRING)
    private AccountType type;

    @Enumerated(EnumType.STRING)
    private AccountStatus status;

    /** Cached running balance; the ledger is the source of truth and reconciliation checks they agree. */
    private long balancePaise;

    private Instant createdAt;

    protected Account() {}

    public Account(Long ownerUserId, String upiHandle, String displayName, AccountType type) {
        this.ownerUserId = ownerUserId;
        this.upiHandle = upiHandle;
        this.displayName = displayName;
        this.type = type;
        this.status = AccountStatus.ACTIVE;
        this.balancePaise = 0;
        this.createdAt = Instant.now();
    }

    public boolean canGoNegative() { return type == AccountType.SYSTEM; }

    public boolean isActive() { return status == AccountStatus.ACTIVE; }

    public void debit(long paise) { balancePaise -= paise; }

    public void credit(long paise) { balancePaise += paise; }

    public void freeze() { status = AccountStatus.FROZEN; }

    public void unfreeze() { status = AccountStatus.ACTIVE; }

    public Long getId() { return id; }
    public Long getOwnerUserId() { return ownerUserId; }
    public String getUpiHandle() { return upiHandle; }
    public String getDisplayName() { return displayName; }
    public AccountType getType() { return type; }
    public AccountStatus getStatus() { return status; }
    public long getBalancePaise() { return balancePaise; }
    public Instant getCreatedAt() { return createdAt; }
}
