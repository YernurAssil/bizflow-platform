package kz.bizflow.common.csv;

import kz.bizflow.common.web.ApiException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvTableTest {

    @Test
    void parsesExcelStyleSemicolonCsvWithBomQuotesAndDecimalComma() {
        String csv = "﻿sku;name;sale_price;active\r\n"
                + "CHM-001;\"Порошок \"\"Ariel\"\", 6 кг\";8 000,50;да\r\n"
                + ";;;\r\n"
                + "FOD-002;Масло;5000;нет\r\n";
        CsvTable t = CsvTable.parse(csv.getBytes(StandardCharsets.UTF_8));

        assertThat(t.header()).containsExactly("sku", "name", "sale_price", "active");
        assertThat(t.rows()).hasSize(2);
        CsvTable.Row first = t.rows().get(0);
        assertThat(first.line()).isEqualTo(2);
        assertThat(first.get("name")).isEqualTo("Порошок \"Ariel\", 6 кг");
        assertThat(first.decimal("sale_price", null)).isEqualByComparingTo(new BigDecimal("8000.50"));
        assertThat(first.bool("active", null)).isTrue();
        assertThat(t.rows().get(1).line()).isEqualTo(4);
        assertThat(t.rows().get(1).bool("active", null)).isFalse();
    }

    @Test
    void detectsCommaDelimiterAndWindows1251() {
        byte[] bytes = "sku,name\nA-1,Чай\n".getBytes(Charset.forName("windows-1251"));
        CsvTable t = CsvTable.parse(bytes);
        assertThat(t.rows().get(0).get("NAME")).isEqualTo("Чай");
    }

    @Test
    void multilineQuotedFieldStaysInOneRow() {
        CsvTable t = CsvTable.parse("sku;description\nA;\"строка 1\nстрока 2\"\nB;x\n".getBytes(StandardCharsets.UTF_8));
        assertThat(t.rows()).hasSize(2);
        assertThat(t.rows().get(0).get("description")).isEqualTo("строка 1\nстрока 2");
    }

    @Test
    void reportsMissingColumnsAndBadNumbers() {
        CsvTable t = CsvTable.parse("sku;price\nA;abc\n".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> t.require("sku", "name")).isInstanceOf(ApiException.class).hasMessageContaining("name");
        assertThatThrownBy(() -> t.rows().get(0).decimal("price", null))
                .isInstanceOf(CsvTable.RowException.class).hasMessageContaining("abc");
        assertThatThrownBy(() -> t.rows().get(0).required("name")).isInstanceOf(CsvTable.RowException.class);
    }
}
