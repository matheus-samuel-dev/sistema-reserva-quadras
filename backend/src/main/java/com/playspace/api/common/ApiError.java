package com.playspace.api.common;

import java.time.OffsetDateTime;
import java.util.List;

public record ApiError(
        OffsetDateTime timestamp,
        int status,
        String error,
        List<String> details,
        String correlationId
) {
    public ApiError(OffsetDateTime timestamp, int status, String error, List<String> details) {
        this(timestamp, status, error, details, CorrelationIdFilter.currentCorrelationId());
    }

    public static ApiError of(int status, String error, List<String> details) {
        return new ApiError(
                OffsetDateTime.now(),
                status,
                error,
                details,
                CorrelationIdFilter.currentCorrelationId()
        );
    }
}
