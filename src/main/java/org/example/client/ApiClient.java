package org.example.client;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.example.model.ApiEndpoint;
import org.example.model.ApiResult;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

/** Calls an endpoint with REST Assured and records timing, status and payload checks. */
public final class ApiClient {

    private ApiClient() {
    }

    public static Response call(ApiEndpoint endpoint) {
        RequestSpecification spec = RestAssured.given()
                .relaxedHTTPSValidation()
                // URLs in apis.txt are already encoded; don't encode them twice.
                .urlEncodingEnabled(false)
                .header("Accept", "application/json")
                .headers(endpoint.headers());
        if ("POST".equals(endpoint.method())) {
            return spec.contentType("application/json").body("{}").when().post(endpoint.url());
        }
        return spec.when().get(endpoint.url());
    }

    /** Never throws: network failures are returned as a result with an error message. */
    public static ApiResult measure(ApiEndpoint endpoint, String runId, String username) {
        Instant now = Instant.now();
        try {
            Response response = call(endpoint);
            String body = response.asString();
            return new ApiResult(runId, endpoint.name(), username, endpoint.url(), now, response.statusCode(),
                    response.timeIn(TimeUnit.MILLISECONDS), body.getBytes().length,
                    isJson(response), null);
        } catch (Exception e) {
            return new ApiResult(runId, endpoint.name(), username, endpoint.url(), now, 0, 0, 0, false,
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static boolean isJson(Response response) {
        try {
            response.jsonPath().get("$");
            return !response.asString().isBlank();
        } catch (Exception e) {
            return false;
        }
    }
}
