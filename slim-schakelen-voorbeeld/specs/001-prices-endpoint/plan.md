# Implementation Plan: Day-ahead Prices Endpoint

**Branch**: `001-prices-endpoint` | **Date**: 2026-04-22 | **Spec**: [spec.md](./spec.md)
**Input**: Feature specification from `specs/001-prices-endpoint/spec.md`

## Summary

Expose `GET /prices?date=YYYY-MM-DD&usageType=electricity|gas` as a thin REST façade over the EnergyZero day-ahead price API. The service converts the requested Dutch calendar day into a UTC range, calls the upstream with 21% BTW inclusive, normalises the response into a sorted `prices[]` list with CET/CEST timestamps, computes a `partial` flag from expected-vs-received slot counts, maps horizon-exceeded dates to `404`, upstream failures to `502`, and input errors to `400`.

**One unresolved contradiction with the spec**: the spec requires 96 quarter-hour slots for electricity. The real EnergyZero `/v1/energyprices` endpoint returns an empty `Prices` array for `interval=3` at the time of this plan — only `interval=4` (hourly) yields data. The plan ships with hourly electricity behavior and surfaces this as a research finding to resolve after plan approval (see `research.md` R-01). The data model and code path are structured so that flipping the upstream interval produces quarter-hour output with no code changes once EnergyZero enables it.

## Technical Context

**Language/Version**: Java 21 (virtual-thread-capable runtime is required)
**Primary Dependencies**:
- Quarkus 3.x (REST + Qute are already declared future-deps; only REST needed in this slice)
- `quarkus-rest` + `quarkus-rest-jackson` for the inbound `GET /prices`
- `quarkus-rest-client-jackson` for the outbound EnergyZero call (blocking signatures, no Mutiny / no `Uni<>`)
- `io.smallrye.common.annotation.RunOnVirtualThread` (ships transitively with Quarkus) to mount the endpoint on a virtual thread
- Jackson (transitive) for JSON

**Concurrency model**: Virtual threads, not reactive. The `@GET` method on `PricesResource` is annotated `@RunOnVirtualThread`; the REST client interface declares blocking return types (plain `EnergyZeroResponse`, not `Uni<EnergyZeroResponse>`). Per Quarkus guidance, this gives us the thread-per-request mental model while still offloading the HTTP I/O from the event-loop carrier thread. Fits the demo's single-digit req/min load with zero reactive boilerplate.
**Storage**: None. In-memory only; upstream fetched per request in v1.
**Testing**: JUnit 5 + RestAssured for HTTP tests; WireMock (optional) only for upstream-failure simulation, otherwise exercise the real upstream or the `DEMO_MODE=offline` fallback.
**Target Platform**: JVM on developer laptop / demo machine (macOS 14+, Linux).
**Project Type**: Single Quarkus web-service module (Maven, existing empty project root).
**Performance Goals**: `GET /prices` p95 ≤ 2 s including upstream latency (SC-001); `404` for horizon ≤ 1 s (SC-003).
**Constraints**:
- No database, no auth, no caching (v1 per CLAUDE.md).
- Timestamps in the response MUST carry CET/CEST offset (spec clarification).
- Prices MUST be BTW-inclusive (spec clarification).
- Upstream failures MUST map to HTTP 502 (spec clarification).
- Per-request upstream fetch; timeout budget must fit inside the 2 s p95 envelope.
**Scale/Scope**: Demo scale — single user, ≤ 10 requests/minute during the 2026-04-23 SDB talk.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

The project's `.specify/memory/constitution.md` is unfilled (placeholder template). No formal principles have been ratified. Apply the project conventions from `CLAUDE.md` as de-facto constitution:

| Rule | Source | Compliance |
|---|---|---|
| Methods < 30 lines, one responsibility | `CLAUDE.md` | Enforced in code review; services split into `EnergyZeroClient`, `PricesService`, `PricesResource` |
| No mock objects in tests unless asked | `CLAUDE.md` | Tests exercise the real upstream; `DEMO_MODE=offline` provides the deterministic alternative |
| Do not modify tests to pass | `CLAUDE.md` | Tests committed before implementation |
| Prefer separate classes over inner static classes (exception: service-specific exceptions) | `CLAUDE.md` | Each class in its own file; `HorizonExceededException` / `EnergyZeroUnavailableException` are top-level |

**Result**: PASS. No violations, no justification needed.

## Project Structure

### Documentation (this feature)

```text
specs/001-prices-endpoint/
├── plan.md                # This file
├── spec.md                # Feature spec (frozen + clarified)
├── research.md            # Phase 0 output — upstream API findings + tech choices
├── data-model.md          # Phase 1 output — PriceSlot / PricesResponse / ErrorResponse
├── quickstart.md          # Phase 1 output — how to run + test the endpoint
├── contracts/
│   └── prices-api.yaml    # OpenAPI contract for GET /prices
└── checklists/
    └── requirements.md    # Spec-quality checklist (from /speckit.specify)
```

### Source Code (repository root)

Single Quarkus Maven module:

```text
pom.xml
src/main/java/com/coffeesprout/slimschakelen/
├── prices/
│   ├── PricesResource.java              # JAX-RS @Path("/prices"), @RunOnVirtualThread — thin
│   ├── PricesService.java               # Orchestrates upstream call + normalisation (blocking)
│   ├── PricesResponse.java              # record { prices: [...], partial: bool }
│   ├── PriceSlot.java                   # sealed interface + 2 record impls (electricity/gas)
│   ├── UsageType.java                   # enum ELECTRICITY, GAS
│   ├── SlotNormalizer.java              # UTC→CET, tillDate-boundary trim, dedupe, sort, gap detection
│   ├── ErrorResponse.java               # record { error, message }
│   └── PricesExceptionMapper.java       # Maps domain exceptions → HTTP status
├── prices/exceptions/
│   ├── HorizonExceededException.java
│   ├── EnergyZeroUnavailableException.java
│   └── InvalidRequestException.java
└── energyzero/
    ├── EnergyZeroClient.java            # @RegisterRestClient interface, blocking signatures
    ├── EnergyZeroResponse.java          # record matching upstream JSON
    └── EnergyZeroPrice.java             # record { readingDate, price }

src/main/resources/
├── application.properties               # REST client URL, timeouts, logging
└── fallback/
    └── energyzero-2026-04-22.json       # Pre-staged DEMO_MODE=offline sample

src/test/java/com/coffeesprout/slimschakelen/prices/
├── PricesResourceIT.java                # @QuarkusTest — happy path, 400, 404, partial
├── SlotNormalizerTest.java              # Pure unit tests for the date-math
└── UsageTypeTest.java                   # Parameterized validation

src/test/resources/
└── application.properties               # Test-time quarkus.rest-client config
```

**Structure Decision**: Single Quarkus module. Two packages: `prices` (inbound REST + domain) and `energyzero` (outbound REST client + upstream JSON records). `SlotNormalizer` is a pure class for easy unit testing of UTC→CET, tillDate trimming, DST handling, and gap detection. `PricesResource` stays thin (≤ 30 lines) and delegates to `PricesService`.

## Phase 0: Outline & Research

See [research.md](./research.md) for full write-up. Summary of decisions:

- **R-01 — Quarter-hour vs hourly for electricity**: `interval=3` returns empty from EnergyZero as of 2026-04-22. Ship v1 with `interval=4` (hourly) for both usage types. Expected-slot-count computed from the actual response's slot duration — so when EnergyZero flips on quarter-hour, the partial-flag math still works without code change.
- **R-02 — Dutch day boundary**: Compute window from `LocalDate` + `ZoneId.of("Europe/Amsterdam")`; JDK handles DST.
- **R-03 — Upstream `tillDate` is inclusive**: drop trailing boundary entry in `SlotNormalizer`.
- **R-04 — Out-of-horizon detection**: upstream returns HTTP 200 + empty `Prices[]` for unavailable dates; service translates to `404 horizon_exceeded`.
- **R-05 — Partial flag semantics**: `partial = received < expected_for_that_day`; never interpolate.
- **R-06 — Timeout budget**: `connect-timeout=2000`, `read-timeout=3000` fits SC-001.
- **R-07 — BTW inclusion**: pass `inclBtw=true` upstream; 21% VAT applied upstream.
- **R-08 — Error payload**: `{ "error": "<id>", "message": "<text>" }` — identifiers `invalid_date`, `invalid_usage_type`, `missing_parameter`, `horizon_exceeded`, `upstream_unavailable`.
- **R-09 — Concurrency model: virtual threads, not reactive**: Resource method annotated `@RunOnVirtualThread`; REST client declares blocking signatures. Avoids `Uni<>`/`Multi<>` plumbing for a demo-scale service and keeps exception handling straightforward (`try`/`catch` in `PricesService`).

## Phase 1: Design & Contracts

- [data-model.md](./data-model.md) — `UsageType`, `PriceSlot` sealed interface, `PricesResponse`, `ErrorResponse`
- [contracts/prices-api.yaml](./contracts/prices-api.yaml) — OpenAPI 3.1 spec for `GET /prices`
- [quickstart.md](./quickstart.md) — run + curl recipes

Agent context (`CLAUDE.md`) is updated in the final step to reference this plan between SPECKIT markers.

## Complexity Tracking

No constitution violations to track.

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| *(none)* | | |
