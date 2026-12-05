package kz.bizflow.report.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class AmountInWordsTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "0|Ноль тенге 00 тиын",
            "1|Один тенге 00 тиын",
            "21.5|Двадцать один тенге 50 тиын",
            "1000|Одна тысяча тенге 00 тиын",
            "2000|Две тысячи тенге 00 тиын",
            "5000|Пять тысяч тенге 00 тиын",
            "11000|Одиннадцать тысяч тенге 00 тиын",
            "1250345.50|Один миллион двести пятьдесят тысяч триста сорок пять тенге 50 тиын",
            "3000000|Три миллиона тенге 00 тиын",
            "10350|Десять тысяч триста пятьдесят тенге 00 тиын"
    })
    void convertsAmounts(String amount, String expected) {
        assertThat(AmountInWords.tenge(new BigDecimal(amount))).isEqualTo(expected);
    }
}
