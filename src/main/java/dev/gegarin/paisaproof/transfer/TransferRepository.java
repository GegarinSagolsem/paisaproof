package dev.gegarin.paisaproof.transfer;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
    Optional<Transfer> findByRequestedByAndIdempotencyKey(Long requestedBy, String idempotencyKey);
}
