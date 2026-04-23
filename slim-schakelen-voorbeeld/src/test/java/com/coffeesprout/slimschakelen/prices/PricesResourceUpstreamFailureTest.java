package com.coffeesprout.slimschakelen.prices;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
@TestProfile(PricesResourceUpstreamFailureTest.UnreachableUpstreamProfile.class)
class PricesResourceUpstreamFailureTest {

    public static class UnreachableUpstreamProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                // 127.0.0.1:1 is reserved and unreachable — guaranteed fast connection refused
                "quarkus.rest-client.energyzero.url", "http://127.0.0.1:1",
                "quarkus.rest-client.energyzero.connect-timeout", "500",
                "quarkus.rest-client.energyzero.read-timeout", "500");
        }
    }

    @Test
    void upstreamUnreachableReturns502() {
        given()
            .queryParam("date", "2026-04-21")
            .queryParam("usageType", "electricity")
        .when()
            .get("/prices")
        .then()
            .statusCode(502)
            .body("error", equalTo("upstream_unavailable"));
    }
}
