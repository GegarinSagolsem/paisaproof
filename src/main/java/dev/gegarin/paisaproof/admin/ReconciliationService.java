package dev.gegarin.paisaproof.admin;

import dev.gegarin.paisaproof.account.Account;
import dev.gegarin.paisaproof.account.AccountRepository;
import dev.gegarin.paisaproof.ledger.Direction;
import dev.gegarin.paisaproof.ledger.LedgerEntryRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks the two invariants of double-entry bookkeeping:
 * total debits equal total credits, and every account's balance equals the sum of its ledger entries.
 */
@Service
public class ReconciliationService {

    public record Mismatch(Long accountId, long cachedBalancePaise, long ledgerBalancePaise) {}

    public record Report(boolean balanced, long totalDebitsPaise, long totalCreditsPaise,
                         int accountsChecked, List<Mismatch> mismatches) {}

    private final AccountRepository accounts;
    private final LedgerEntryRepository entries;

    public ReconciliationService(AccountRepository accounts, LedgerEntryRepository entries) {
        this.accounts = accounts;
        this.entries = entries;
    }

    // REPEATABLE READ: every query in the check sees the same snapshot, even while transfers keep running.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Report run() {
        long debits = entries.totalFor(Direction.DEBIT);
        long credits = entries.totalFor(Direction.CREDIT);
        Map<Long, Long> ledger = new HashMap<>();
        entries.netByAccount().forEach(n -> ledger.put(n.getAccountId(), n.getNet()));
        List<Account> all = accounts.findAll();
        return compare(debits, credits, ledger, all);
    }

    static Report compare(long debits, long credits, Map<Long, Long> ledgerNet, List<Account> all) {
        List<Mismatch> mismatches = new ArrayList<>();
        for (Account a : all) {
            long fromLedger = ledgerNet.getOrDefault(a.getId(), 0L);
            if (fromLedger != a.getBalancePaise()) {
                mismatches.add(new Mismatch(a.getId(), a.getBalancePaise(), fromLedger));
            }
        }
        return new Report(debits == credits && mismatches.isEmpty(), debits, credits, all.size(), mismatches);
    }
}
