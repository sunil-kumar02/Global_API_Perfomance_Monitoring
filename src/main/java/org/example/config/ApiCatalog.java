package org.example.config;

import org.example.model.ApiEndpoint;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads the API list from the classpath resource apis.txt (format: name|url[|METHOD[|k=v;k2=v2 headers]], default GET). */
public final class ApiCatalog {

    private ApiCatalog() {
    }

    public static List<ApiEndpoint> load() {
        List<ApiEndpoint> endpoints = new ArrayList<>();
        try (InputStream in = ApiCatalog.class.getResourceAsStream("/apis.txt")) {
            if (in == null) {
                throw new IllegalStateException("apis.txt not found on classpath");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                // URLs never contain '|', so split on it: name|url[|METHOD]
                String[] parts = line.split("\\|");
                if (parts.length < 2 || parts[0].isBlank()) {
                    throw new IllegalStateException("Bad line in apis.txt: " + line);
                }
                String method = parts.length > 2 ? parts[2].trim().toUpperCase() : "GET";
                Map<String, String> headers = new LinkedHashMap<>();
                if (parts.length > 3) {
                    for (String pair : parts[3].split(";")) {
                        int eq = pair.indexOf('=');
                        if (eq > 0) {
                            headers.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
                        }
                    }
                }
                endpoints.add(new ApiEndpoint(parts[0].trim(), parts[1].trim(), method, headers));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read apis.txt", e);
        }
        return endpoints;
    }
}
