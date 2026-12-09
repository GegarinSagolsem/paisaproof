package dev.gegarin.paisaproof.account;

import dev.gegarin.paisaproof.audit.AuditEvent;
import dev.gegarin.paisaproof.auth.CurrentUser;
import dev.gegarin.paisaproof.common.ApiException;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    static final String HANDLE_SUFFIX = "@paisaproof";
    static final int MAX_ACCOUNTS_PER_USER = 5;

    private final AccountRepository accounts;
    private final ApplicationEventPublisher events;

    public AccountService(AccountRepository accounts, ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.events = events;
    }

    @Transactional
    public Account open(CurrentUser user, String handleName, String displayName) {
        if (accounts.findByOwnerUserIdOrderById(user.id()).size() >= MAX_ACCOUNTS_PER_USER) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ACCOUNT_LIMIT",
                    "a user can hold at most " + MAX_ACCOUNTS_PER_USER + " accounts");
        }
        String handle = handleName + HANDLE_SUFFIX;
        if (accounts.existsByUpiHandle(handle)) {
            throw handleTaken();
        }
        Account account;
        try {
            account = accounts.saveAndFlush(new Account(user.id(), handle, displayName, AccountType.CUSTOMER));
        } catch (DataIntegrityViolationException e) {
            throw handleTaken(); // lost a race with another request for the same handle
        }
        events.publishEvent(AuditEvent.of("ACCOUNT_OPENED", user.id(),
                Map.of("accountId", account.getId(), "upiHandle", handle)));
        return account;
    }

    @Transactional(readOnly = true)
    public List<Account> mine(CurrentUser user) {
        return accounts.findByOwnerUserIdOrderById(user.id());
    }

    /** Loads an account the caller may see: their own, or any account for an admin. */
    @Transactional(readOnly = true)
    public Account visibleTo(CurrentUser user, long accountId) {
        Account account = accounts.findById(accountId).orElseThrow(() -> ApiException.notFound("account"));
        if (!user.isAdmin() && !Long.valueOf(user.id()).equals(account.getOwnerUserId())) {
            // 404, not 403: don't reveal which account ids exist.
            throw ApiException.notFound("account");
        }
        return account;
    }

    @Transactional
    public Account setFrozen(CurrentUser admin, long accountId, boolean frozen) {
        Account account = accounts.findByIdForUpdate(accountId).orElseThrow(() -> ApiException.notFound("account"));
        if (account.getType() == AccountType.SYSTEM) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "SYSTEM_ACCOUNT", "the treasury cannot be frozen");
        }
        if (frozen) account.freeze(); else account.unfreeze();
        events.publishEvent(AuditEvent.of(frozen ? "ACCOUNT_FROZEN" : "ACCOUNT_UNFROZEN", admin.id(),
                Map.of("accountId", accountId)));
        return account;
    }

    private static ApiException handleTaken() {
        return new ApiException(HttpStatus.CONFLICT, "HANDLE_TAKEN", "that UPI handle is already taken");
    }
}
