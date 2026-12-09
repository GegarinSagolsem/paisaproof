package dev.gegarin.paisaproof.ledger;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByAccountIdOrderByIdDesc(Long accountId, Pageable page);

    List<LedgerEntry> findByTransferId(Long transferId);

    /** Per account: balance implied by its entries (credits minus debits). */
    @Query("""
            select e.accountId as accountId,
                   sum(case when e.direction = dev.gegarin.paisaproof.ledger.Direction.CREDIT
                            then e.amountPaise else -e.amountPaise end) as net
            from LedgerEntry e group by e.accountId""")
    List<AccountNet> netByAccount();

    @Query("select coalesce(sum(e.amountPaise), 0) from LedgerEntry e where e.direction = :direction")
    long totalFor(Direction direction);

    interface AccountNet {
        Long getAccountId();
        Long getNet();
    }
}
