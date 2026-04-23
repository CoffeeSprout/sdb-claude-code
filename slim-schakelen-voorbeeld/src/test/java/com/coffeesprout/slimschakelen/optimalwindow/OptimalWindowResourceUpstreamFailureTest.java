package com.coffeesprout.slimschakelen.optimalwindow;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
@TestProfile(OptimalWindowResourceUpstreamFailureTest.UnreachableUpstreamProfile.class)
class OptimalWindowResourceUpstreamFailureTest {

    public static class UnreachableUpstreamProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                "quarkus.rest-client.energyzero.url", "http://127.0.0.1:1",
                "quarkus.rest-client.energyzero.connect-timeout", "500",
                "quarkus.rest-client.energyzero.read-timeout", "500"
            );
        }
    }

    @Test
    void upstreamUnreachableReturns502() {
        given()
            .queryParam("durationHours", "3")
            .queryParam("deadline", "2099-12-31T23:00:00+01:00")
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(502)
            .body("error", equalTo("upstream_unavailable"));
    }
}
