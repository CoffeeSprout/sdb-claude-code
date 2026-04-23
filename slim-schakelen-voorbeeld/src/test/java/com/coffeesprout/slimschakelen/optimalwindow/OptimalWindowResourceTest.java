package com.coffeesprout.slimschakelen.optimalwindow;

import io.quarkus.test.junit.QuarkusTest;

import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
class OptimalWindowResourceTest {

    // Deadline far enough in the future that it never accidentally lands in the
    // past when these tests run, but any of these assertions fail BEFORE the
    // upstream call — so its exact value doesn't really matter.
    private static final String ANY_FUTURE_DEADLINE = "2099-12-31T23:00:00+01:00";

    @Test
    void missingDurationHoursReturns400() {
        given()
            .queryParam("deadline", ANY_FUTURE_DEADLINE)
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("missing_parameter"));
    }

    @Test
    void zeroDurationHoursReturns400() {
        given()
            .queryParam("durationHours", "0")
            .queryParam("deadline", ANY_FUTURE_DEADLINE)
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("invalid_duration"));
    }

    @Test
    void negativeDurationHoursReturns400() {
        given()
            .queryParam("durationHours", "-1")
            .queryParam("deadline", ANY_FUTURE_DEADLINE)
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("invalid_duration"));
    }

    @Test
    void nonNumericDurationHoursReturns400() {
        given()
            .queryParam("durationHours", "abc")
            .queryParam("deadline", ANY_FUTURE_DEADLINE)
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("invalid_duration"));
    }

    @Test
    void missingDeadlineReturns400() {
        given()
            .queryParam("durationHours", "3")
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("missing_parameter"));
    }

    @Test
    void invalidDeadlineFormatReturns400() {
        given()
            .queryParam("durationHours", "3")
            .queryParam("deadline", "not-a-date")
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("invalid_deadline"));
    }

    @Test
    void deadlineInThePastReturns400() {
        given()
            .queryParam("durationHours", "3")
            .queryParam("deadline", "2000-01-01T00:00:00+01:00")
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("invalid_deadline"));
    }

    @Test
    void missingUsageTypeReturns400() {
        given()
            .queryParam("durationHours", "3")
            .queryParam("deadline", ANY_FUTURE_DEADLINE)
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("missing_parameter"));
    }

    @Test
    void invalidUsageTypeReturns400() {
        given()
            .queryParam("durationHours", "3")
            .queryParam("deadline", ANY_FUTURE_DEADLINE)
            .queryParam("usageType", "hydrogen")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(400)
            .body("error", equalTo("invalid_usage_type"));
    }
}
