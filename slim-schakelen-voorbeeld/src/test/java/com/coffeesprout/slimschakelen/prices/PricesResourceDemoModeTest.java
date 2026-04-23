package com.coffeesprout.slimschakelen.prices;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.junit.QuarkusTestProfile;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

@QuarkusTest
@TestProfile(PricesResourceDemoModeTest.OfflineProfile.class)
class PricesResourceDemoModeTest {

    public static class OfflineProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                "slim-schakelen.demo-mode", "offline",
                // deliberate: even with a broken upstream URL the offline fallback must work
                "quarkus.rest-client.energyzero.url", "http://127.0.0.1:1");
        }
    }

    @Test
    void demoModeServesFromFallbackFile() {
        given()
            .queryParam("date", "2026-04-23")
            .queryParam("usageType", "electricity")
        .when()
            .get("/prices")
        .then()
            .statusCode(200)
            .body("prices.size()", greaterThanOrEqualTo(23))
            .body("prices[0]", hasKey("pricePerKwh"));
    }

    @Test
    void demoModeServesGasFromSuffixedFallbackFile() {
        given()
            .queryParam("date", "2026-04-23")
            .queryParam("usageType", "gas")
        .when()
            .get("/prices")
        .then()
            .statusCode(200)
            .body("prices[0]", hasKey("pricePerM3"))
            .body("prices[0]", not(hasKey("pricePerKwh")));
    }

    @Test
    void demoModeUnknownDateReturns404() {
        // No fallback file for 2026-04-24 → treat as horizon exceeded
        given()
            .queryParam("date", "2026-04-24")
            .queryParam("usageType", "electricity")
        .when()
            .get("/prices")
        .then()
            .statusCode(404)
            .body("error", equalTo("horizon_exceeded"));
    }

    @Test
    void demoModeGasWithoutGasFallbackDoesNotFallThroughToElectricityFile() {
        // 2026-04-24 has no file for either usage type, but critically we must not
        // fall back to the electricity file for a gas request even if one existed.
        given()
            .queryParam("date", "2026-04-24")
            .queryParam("usageType", "gas")
        .when()
            .get("/prices")
        .then()
            .statusCode(404)
            .body("error", equalTo("horizon_exceeded"));
    }
}
