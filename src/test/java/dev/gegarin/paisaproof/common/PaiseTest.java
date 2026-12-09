package dev.gegarin.paisaproof.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaiseTest {

    @ParameterizedTest
    @CsvSource({"0, Rs 0.00", "5, Rs 0.05", "199, Rs 1.99", "10000000, Rs 100000.00", "-75000, -Rs 750.00"})
    void formatsPaiseAsRupees(long paise, String expected) {
        assertThat(Paise.format(paise)).isEqualTo(expected);
    }
}
