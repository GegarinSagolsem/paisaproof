package dev.gegarin.paisaproof.transfer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class TransferResponsesTest {

    TransferCommand c = TransferCommand.of(1L, "key-12345678", 7L, "bob@paisaproof", 100, null, false);

    @Test
    void newCompletedTransferIs201() {
        ResponseEntity<TransferView> r = TransferResponses.of(new TransferResult(Transfer.completed(c, 7L, 3L), false));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(r.getHeaders().getFirst(TransferResponses.REPLAYED_HEADER)).isEqualTo("false");
    }

    @Test
    void replayedTransferIs200AndSaysSo() {
        ResponseEntity<TransferView> r = TransferResponses.of(new TransferResult(Transfer.completed(c, 7L, 3L), true));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getHeaders().getFirst(TransferResponses.REPLAYED_HEADER)).isEqualTo("true");
    }

    @Test
    void rejectedTransferIs422EvenOnReplay() {
        Transfer rejected = Transfer.rejected(c, 7L, 3L, RejectReason.INSUFFICIENT_FUNDS);
        assertThat(TransferResponses.of(new TransferResult(rejected, false)).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(TransferResponses.of(new TransferResult(rejected, true)).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    }
}
