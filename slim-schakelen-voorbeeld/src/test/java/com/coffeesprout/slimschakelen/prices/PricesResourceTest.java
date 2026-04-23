package com.coffeesprout.slimschakelen.prices;

import io.quarkus.test.junit.QuarkusTest;

import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

@QuarkusTest
class PricesResourceTest {

    // A safe "yesterday" date for the demo that has published, stable prices.
    // If the CI clock moves past this, update this constant — tests intentionally
    // use a fixed past date to stay deterministic.
    private static final String STABLE_PAST_DATE = "2026-04-21";

    @Test
    void electricityHappyPath() {
        given()
            .queryParam("date", STABLE_PAST_DATE)
            .queryParam("usageType", "electricity")
        .when()
            .get("/prices")
        .then()
            .statusCode(200)
            .body("partial", equalTo(false))
            .body("prices.size()", greaterThanOrEqualTo(23))  // DST-safe lower bound
            .body("prices[0]", hasKey("pricePerKwh"))
            .body("prices[0].start", containsString("+02:00"))  // CEST in April
            .body("prices[0]", not(hasKey("pricePerM3")));
    }

    @Test
    void missingDateReturns400() {
        given()
            .queryParam("usageType", "electricity")
        .when()
            .get("/prices")
        .then()
            .statusCode(400)
            .body("error", equalTo("missing_parameter"));
    }

    @Test
    void invalidDateFormatReturns400() {
        given()
            .queryParam("date", "22-04-2026")
            .queryParam("usageType", "electricity")
        .when()
            .get("/prices")
        .then()
            .statusCode(400)
            .body("error", equalTo("invalid_date"));
    }

    @Test
    void gasHappyPath() {
        given()
            .queryParam("date", STABLE_PAST_DATE)
            .queryParam("usageType", "gas")
        .when()
            .get("/prices")
        .then()
            .statusCode(200)
            .body("partial", equalTo(false))
            .body("prices.size()", greaterThanOrEqualTo(23))
            .body("prices[0]", hasKey("pricePerM3"))
            .body("prices[0]", not(hasKey("pricePerKwh")))
            .body("prices[0].start", containsString("+02:00"));
    }

    @Test
    void invalidUsageTypeReturns400() {
        given()
            .queryParam("date", STABLE_PAST_DATE)
            .queryParam("usageType", "hydrogen")
        .when()
            .get("/prices")
        .then()
            .statusCode(400)
            .body("error", equalTo("invalid_usage_type"));
    }

    @Test
    void horizonExceededFutureReturns404() {
        given()
            .queryParam("date", "2026-12-31")
            .queryParam("usageType", "electricity")
        .when()
            .get("/prices")
        .then()
            .statusCode(404)
            .body("error", equalTo("horizon_exceeded"))
            .body("message", containsString("2026-12-31"));
    }

    @Test
    void horizonExceededDistantPastReturns404() {
        given()
            .queryParam("date", "2014-01-01")
            .queryParam("usageType", "electricity")
        .when()
            .get("/prices")
        .then()
            .statusCode(404)
            .body("error", equalTo("horizon_exceeded"));
    }
}
