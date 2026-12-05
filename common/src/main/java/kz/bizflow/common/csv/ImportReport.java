package kz.bizflow.common.csv;

import java.util.ArrayList;
import java.util.List;

/** Итог импорта: сколько строк добавлено, обновлено и пропущено, и почему. */
public final class ImportReport {

    /** Ошибка в строке файла. */
    public record RowError(int line, String message) {
    }

    /** Ответ API. В ответе не более 100 ошибок, чтобы не раздувать его на больших файлах. */
    public record Result(int total, int created, int updated, int skipped, List<RowError> errors, boolean dryRun) {
    }

    private int total;
    private int created;
    private int updated;
    private final List<RowError> errors = new ArrayList<>();

    public void created() {
        total++;
        created++;
    }

    public void updated() {
        total++;
        updated++;
    }

    public void failed(int line, String message) {
        total++;
        errors.add(new RowError(line, message));
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public Result result(boolean dryRun) {
        return new Result(total, created, updated, errors.size(), errors.stream().limit(100).toList(), dryRun);
    }
}
