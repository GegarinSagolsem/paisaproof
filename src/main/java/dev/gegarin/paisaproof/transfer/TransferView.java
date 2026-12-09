package dev.gegarin.paisaproof.transfer;

import dev.gegarin.paisaproof.common.Paise;
import java.time.Instant;

public record TransferView(Long id, TransferStatus status, RejectReason rejectReason, Long fromAccountId,
                           Long toAccountId, long amountPaise, String amount, String note, Instant createdAt) {

    public static TransferView of(Transfer t) {
        return new TransferView(t.getId(), t.getStatus(), t.getRejectReason(), t.getFromAccountId(),
                t.getToAccountId(), t.getAmountPaise(), Paise.format(t.getAmountPaise()), t.getNote(),
                t.getCreatedAt());
    }
}
