package com.coffeesprout.slimschakelen.optimalwindow;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
@TestProfile(OptimalWindowResourceDemoModeTest.OfflineProfile.class)
class OptimalWindowResourceDemoModeTest {

    /** Fallback electricity/gas data exists for 2026-04-23 only, so pin
     * the clock into the middle of 2026-04-22 Amsterdam time — then
     * deadlines in the first ~20 hours of 2026-04-23 can be served from
     * classpath fallback without needing additional data files. */
    public static class OfflineProfile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                "slim-schakelen.demo-mode", "offline",
                "quarkus.rest-client.energyzero.url", "http://127.0.0.1:1",
                "slim-schakelen.clock.fixed-instant", "2026-04-22T08:00:00Z"
            );
        }
    }

    @Test
    void electricityHappyPathReturnsChosenWindow() {
        given()
            .queryParam("durationHours", "3")
            .queryParam("deadline", "2026-04-23T20:00:00+02:00")
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(200)
            .body("startTime", containsString("+02:00"))
            .body("endTime", containsString("+02:00"))
            .body("averagePrice", notNullValue())
            .body("savingsVsWorst", notNullValue())
            .body("partial", equalTo(false))
            .body("pricesPerSlot.size()", equalTo(3));
    }

    @Test
    void floatDurationIsHonoured() {
        // 2.5h of gas @ hourly slots → round(2.5 * 1) = 3 slots (3h effective window)
        given()
            .queryParam("durationHours", "2.5")
            .queryParam("deadline", "2026-04-23T20:00:00+02:00")
            .queryParam("usageType", "gas")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(200)
            .body("pricesPerSlot.size()", equalTo(3));
    }

    @Test
    void gasHappyPathUsesHourlySlots() {
        given()
            .queryParam("durationHours", "2")
            .queryParam("deadline", "2026-04-23T20:00:00+02:00")
            .queryParam("usageType", "gas")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(200)
            .body("pricesPerSlot.size()", equalTo(2))
            .body("pricesPerSlot[0]", hasKey("price"))
            .body("pricesPerSlot[0].start", containsString("+02:00"));
    }

    @Test
    void deadlineBeyondAvailableDataReturns422WithKnownUntil() {
        given()
            .queryParam("durationHours", "3")
            .queryParam("deadline", "2026-12-01T12:00:00+01:00")
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(422)
            .body("error", equalTo("horizon_exceeded"))
            .body("knownUntil", notNullValue())
            .body("message", nullValue());
    }

    @Test
    void durationExceedingAvailableSlotsReturns422() {
        given()
            .queryParam("durationHours", "1000")
            .queryParam("deadline", "2026-04-23T20:00:00+02:00")
            .queryParam("usageType", "electricity")
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(422)
            .body("error", equalTo("duration_exceeds_window"));
    }

    @Test
    void deadlineWithNoDataAtAllReturns422HorizonExceeded() {
        // Deadline is inside 2026-04-24, for which no fallback file exists
        // in either usageType. Fetch returns zero slots.
        given()
            .queryParam("durationHours", "1")
            .queryParam("deadline", "2026-04-24T12:00:00+02:00")
            .queryParam("usageType", "gas")  // gas has no legacy fallback, only suffixed
        .when()
            .get("/optimal-window")
        .then()
            .statusCode(422)
            .body("error", equalTo("horizon_exceeded"))
            .body("knownUntil", notNullValue());
    }
}
