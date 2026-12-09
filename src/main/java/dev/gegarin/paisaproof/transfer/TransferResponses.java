package dev.gegarin.paisaproof.transfer;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** 201 for a new completed transfer, 422 for a rejected one, and the original status again on replay. */
public final class TransferResponses {

    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private TransferResponses() {}

    public static ResponseEntity<TransferView> of(TransferResult result) {
        Transfer t = result.transfer();
        HttpStatus status = t.getStatus() == TransferStatus.REJECTED ? HttpStatus.UNPROCESSABLE_CONTENT
                : result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .header(REPLAYED_HEADER, Boolean.toString(result.replayed()))
                .body(TransferView.of(t));
    }
}
