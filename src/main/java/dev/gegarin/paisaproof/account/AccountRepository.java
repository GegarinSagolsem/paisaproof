package dev.gegarin.paisaproof.account;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByUpiHandle(String upiHandle);

    List<Account> findByOwnerUserIdOrderById(Long ownerUserId);

    boolean existsByUpiHandle(String upiHandle);

    /**
     * Only the id, not the entity. Loading an Account before locking it would leave a stale copy in the
     * persistence context, and the later FOR UPDATE query would hand back that stale balance.
     */
    @Query("select a.id from Account a where a.upiHandle = :upiHandle")
    Optional<Long> findIdByUpiHandle(String upiHandle);

    /** SELECT ... FOR UPDATE: holds a row lock until the transaction ends, so balances can't race. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(Long id);
}
