package dev.gegarin.paisaproof.transfer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TransferCommandTest {

    TransferCommand base = TransferCommand.of(1L, "key-12345678", 7L, "bob@paisaproof", 100, "rent", false);

    @Test
    void identicalRequestsHaveTheSameFingerprint() {
        TransferCommand again = TransferCommand.of(1L, "key-12345678", 7L, "bob@paisaproof", 100, "rent", false);
        assertThat(again.requestHash()).isEqualTo(base.requestHash()).hasSize(64);
    }

    @Test
    void anyChangeToWhatWasAskedChangesTheFingerprint() {
        assertThat(TransferCommand.of(1L, "key-12345678", 8L, "bob@paisaproof", 100, "rent", false).requestHash())
                .isNotEqualTo(base.requestHash());
        assertThat(TransferCommand.of(1L, "key-12345678", 7L, "eve@paisaproof", 100, "rent", false).requestHash())
                .isNotEqualTo(base.requestHash());
        assertThat(TransferCommand.of(1L, "key-12345678", 7L, "bob@paisaproof", 101, "rent", false).requestHash())
                .isNotEqualTo(base.requestHash());
        assertThat(TransferCommand.of(1L, "key-12345678", 7L, "bob@paisaproof", 100, "food", false).requestHash())
                .isNotEqualTo(base.requestHash());
        assertThat(TransferCommand.of(1L, "key-12345678", 7L, "bob@paisaproof", 100, "rent", true).requestHash())
                .isNotEqualTo(base.requestHash());
    }
}
