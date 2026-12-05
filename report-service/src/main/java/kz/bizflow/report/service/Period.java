package kz.bizflow.report.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;

/** Отчётный период [from, to) и предыдущий период той же длительности. */
public record Period(Instant from, Instant to, String label) {

    public enum Kind { DAY, WEEK, MONTH, QUARTER, YEAR }

    public static Period current(Kind kind, ZoneId zone, LocalDate today) {
        LocalDate start = switch (kind) {
            case DAY -> today;
            case WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> today.withDayOfMonth(1);
            case QUARTER -> today.with(IsoFields.DAY_OF_QUARTER, 1);
            case YEAR -> today.withDayOfYear(1);
        };
        LocalDate end = next(kind, start);
        return new Period(start.atStartOfDay(zone).toInstant(), end.atStartOfDay(zone).toInstant(),
                start + " — " + end.minusDays(1));
    }

    public static Period previous(Kind kind, ZoneId zone, LocalDate today) {
        Period cur = current(kind, zone, today);
        LocalDate curStart = LocalDate.ofInstant(cur.from(), zone);
        LocalDate prevStart = switch (kind) {
            case DAY -> curStart.minusDays(1);
            case WEEK -> curStart.minusWeeks(1);
            case MONTH -> curStart.minusMonths(1);
            case QUARTER -> curStart.minusMonths(3);
            case YEAR -> curStart.minusYears(1);
        };
        return new Period(prevStart.atStartOfDay(zone).toInstant(), cur.from(), prevStart + " — " + curStart.minusDays(1));
    }

    public static Period of(LocalDate from, LocalDate toInclusive, ZoneId zone) {
        return new Period(from.atStartOfDay(zone).toInstant(), toInclusive.plusDays(1).atStartOfDay(zone).toInstant(),
                from + " — " + toInclusive);
    }

    private static LocalDate next(Kind kind, LocalDate start) {
        return switch (kind) {
            case DAY -> start.plusDays(1);
            case WEEK -> start.plusWeeks(1);
            case MONTH -> start.plusMonths(1);
            case QUARTER -> start.plusMonths(3);
            case YEAR -> start.plusYears(1);
        };
    }
}
