package kz.bizflow.common.csv;

import kz.bizflow.common.web.ApiException;

import java.math.BigDecimal;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Разбор CSV-файлов для импорта справочников (формат RFC 4180).
 *
 * <p>Учитывает особенности файлов, которые сохраняет Excel в русской локали: разделитель «;»
 * (определяется автоматически, допускаются «,» и табуляция), BOM в начале, кодировка UTF-8 или
 * Windows-1251, десятичная запятая и пробелы-разделители разрядов в числах.</p>
 */
public final class CsvTable {

    /** Ограничение на размер импорта, чтобы один запрос не загружал сервис. */
    public static final int MAX_ROWS = 5000;

    private final List<String> header;
    private final Map<String, Integer> index = new HashMap<>();
    private final List<Row> rows;

    private CsvTable(List<String> header, List<Row> rows) {
        this.header = header;
        this.rows = rows;
        for (int i = 0; i < header.size(); i++) {
            index.put(normalize(header.get(i)), i);
        }
    }

    public static CsvTable parse(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw ApiException.badRequest("Файл пуст");
        }
        String text = decode(bytes);
        if (!text.isEmpty() && text.charAt(0) == '﻿') {
            text = text.substring(1);
        }
        char delimiter = detectDelimiter(text);
        List<List<String>> records = split(text, delimiter);
        // пропускаем пустые строки в начале
        while (!records.isEmpty() && isBlank(records.get(0))) {
            records.remove(0);
        }
        if (records.isEmpty()) {
            throw ApiException.badRequest("В файле нет строки заголовков");
        }
        List<String> header = records.get(0).stream().map(String::trim).toList();
        CsvTable table = new CsvTable(header, new ArrayList<>());
        List<Row> rows = table.rows;
        for (int i = 1; i < records.size(); i++) {
            List<String> rec = records.get(i);
            if (isBlank(rec)) {
                continue;
            }
            if (rows.size() >= MAX_ROWS) {
                throw ApiException.badRequest("Слишком много строк: не более " + MAX_ROWS + " за один импорт");
            }
            rows.add(table.new Row(i + 1, rec));
        }
        return table;
    }

    public List<Row> rows() {
        return rows;
    }

    public List<String> header() {
        return header;
    }

    /** Проверка наличия обязательных колонок (без учёта регистра и пробелов; синонимы — через «|»). */
    public void require(String... columns) {
        List<String> missing = new ArrayList<>();
        for (String c : columns) {
            boolean found = false;
            for (String alias : c.split("\\|")) {
                found |= index.containsKey(normalize(alias));
            }
            if (!found) {
                missing.add(title(c));
            }
        }
        if (!missing.isEmpty()) {
            throw ApiException.badRequest("В файле нет обязательных колонок: " + String.join(", ", missing));
        }
    }

    /** Строка файла; номер — как в редакторе (заголовок — строка 1). */
    public final class Row {
        private final int line;
        private final List<String> values;

        private Row(int line, List<String> values) {
            this.line = line;
            this.values = values;
        }

        public int line() {
            return line;
        }

        /**
         * Значение колонки без пробелов по краям; пустая ячейка или отсутствующая колонка — null.
         * Можно перечислить синонимы через «|»: {@code "Артикул|sku"}.
         */
        public String get(String column) {
            for (String alias : column.split("\\|")) {
                Integer i = index.get(normalize(alias));
                if (i != null && i < values.size()) {
                    String v = values.get(i).trim();
                    return v.isEmpty() ? null : v;
                }
            }
            return null;
        }

        public String required(String column) {
            String v = get(column);
            if (v == null) {
                throw new RowException("Не заполнена колонка «" + title(column) + "»");
            }
            return v;
        }

        public BigDecimal decimal(String column, BigDecimal defaultValue) {
            String v = get(column);
            if (v == null) {
                return defaultValue;
            }
            String cleaned = v.replace(" ", "").replace(" ", "").replace("₸", "").replace(',', '.');
            try {
                return new BigDecimal(cleaned);
            } catch (NumberFormatException e) {
                throw new RowException("Колонка «" + title(column) + "»: «" + v + "» не является числом");
            }
        }

        public Boolean bool(String column, Boolean defaultValue) {
            String v = get(column);
            if (v == null) {
                return defaultValue;
            }
            return switch (v.toLowerCase(Locale.ROOT)) {
                case "1", "да", "иә", "true", "yes", "y", "+" -> true;
                case "0", "нет", "жоқ", "false", "no", "n", "-" -> false;
                default -> throw new RowException("Колонка «" + title(column) + "»: ожидается «да» или «нет»");
            };
        }
    }

    /** Ошибка данных в строке: строка пропускается, импорт продолжается. */
    public static class RowException extends RuntimeException {
        public RowException(String message) {
            super(message);
        }
    }

    // ---------- разбор ----------

    private static String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            // старые версии Excel сохраняют CSV в кодировке Windows-1251
            return new String(bytes, Charset.forName("windows-1251"));
        }
    }

    private static char detectDelimiter(String text) {
        int end = text.indexOf('\n');
        String first = end < 0 ? text : text.substring(0, end);
        int semicolons = count(first, ';');
        int commas = count(first, ',');
        int tabs = count(first, '\t');
        if (tabs > semicolons && tabs > commas) {
            return '\t';
        }
        return semicolons >= commas ? ';' : ',';
    }

    private static int count(String s, char c) {
        int n = 0;
        boolean quoted = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"') {
                quoted = !quoted;
            } else if (ch == c && !quoted) {
                n++;
            }
        }
        return n;
    }

    static List<List<String>> split(String text, char delimiter) {
        List<List<String>> records = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"' && field.isEmpty()) {
                quoted = true;
            } else if (c == delimiter) {
                current.add(field.toString());
                field.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                current.add(field.toString());
                field.setLength(0);
                records.add(current);
                current = new ArrayList<>();
            } else {
                field.append(c);
            }
        }
        if (!field.isEmpty() || !current.isEmpty()) {
            current.add(field.toString());
            records.add(current);
        }
        return records;
    }

    private static boolean isBlank(List<String> record) {
        return record.stream().allMatch(s -> s.trim().isEmpty());
    }

    private static String title(String column) {
        int bar = column.indexOf('|');
        return bar < 0 ? column : column.substring(0, bar);
    }

    private static String normalize(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replace(" ", "_");
    }
}
