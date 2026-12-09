package dev.gegarin.paisaproof.transfer;

import dev.gegarin.paisaproof.account.AccountRepository;
import dev.gegarin.paisaproof.auth.CurrentUser;
import dev.gegarin.paisaproof.common.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {

    private final TransferProcessor processor;
    private final TransferRepository transfers;
    private final AccountRepository accounts;

    public TransferService(TransferProcessor processor, TransferRepository transfers, AccountRepository accounts) {
        this.processor = processor;
        this.transfers = transfers;
        this.accounts = accounts;
    }

    public TransferResult submit(TransferCommand command) {
        try {
            return processor.execute(command);
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same key raced past the checks; the unique constraint let only one in.
            // Its transaction has committed, so answer with its result.
            return processor.replayExisting(command).orElseThrow(() -> e);
        }
    }

    /** A transfer is visible to admins, the requester, and the owners of either account. */
    @Transactional(readOnly = true)
    public Transfer visibleTo(CurrentUser user, long transferId) {
        Transfer t = transfers.findById(transferId).orElseThrow(() -> ApiException.notFound("transfer"));
        if (user.isAdmin() || t.getRequestedBy() == user.id() || owns(user, t.getFromAccountId())
                || owns(user, t.getToAccountId())) {
            return t;
        }
        throw ApiException.notFound("transfer");
    }

    private boolean owns(CurrentUser user, Long accountId) {
        return accounts.findById(accountId)
                .map(a -> Long.valueOf(user.id()).equals(a.getOwnerUserId()))
                .orElse(false);
    }
}
