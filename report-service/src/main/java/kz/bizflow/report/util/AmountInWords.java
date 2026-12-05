package kz.bizflow.report.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Сумма прописью для печатных форм (счёт на оплату, накладная):
 * 1 250 345,50 → «Один миллион двести пятьдесят тысяч триста сорок пять тенге 50 тиын».
 */
public final class AmountInWords {

    private static final String[] ONES_M = {"", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять"};
    private static final String[] ONES_F = {"", "одна", "две", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять"};
    private static final String[] TEENS = {"десять", "одиннадцать", "двенадцать", "тринадцать", "четырнадцать",
            "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать"};
    private static final String[] TENS = {"", "", "двадцать", "тридцать", "сорок", "пятьдесят", "шестьдесят",
            "семьдесят", "восемьдесят", "девяносто"};
    private static final String[] HUNDREDS = {"", "сто", "двести", "триста", "четыреста", "пятьсот", "шестьсот",
            "семьсот", "восемьсот", "девятьсот"};
    /** Разряды: {форма для 1, для 2–4, для 5–20, женский род}. */
    private static final String[][] SCALES = {
            {"", "", "", "m"},
            {"тысяча", "тысячи", "тысяч", "f"},
            {"миллион", "миллиона", "миллионов", "m"},
            {"миллиард", "миллиарда", "миллиардов", "m"},
            {"триллион", "триллиона", "триллионов", "m"}};

    private AmountInWords() {
    }

    public static String tenge(BigDecimal amount) {
        if (amount == null) {
            return "";
        }
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP).abs();
        long whole = value.longValue();
        int fraction = value.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        String words = whole == 0 ? "ноль" : integerToWords(whole);
        String result = words + " тенге " + String.format("%02d", fraction) + " тиын";
        if (amount.signum() < 0) {
            result = "минус " + result;
        }
        return Character.toUpperCase(result.charAt(0)) + result.substring(1);
    }

    static String integerToWords(long number) {
        StringBuilder sb = new StringBuilder();
        int scale = 0;
        while (number > 0 && scale < SCALES.length) {
            int triad = (int) (number % 1000);
            if (triad > 0) {
                String part = triadToWords(triad, "f".equals(SCALES[scale][3]));
                String scaleWord = scale == 0 ? "" : SCALES[scale][form(triad)];
                String chunk = (part + " " + scaleWord).trim();
                sb.insert(0, chunk + " ");
            }
            number /= 1000;
            scale++;
        }
        return sb.toString().trim().replaceAll("\\s+", " ");
    }

    private static String triadToWords(int n, boolean feminine) {
        StringBuilder sb = new StringBuilder(HUNDREDS[n / 100]);
        int rest = n % 100;
        if (rest >= 10 && rest < 20) {
            sb.append(' ').append(TEENS[rest - 10]);
        } else {
            sb.append(' ').append(TENS[rest / 10]);
            sb.append(' ').append(feminine ? ONES_F[rest % 10] : ONES_M[rest % 10]);
        }
        return sb.toString().trim().replaceAll("\\s+", " ");
    }

    /** Индекс формы слова разряда: 0 — «тысяча», 1 — «тысячи», 2 — «тысяч». */
    private static int form(int triad) {
        int rest100 = triad % 100;
        int rest10 = triad % 10;
        if (rest100 >= 11 && rest100 <= 19) {
            return 2;
        }
        if (rest10 == 1) {
            return 0;
        }
        if (rest10 >= 2 && rest10 <= 4) {
            return 1;
        }
        return 2;
    }
}
