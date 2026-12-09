package dev.gegarin.paisaproof.transfer;

import dev.gegarin.paisaproof.account.Account;
import dev.gegarin.paisaproof.account.AccountRepository;
import dev.gegarin.paisaproof.account.AccountType;
import dev.gegarin.paisaproof.audit.AuditEvent;
import dev.gegarin.paisaproof.common.ApiException;
import dev.gegarin.paisaproof.ledger.Direction;
import dev.gegarin.paisaproof.ledger.LedgerEntry;
import dev.gegarin.paisaproof.ledger.LedgerEntryRepository;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves money in one database transaction: lock both accounts, check the rules, write the transfer and its
 * two ledger entries, update both balances. Either all of it commits or none of it does.
 */
@Component
public class TransferProcessor {

    public static final String TREASURY_HANDLE = "treasury@paisaproof";

    private final AccountRepository accounts;
    private final TransferRepository transfers;
    private final LedgerEntryRepository entries;
    private final ApplicationEventPublisher events;

    public TransferProcessor(AccountRepository accounts, TransferRepository transfers,
                             LedgerEntryRepository entries, ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.transfers = transfers;
        this.entries = entries;
        this.events = events;
    }

    // READ COMMITTED so the idempotency re-check below sees a transfer committed while we waited on the lock.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TransferResult execute(TransferCommand c) {
        Optional<TransferResult> earlier = replayExisting(c);
        if (earlier.isPresent()) {
            return earlier.get();
        }

        long toId = accounts.findIdByUpiHandle(c.toUpiHandle())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RECIPIENT_NOT_FOUND",
                        "no account with UPI handle " + c.toUpiHandle()));
        long fromId = c.fromTreasury()
                ? accounts.findIdByUpiHandle(TREASURY_HANDLE).orElseThrow()
                : c.fromAccountId();
        if (fromId == toId) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "SAME_ACCOUNT",
                    "cannot transfer to the same account");
        }

        // Always lock the lower id first: two opposite transfers (A->B and B->A) can then never deadlock.
        Account first = lock(Math.min(fromId, toId));
        Account second = lock(Math.max(fromId, toId));
        Account from = first.getId() == fromId ? first : second;
        Account to = from == first ? second : first;

        // A concurrent retry with the same key waited on the locks above; now it sees the committed result.
        earlier = replayExisting(c);
        if (earlier.isPresent()) {
            return earlier.get();
        }

        boolean ownsSource = Long.valueOf(c.requestedBy()).equals(from.getOwnerUserId());
        if (!c.fromTreasury() && (!ownsSource || from.getType() == AccountType.SYSTEM)) {
            throw ApiException.notFound("account"); // same answer as a missing account: no id probing
        }
        if (to.getType() == AccountType.SYSTEM) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_RECIPIENT",
                    "the treasury cannot receive transfers");
        }

        if (!from.isActive() || !to.isActive()) {
            return reject(c, from, to, RejectReason.ACCOUNT_FROZEN);
        }
        if (!from.canGoNegative() && from.getBalancePaise() < c.amountPaise()) {
            return reject(c, from, to, RejectReason.INSUFFICIENT_FUNDS);
        }

        from.debit(c.amountPaise());
        to.credit(c.amountPaise());
        Transfer transfer = transfers.save(Transfer.completed(c, from.getId(), to.getId()));
        entries.save(new LedgerEntry(transfer.getId(), from.getId(), Direction.DEBIT, c.amountPaise(),
                from.getBalancePaise()));
        entries.save(new LedgerEntry(transfer.getId(), to.getId(), Direction.CREDIT, c.amountPaise(),
                to.getBalancePaise()));

        events.publishEvent(AuditEvent.of(c.fromTreasury() ? "DEPOSIT_COMPLETED" : "TRANSFER_COMPLETED",
                c.requestedBy(), Map.of("transferId", transfer.getId(), "from", from.getUpiHandle(),
                        "to", to.getUpiHandle(), "amountPaise", c.amountPaise())));
        return new TransferResult(transfer, false);
    }

    /**
     * The stored result for this caller's idempotency key, if any. Same key + same request = replay;
     * same key + different request = client bug, refused with 409.
     */
    @Transactional(readOnly = true)
    public Optional<TransferResult> replayExisting(TransferCommand c) {
        return transfers.findByRequestedByAndIdempotencyKey(c.requestedBy(), c.idempotencyKey())
                .map(t -> {
                    if (!t.getRequestHash().equals(c.requestHash())) {
                        throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                                "this Idempotency-Key was already used for a different request");
                    }
                    return new TransferResult(t, true);
                });
    }

    private Account lock(long id) {
        return accounts.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("account"));
    }

    private TransferResult reject(TransferCommand c, Account from, Account to, RejectReason reason) {
        Transfer transfer = transfers.save(Transfer.rejected(c, from.getId(), to.getId(), reason));
        events.publishEvent(AuditEvent.of("TRANSFER_REJECTED", c.requestedBy(),
                Map.of("transferId", transfer.getId(), "reason", reason.name(), "amountPaise", c.amountPaise())));
        return new TransferResult(transfer, false);
    }
}
