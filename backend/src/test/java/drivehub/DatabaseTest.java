package drivehub;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;

class DatabaseTest {
    @ParameterizedTest
    @CsvSource({"0,0", "0.005,1", "99.954,9995", "99999999.99,9999999999"})
    void storesIntegerCents(BigDecimal amount, long expected) {
        assertThat(Inventory.cents(amount)).isEqualTo(expected);
    }
}
