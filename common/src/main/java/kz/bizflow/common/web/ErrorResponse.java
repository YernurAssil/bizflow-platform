package kz.bizflow.common.web;

import java.time.Instant;
import java.util.Map;

/** Единый формат ответа об ошибке для всех REST API. */
public record ErrorResponse(Instant timestamp, int status, String code, String message, String path,
                            Map<String, String> fieldErrors) {

    public static ErrorResponse of(int status, String code, String message, String path) {
        return new ErrorResponse(Instant.now(), status, code, message, path, Map.of());
    }
}
