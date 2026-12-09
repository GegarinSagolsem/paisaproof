package dev.gegarin.paisaproof.admin;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gegarin.paisaproof.account.Account;
import dev.gegarin.paisaproof.account.AccountType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ReconciliationServiceTest {

    @Test
    void booksBalanceWhenEveryAccountMatchesItsLedger() {
        List<Account> all = List.of(account(1, -500), account(2, 300), account(3, 200), account(4, 0));

        var report = ReconciliationService.compare(500, 500, Map.of(1L, -500L, 2L, 300L, 3L, 200L), all);

        assertThat(report.balanced()).isTrue();
        assertThat(report.mismatches()).isEmpty();
        assertThat(report.accountsChecked()).isEqualTo(4);
    }

    @Test
    void cachedBalanceThatDriftedFromTheLedgerIsReported() {
        List<Account> all = List.of(account(1, -500), account(2, 9_999));

        var report = ReconciliationService.compare(500, 500, Map.of(1L, -500L, 2L, 500L), all);

        assertThat(report.balanced()).isFalse();
        assertThat(report.mismatches()).containsExactly(new ReconciliationService.Mismatch(2L, 9_999, 500));
    }

    @Test
    void accountWithMoneyButNoLedgerEntriesIsReported() {
        var report = ReconciliationService.compare(0, 0, Map.of(), List.of(account(5, 100)));

        assertThat(report.mismatches()).extracting(ReconciliationService.Mismatch::accountId).containsExactly(5L);
    }

    @Test
    void debitsAndCreditsThatDontMatchAreUnbalanced() {
        var report = ReconciliationService.compare(500, 400, Map.of(), List.of());

        assertThat(report.balanced()).isFalse();
    }

    private static Account account(long id, long balance) {
        Account a = new Account(null, "a" + id + "@paisaproof", "A" + id, AccountType.CUSTOMER);
        ReflectionTestUtils.setField(a, "id", id);
        ReflectionTestUtils.setField(a, "balancePaise", balance);
        return a;
    }
}
