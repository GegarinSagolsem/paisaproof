package dev.gegarin.paisaproof.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.gegarin.paisaproof.common.ApiException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class IdempotencyKeysTest {

    @ParameterizedTest
    @ValueSource(strings = {"3f2a9c1e-5b7d-4e8a-9c21-7d4e5f6a8b90", "abcd1234", "ORDER_2026_12_09_0001"})
    void acceptsUuidsAndSimpleKeys(String key) {
        assertThat(IdempotencyKeys.require(key)).isEqualTo(key);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"short", "has space in it", "semi;colon-1234", "emoji-🙂-1234567",
            "x123456789012345678901234567890123456789012345678901234567890123456"})
    void rejectsMissingShortLongOrOddKeys(String key) {
        assertThatThrownBy(() -> IdempotencyKeys.require(key))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.code()).isEqualTo("INVALID_IDEMPOTENCY_KEY"));
    }
}
