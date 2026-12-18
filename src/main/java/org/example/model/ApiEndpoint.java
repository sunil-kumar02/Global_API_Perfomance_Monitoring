package org.example.model;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An API from apis.txt. The url and header values may contain the placeholders
 * {username}, {mobile} and {imsId}, which are filled per user by {@link #forUser(User)}.
 */
public record ApiEndpoint(String name, String url, String method, Map<String, String> headers) {

    public ApiEndpoint forUser(User user) {
        Map<String, String> resolvedHeaders = new LinkedHashMap<>();
        headers.forEach((k, v) -> resolvedHeaders.put(k, fill(v, user, false)));
        return new ApiEndpoint(name, fill(url, user, true), method, resolvedHeaders);
    }

    private static String fill(String text, User user, boolean urlEncode) {
        return text
                .replace("{username}", value(user.username(), urlEncode))
                .replace("{mobile}", value(user.mobile(), urlEncode))
                .replace("{imsId}", value(user.imsId(), urlEncode));
    }

    // The client sends URLs as written (no second encoding), so user values are encoded here.
    private static String value(String raw, boolean urlEncode) {
        return urlEncode ? URLEncoder.encode(raw, StandardCharsets.UTF_8) : raw;
    }
}
