package org.example.model;

import java.time.Instant;

/** One measured call to an API by one user, belonging to one run. */
public record ApiResult(String runId, String apiName, String username, String url, Instant timestamp,
                        int statusCode, long responseTimeMs, long sizeBytes, boolean validJson, String error) {

    public boolean isSuccess() {
        return error == null && statusCode >= 200 && statusCode < 300;
    }
}
