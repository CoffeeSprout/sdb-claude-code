---
description: "Task list for the Day-ahead Prices Endpoint feature"
---

# Tasks: Day-ahead Prices Endpoint

**Input**: Design documents from `specs/001-prices-endpoint/`
**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md), [data-model.md](./data-model.md), [contracts/prices-api.yaml](./contracts/prices-api.yaml)

**Tests**: Included per project convention. `CLAUDE.md` mandates "Commit tests before beginning implementation" and "NEVER modify tests to make them pass". Each user-story phase writes the tests first.

**Concurrency model**: Virtual threads. The resource method is `@RunOnVirtualThread`; the REST client is blocking (research R-09).

**Open item**: FR-002 ("96 quarter-hour slots for electricity") contradicts the live EnergyZero upstream — see research R-01. These tasks ship with hourly electricity. If you resolve the contradiction before starting, adjust the assertions in T015/T016 accordingly.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: Which user story this task belongs to (US1 electricity, US2 gas, US3 partial, US4 horizon)
- Exact file paths are given in every task

## Path Conventions

Single Quarkus Maven module at the repo root. Main code under `src/main/java/com/coffeesprout/slimschakelen/…`, tests under `src/test/java/com/coffeesprout/slimschakelen/…`, resources under `src/main/resources/` and `src/test/resources/`.

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Bootstrap the Quarkus Maven project so code can compile and tests can run.

- [X] T001 Create Maven project skeleton at repo root: `pom.xml` declaring Java 21, the Quarkus 3.x BOM (`io.quarkus.platform:quarkus-bom`), and `io.quarkus:quarkus-maven-plugin`
- [X] T002 [P] Add runtime dependencies to `pom.xml`: `quarkus-rest`, `quarkus-rest-jackson`, `quarkus-rest-client-jackson`
- [X] T003 [P] Add test dependencies to `pom.xml`: `quarkus-junit5`, `io.rest-assured:rest-assured`
- [X] T004 [P] Create the Java package directories `src/main/java/com/coffeesprout/slimschakelen/prices/`, `src/main/java/com/coffeesprout/slimschakelen/prices/exceptions/`, `src/main/java/com/coffeesprout/slimschakelen/energyzero/`, `src/test/java/com/coffeesprout/slimschakelen/prices/`
- [X] T005 [P] Create `src/main/resources/application.properties` configuring the REST client: `quarkus.rest-client.energyzero.url=https://api.energyzero.nl`, `quarkus.rest-client.energyzero.connect-timeout=2000`, `quarkus.rest-client.energyzero.read-timeout=3000`
- [X] T006 [P] Create `src/test/resources/application.properties` mirroring the REST client config so `@QuarkusTest` runs pick up the same timeouts

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Domain types, upstream client, and exception plumbing shared by every user story.

**CRITICAL**: No user story phase can start until every task here is done.

- [X] T007 [P] Create `UsageType` enum (values `ELECTRICITY`, `GAS`) with `fromParam(String)` case-insensitive factory and fields `upstreamCode` (1/4) and `priceFieldName` (`pricePerKwh`/`pricePerM3`) in `src/main/java/com/coffeesprout/slimschakelen/prices/UsageType.java`
- [X] T008 [P] Create `HorizonExceededException` (runtime, carries requested date) in `src/main/java/com/coffeesprout/slimschakelen/prices/exceptions/HorizonExceededException.java`
- [X] T009 [P] Create `EnergyZeroUnavailableException` (runtime, wraps upstream cause) in `src/main/java/com/coffeesprout/slimschakelen/prices/exceptions/EnergyZeroUnavailableException.java`
- [X] T010 [P] Create `InvalidRequestException` (runtime, carries `error` identifier + `message`) in `src/main/java/com/coffeesprout/slimschakelen/prices/exceptions/InvalidRequestException.java`
- [X] T011 [P] Create `ErrorResponse` record `{ String error, String message }` in `src/main/java/com/coffeesprout/slimschakelen/prices/ErrorResponse.java`
- [X] T012 [P] Create `PriceSlot` sealed interface declaring `OffsetDateTime start()` and `OffsetDateTime end()` in `src/main/java/com/coffeesprout/slimschakelen/prices/PriceSlot.java`
- [X] T013 [P] Create `ElectricitySlot` record `{ OffsetDateTime start, OffsetDateTime end, BigDecimal pricePerKwh }` implementing `PriceSlot` in `src/main/java/com/coffeesprout/slimschakelen/prices/ElectricitySlot.java`
- [X] T014 [P] Create `GasSlot` record `{ OffsetDateTime start, OffsetDateTime end, BigDecimal pricePerM3 }` implementing `PriceSlot` in `src/main/java/com/coffeesprout/slimschakelen/prices/GasSlot.java`
- [X] T015 [P] Create `PricesResponse` record `{ List<PriceSlot> prices, boolean partial }` in `src/main/java/com/coffeesprout/slimschakelen/prices/PricesResponse.java`
- [X] T016 [P] Create `EnergyZeroPrice` record `{ Instant readingDate, BigDecimal price }` in `src/main/java/com/coffeesprout/slimschakelen/energyzero/EnergyZeroPrice.java`
- [X] T017 [P] Create `EnergyZeroResponse` record `{ List<EnergyZeroPrice> Prices, int intervalType, Instant fromDate, Instant tillDate, BigDecimal average }` (note capital `P` in `Prices` matching upstream) in `src/main/java/com/coffeesprout/slimschakelen/energyzero/EnergyZeroResponse.java`
- [X] T018 Create `EnergyZeroClient` interface annotated `@Path("/v1/energyprices")` and `@RegisterRestClient(configKey = "energyzero")` with a single `@GET` method taking `@QueryParam` `fromDate`, `tillDate`, `interval`, `usageType`, `inclBtw` and returning `EnergyZeroResponse` (blocking signature, no `Uni<>`) in `src/main/java/com/coffeesprout/slimschakelen/energyzero/EnergyZeroClient.java`
- [X] T019 [P] Create `PricesExceptionMapper` as a `@Provider` implementing `ExceptionMapper<RuntimeException>` that maps `InvalidRequestException` → 400, `HorizonExceededException` → 404, `EnergyZeroUnavailableException` → 502, with `ErrorResponse` body; other runtimes propagate. File: `src/main/java/com/coffeesprout/slimschakelen/prices/PricesExceptionMapper.java`

**Checkpoint**: Project compiles. No behavior yet; `./mvnw compile` must succeed before user-story phases begin.

---

## Phase 3: User Story 1 - Fetch electricity prices for a given day (Priority: P1) MVP

**Goal**: A single `GET /prices?date=YYYY-MM-DD&usageType=electricity` round-trip returns 200 OK with the day's hourly electricity slots, CET/CEST timestamps, BTW-inclusive €/kWh values, sorted ascending, `partial: false`. Invalid input returns 400.

**Independent Test**: `curl 'http://localhost:8080/prices?date=<yesterday>&usageType=electricity'` returns 200 with 24 slots; malformed `date` returns 400. No gas, no partial flag, no 404 required yet.

### Tests for User Story 1 (write first — must fail before implementation)

- [X] T020 [P] [US1] Write `SlotNormalizerTest` with these cases: 24 upstream hourly entries produce 24 `ElectricitySlot`s with CEST offset on a summer date; 25-entry input (inclusive `tillDate` boundary) is trimmed to 24; duplicate `readingDate`s are deduplicated; out-of-order input is sorted. File: `src/test/java/com/coffeesprout/slimschakelen/prices/SlotNormalizerTest.java`
- [X] T021 [P] [US1] Write `PricesResourceIT#electricityHappyPath` — `@QuarkusTest` calling `GET /prices?date=2026-04-21&usageType=electricity` via RestAssured, asserting `200`, `prices.size() == 24`, each slot has `pricePerKwh` and CEST-offset timestamps, `partial == false`. File: `src/test/java/com/coffeesprout/slimschakelen/prices/PricesResourceIT.java`
- [X] T022 [US1] Add `PricesResourceIT#missingDate` — request without `date` returns 400 with `error: missing_parameter`. Same file as T021.
- [X] T023 [US1] Add `PricesResourceIT#invalidDate` — `date=22-04-2026` returns 400 with `error: invalid_date`. Same file as T021.
- [X] T024 [US1] Add `PricesResourceIT#invalidUsageType` — `usageType=hydrogen` returns 400 with `error: invalid_usage_type`. Same file as T021.
- [X] T025 [US1] Run `./mvnw test -Dtest=SlotNormalizerTest,PricesResourceIT` and confirm all four tests fail for the right reason (class not found / 404 / no route). Commit the tests before moving on.

### Implementation for User Story 1

- [X] T026 [US1] Implement `SlotNormalizer.normalize(List<EnergyZeroPrice>, Instant tillInstant, UsageType, ZoneId)`: filter `readingDate < tillInstant`, sort ascending, deduplicate by `readingDate`, build `ElectricitySlot`s (UsageType.GAS path stubbed to throw `UnsupportedOperationException` for now — US2 implements it), with `start = readingDate.atZone(Europe/Amsterdam).toOffsetDateTime()` and `end = start.plus(slotDuration)`. File: `src/main/java/com/coffeesprout/slimschakelen/prices/SlotNormalizer.java`
- [X] T027 [US1] Implement `PricesService.getPrices(String dateParam, String usageTypeParam)`: parse inputs (throw `InvalidRequestException` on bad input), derive UTC window from `LocalDate + ZoneId.of("Europe/Amsterdam")`, call `EnergyZeroClient` with `inclBtw=true` and `interval=4`, delegate to `SlotNormalizer`, return `PricesResponse(slots, false)`. File: `src/main/java/com/coffeesprout/slimschakelen/prices/PricesService.java`
- [X] T028 [US1] Implement `PricesResource` with `@Path("/prices")`, a single `@GET` method annotated `@RunOnVirtualThread` and `@Produces(MediaType.APPLICATION_JSON)`, taking `@QueryParam("date")` and `@QueryParam("usageType")`, delegating to `PricesService`. Keep method body ≤ 30 lines. File: `src/main/java/com/coffeesprout/slimschakelen/prices/PricesResource.java`
- [X] T029 [US1] Run `./mvnw test -Dtest=SlotNormalizerTest,PricesResourceIT` and confirm all four US1 tests now pass. No other tests should have been touched.

**Checkpoint**: MVP. `GET /prices?…&usageType=electricity` works end-to-end against the real EnergyZero API. Demo-ready for electricity.

---

## Phase 4: User Story 2 - Fetch gas prices for a given day (Priority: P2)

**Goal**: `GET /prices?…&usageType=gas` returns 24 hourly slots with `pricePerM3` instead of `pricePerKwh`.

**Independent Test**: `curl 'http://localhost:8080/prices?date=<yesterday>&usageType=gas'` returns 200 with 24 `GasSlot`s, each with a `pricePerM3` field.

### Tests for User Story 2

- [X] T030 [P] [US2] Add `SlotNormalizerTest#gasEmitsGasSlot` — 24 upstream entries with `UsageType.GAS` produce 24 `GasSlot`s with `pricePerM3`. File: `src/test/java/com/coffeesprout/slimschakelen/prices/SlotNormalizerTest.java`
- [X] T031 [P] [US2] Add `PricesResourceIT#gasHappyPath` — `GET /prices?date=2026-04-21&usageType=gas` returns 200, 24 slots, each slot has `pricePerM3`, no `pricePerKwh` key present. File: `src/test/java/com/coffeesprout/slimschakelen/prices/PricesResourceIT.java`
- [X] T032 [US2] Run the two new tests and confirm they fail (normalizer throws `UnsupportedOperationException` for gas).

### Implementation for User Story 2

- [X] T033 [US2] Extend `SlotNormalizer.normalize(...)` to emit `GasSlot` records when `UsageType.GAS` is passed (replace the `UnsupportedOperationException` stub from T026). File: `src/main/java/com/coffeesprout/slimschakelen/prices/SlotNormalizer.java`
- [X] T034 [US2] Verify `PricesService` passes `usageType.upstreamCode()` (1 or 4) to `EnergyZeroClient` so gas requests hit `usageType=4`; adjust if T027 hard-coded `1`. File: `src/main/java/com/coffeesprout/slimschakelen/prices/PricesService.java`
- [X] T035 [US2] Run `./mvnw test` and confirm the two new tests pass and no US1 test regresses.

**Checkpoint**: Electricity and gas both work independently.

---

## Phase 5: User Story 3 - Graceful handling of partial-day data (Priority: P3)

**Goal**: When the upstream returns fewer slots than expected for the local calendar day, the response body has `partial: true` and omits the missing slots (no filler, no interpolation). DST days (23 or 25 hours) are NOT flagged partial.

**Independent Test**: Given an upstream response with 20 of 24 expected slots, the endpoint returns 200 with `partial: true` and `prices.size() == 20`; with all 24 present, `partial: false`; on a spring-forward day with 23 present, `partial: false`.

### Tests for User Story 3

- [X] T036 [P] [US3] Add `SlotNormalizerTest#partialWhenSlotsMissing` — 20 upstream entries on a normal day → output size 20, `partial == true`. File: `src/test/java/com/coffeesprout/slimschakelen/prices/SlotNormalizerTest.java`
- [X] T037 [P] [US3] Add `SlotNormalizerTest#notPartialWhenAllPresent` — 24 upstream entries on a normal day → `partial == false`. Same file.
- [X] T038 [P] [US3] Add `SlotNormalizerTest#dstSpringForwardNotPartial` — 23 upstream entries on 2026-03-29 (spring-forward) → `partial == false`, size 23. Same file.
- [X] T039 [P] [US3] Add `SlotNormalizerTest#dstFallBackNotPartial` — 25 upstream entries on 2026-10-25 (fall-back) → `partial == false`, size 25. Same file.
- [X] T040 [US3] Run `./mvnw test -Dtest=SlotNormalizerTest` and confirm the four new tests fail (partial is still always false).

### Implementation for User Story 3

- [X] T041 [US3] Extend `SlotNormalizer` to compute `expectedSlots = hoursInLocalDay × slotsPerHour`, where `hoursInLocalDay` comes from `Duration.between(startOfLocalDay, startOfNextLocalDay).toHours()` and `slotsPerHour` is inferred from the gap between the first two upstream entries (default 1 when only one entry remains). Return a result type carrying both the slot list and the `partial` boolean. File: `src/main/java/com/coffeesprout/slimschakelen/prices/SlotNormalizer.java`
- [X] T042 [US3] Update `PricesService.getPrices` to propagate the computed `partial` value into `PricesResponse`. File: `src/main/java/com/coffeesprout/slimschakelen/prices/PricesService.java`
- [X] T043 [US3] Run `./mvnw test` and confirm the four US3 tests pass and no earlier tests regress.

**Checkpoint**: `partial` flag correctly reflects upstream completeness, including DST edge cases.

---

## Phase 6: User Story 4 - Date outside the publication horizon (Priority: P3)

**Goal**: When the upstream returns HTTP 200 with an empty `Prices[]` array, the endpoint translates to HTTP 404 with `{"error": "horizon_exceeded", "message": "No prices available for <date>"}` instead of a success with zero slots.

**Independent Test**: `curl -i 'http://localhost:8080/prices?date=2026-12-31&usageType=electricity'` returns `HTTP/1.1 404 Not Found` with the `horizon_exceeded` body.

### Tests for User Story 4

- [X] T044 [P] [US4] Add `PricesResourceIT#horizonExceededFuture` — `date=2026-12-31` returns 404 with `error: horizon_exceeded` and `message` containing the requested date. File: `src/test/java/com/coffeesprout/slimschakelen/prices/PricesResourceIT.java`
- [X] T045 [P] [US4] Add `PricesResourceIT#horizonExceededDistantPast` — `date=2014-01-01` returns 404 with `error: horizon_exceeded`. Same file.
- [X] T046 [US4] Run `./mvnw test -Dtest=PricesResourceIT` and confirm the two new tests fail (currently returns 200 with empty prices).

### Implementation for User Story 4

- [X] T047 [US4] Update `PricesService.getPrices` to throw `HorizonExceededException(requestedDate)` when `EnergyZeroClient` returns an `EnergyZeroResponse` whose `Prices` list is empty, BEFORE invoking `SlotNormalizer`. File: `src/main/java/com/coffeesprout/slimschakelen/prices/PricesService.java`
- [X] T048 [US4] Confirm `PricesExceptionMapper` maps `HorizonExceededException` to `Response.status(404).entity(new ErrorResponse("horizon_exceeded", "No prices available for " + ex.getRequestedDate())).build()`. Adjust message template if T019 used a different wording. File: `src/main/java/com/coffeesprout/slimschakelen/prices/PricesExceptionMapper.java`
- [X] T049 [US4] Run `./mvnw test` and confirm all US4 tests pass and no earlier tests regress.

**Checkpoint**: All four user stories independently functional.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Round out behaviors that span stories (upstream-failure 502, DEMO_MODE, demo-night sanity checks).

- [X] T050 [P] Add `PricesResourceIT#upstreamUnavailable` — point the REST client at an unreachable URL via system property (`quarkus.rest-client.energyzero.url=http://127.0.0.1:1`) and assert 502 with `error: upstream_unavailable`. Implement the `@ClientExceptionMapper` or a wrapping try/catch in `PricesService` if needed to translate `ProcessingException`/`WebApplicationException` to `EnergyZeroUnavailableException`. Files: `src/test/java/com/coffeesprout/slimschakelen/prices/PricesResourceIT.java` (+ `src/main/java/com/coffeesprout/slimschakelen/prices/PricesService.java` if wrapping needed)
- [X] T051 [P] Implement `DEMO_MODE=offline` in `PricesService`: when `System.getenv("DEMO_MODE")` equals `offline`, short-circuit the REST client call and load `src/main/resources/fallback/energyzero-<date>.json` via the classpath (`Thread.currentThread().getContextClassLoader().getResourceAsStream(...)`). File: `src/main/java/com/coffeesprout/slimschakelen/prices/PricesService.java`
- [X] T052 [P] Pre-stage the demo fallback file `src/main/resources/fallback/energyzero-2026-04-23.json` by saving the upstream response for the demo date (either run the curl from quickstart.md and commit the result, or capture from a dev-mode probe)
- [X] T053 [P] Add `PricesResourceIT#demoModeOffline` — set `DEMO_MODE=offline`, assert `GET /prices?date=2026-04-23&usageType=electricity` returns 200 with slots sourced from the fallback file. File: `src/test/java/com/coffeesprout/slimschakelen/prices/PricesResourceIT.java`
- [X] T054 Run `quickstart.md` end-to-end: start `./mvnw quarkus:dev`, execute each `curl` recipe, confirm expected statuses and body shapes. Capture any deviations and open follow-up tickets.
- [X] T055 Verify dev-mode logs show handler threads named `quarkus-virtual-thread-N` during a request — confirms `@RunOnVirtualThread` is taking effect (research R-09). Log this as a manual verification note in a commit message.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)** → no dependencies; start here.
- **Phase 2 (Foundational)** → depends on Phase 1. Blocks all user stories.
- **Phase 3 (US1)** → depends on Phase 2. Is the MVP.
- **Phase 4 (US2)** → depends on Phase 3 (normalizer and service exist from US1; US2 only extends them).
- **Phase 5 (US3)** → depends on Phase 3 (normalizer exists; US3 adds partial computation). Independent of US2.
- **Phase 6 (US4)** → depends on Phase 3 (service exists; US4 adds empty-response branch). Independent of US2 and US3.
- **Phase 7 (Polish)** → depends on Phase 3 at minimum; individual polish tasks have their own dependencies noted below.

### Within each phase

- Within Phase 2 (Foundational): T018 (`EnergyZeroClient` interface) depends on T016 + T017 (its return type). All other foundational tasks are independent `[P]`.
- Within each user-story phase: **tests are written and must fail before implementation**, per `CLAUDE.md`.
- Within Phase 7: T053 depends on T051 + T052.

### Parallel Opportunities

- **Setup**: T002–T006 in parallel.
- **Foundational**: T007–T017 and T019 in parallel; T018 after T016+T017.
- **US2, US3, US4**: can be worked on by separate people in parallel once US1 (MVP) is merged.
- **Test authoring within a story**: every `[P]`-marked test in Phases 3–7 touches a different test method and can be drafted concurrently (they all land in the same file — serialise the actual commits to avoid merge conflicts, but the drafting is parallel).

---

## Implementation Strategy

### MVP first (US1 only)

1. Complete Phase 1 (Setup).
2. Complete Phase 2 (Foundational).
3. Complete Phase 3 (US1).
4. **STOP & VALIDATE**: run quickstart US1 paths. The demo has electricity working end-to-end.

### Incremental delivery beyond MVP

1. Merge US1. Demo electricity on its own.
2. Add US2 → demo gas alongside electricity.
3. Add US3 → demonstrate partial flag during the known 06:00–10:00 gap on the demo morning.
4. Add US4 → show the 404 behavior for a far-future date.
5. Polish: wire up DEMO_MODE fallback before the SDB evening as the network insurance policy.

### Parallel team strategy (if two people work on this)

- Person A: Phase 1 + Phase 2 + Phase 3 (MVP).
- Person B: waits for Phase 2, then tackles Phase 7 (DEMO_MODE + fallback file capture) in parallel with Person A on Phase 3 once the foundational types exist.
- After MVP merge: Person A on US3 + US4 (both touch `PricesService`; serialise), Person B on US2 (touches `SlotNormalizer`; independent file change). Finish with Polish.

---

## Notes

- `[P]` = different files, no dependencies on incomplete tasks.
- Every `[US*]` task commits tests first, runs them to confirm failure, then implements.
- Commit after each task or logical group; never amend a committed test to make a later implementation pass.
- Per `CLAUDE.md`: no mock objects. Tests either hit the real EnergyZero API or use the `DEMO_MODE=offline` fallback captured in T052.
- Keep every method ≤ 30 lines. If a method is growing past that, split it before finishing the task.
