package org.example;

import io.restassured.response.Response;
import org.example.client.ApiClient;
import org.example.config.ApiCatalog;
import org.example.config.UserCatalog;
import org.example.model.ApiEndpoint;
import org.example.model.User;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** Validates status code, response time and payload for every API in apis.txt, using the first user. */
public class ApiValidationTest {

    private static final long MAX_RESPONSE_MS = Long.getLong("max.response.ms", 3000);

    @DataProvider(name = "apis")
    public Object[][] apis() {
        User user = UserCatalog.load().get(0);
        return ApiCatalog.load().stream().map(e -> new Object[]{e.forUser(user)}).toArray(Object[][]::new);
    }

    @Test(dataProvider = "apis")
    public void apiRespondsCorrectly(ApiEndpoint endpoint) {
        Response response = ApiClient.call(endpoint);

        Assert.assertEquals(response.statusCode(), 200, endpoint.name() + " status code");
        Assert.assertTrue(response.time() <= MAX_RESPONSE_MS,
                endpoint.name() + " took " + response.time() + "ms, limit " + MAX_RESPONSE_MS + "ms");
        Assert.assertFalse(response.asString().isBlank(), endpoint.name() + " empty body");
        // Throws if the payload is not parseable JSON.
        Assert.assertNotNull(response.jsonPath().get("$"), endpoint.name() + " JSON payload");
    }
}
