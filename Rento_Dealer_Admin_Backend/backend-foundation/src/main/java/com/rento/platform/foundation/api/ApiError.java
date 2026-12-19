package com.rento.platform.foundation.api;

import java.net.URI;
import java.util.List;

public record ApiError(
        URI type,
        String title,
        int status,
        String code,
        String detail,
        String correlationId,
        List<FieldError> fieldErrors) {

    public record FieldError(String field, String code, String message) {
    }
}
