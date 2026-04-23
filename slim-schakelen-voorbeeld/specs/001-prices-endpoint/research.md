# Research: Day-ahead Prices Endpoint

**Date**: 2026-04-22
**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

Research was driven by two user directives: use Context7 for framework docs, and probe the actual EnergyZero API. Both were executed; findings below.

---

## R-01 — Quarter-hour interval (`interval=3`) returns empty from EnergyZero

**Decision**: Ship v1 with hourly electricity (`interval=4`). Revisit once EnergyZero enables quarter-hour via this endpoint.

**Rationale**: `CLAUDE.md` documents `interval=3` as yielding 96 quarter-hour slots for electricity since 2026-01-01. Probing the live endpoint on 2026-04-22 contradicts that:

```
GET /v1/energyprices?fromDate=2026-04-20T22:00Z&tillDate=2026-04-21T22:00Z&interval=3&usageType=1&inclBtw=true
→ 200 OK, { "Prices": [], "intervalType": 3, "average": 0 }

GET …?interval=4 (same window)
→ 200 OK, { "Prices": [ 25 entries … ], "intervalType": 4, "average": 0.07 }
```

Repeated on 2026-02-15 with the same `interval=3`: also empty. Tried candidate path variants (`/v1/energyprices/15min`, `/v1/energyprices/quarterly`, `/v2/energyprices`): all 404. Conclusion: EPEX may publish quarter-hour prices since 2026-01-01, but EnergyZero's `/v1/energyprices` endpoint does not currently expose them. The CLAUDE.md note was aspirational / based on EPEX publication rather than EnergyZero availability.

**Impact on spec**: The spec's FR-002 ("96 quarter-hour slots") is not satisfiable against the live upstream today. Two options:

1. **Ship hourly for electricity now (CHOSEN)** — pass `interval=4`, return 24 hourly slots for both usage types. Keep `SlotNormalizer` intervals-agnostic by computing `expected_slots = hours_in_day / (upstream_slot_duration_in_hours)`, so when EnergyZero flips on quarter-hour we get 96-slot behavior for free. Update spec FR-002 from "96 quarter-hour" to "the granularity EnergyZero publishes for the requested day" after plan approval.
2. Reject the feature as currently specified and block until upstream changes. Not recommended — blocks the SDB demo.

**Alternatives considered**:
- Interpolate 4 quarter-hour slots from each hourly price: violates FR-008 (no fabrication).
- Source from a different provider (Entso-E transparency platform, Tibber): out of scope for a demo slice.

**Action after plan approval**: the user should decide whether to (a) relax spec FR-002 or (b) stop here and wait.

---

## R-02 — Dutch calendar day → UTC window

**Decision**: Use `LocalDate.parse(dateParam).atStartOfDay(ZoneId.of("Europe/Amsterdam"))` and `.plusDays(1)` to derive `[fromDate, tillDate)` in UTC via `.toInstant()`.

**Rationale**: EnergyZero returns UTC timestamps, but a "Dutch calendar day" shifts with DST:

| Date | Local zone | UTC window (half-open) |
|---|---|---|
| 2026-01-15 | CET (+01:00) | `[2026-01-14T23:00Z, 2026-01-15T23:00Z)` |
| 2026-07-15 | CEST (+02:00) | `[2026-07-14T22:00Z, 2026-07-15T22:00Z)` |
| 2026-03-29 (spring-forward) | CET→CEST | 23-hour day |
| 2026-10-25 (fall-back) | CEST→CET | 25-hour day |

The `java.time` API handles DST correctly when you go `LocalDate → ZonedDateTime(Europe/Amsterdam) → Instant`. Do not do arithmetic on UTC offsets directly — spring-forward/fall-back days have different durations.

**Alternatives considered**: Hard-coded `+01:00` or `+02:00` offsets — rejected because they break twice a year.

---

## R-03 — Upstream `tillDate` is inclusive of the boundary

**Decision**: Pass `tillDate = startOfNextLocalDay.toInstant()` exactly, and in `SlotNormalizer` drop any slot whose `readingDate >= tillDate` (equivalently, `end > requestedEnd`).

**Rationale**: For the window `2026-04-20T22:00Z → 2026-04-21T22:00Z` with `interval=4` (hourly), EnergyZero returned **25 entries** — hours 22, 23, 00..21 of the next day, plus the boundary at 22:00Z on the 21st. Documenting this as "`tillDate` is inclusive" isn't strictly right either — it behaves like `>= from AND <= till`. Regardless: normalising in our code by filtering `readingDate < tillDate` yields exactly 24 hourly entries (or 96 quarter-hour when those come online).

**Alternatives considered**:
- Pass `tillDate = tillDate - 1ms`: fragile and assumes upstream time resolution.
- Trust the upstream: leaves a bogus 25th entry in our response, breaking FR-005 (contiguous half-open slots).

---

## R-04 — Horizon-exceeded detection: upstream returns 200 + empty `Prices[]`

**Decision**: If upstream succeeds (2xx) but `Prices[]` is empty, throw `HorizonExceededException` → 404 regardless of whether the date is past or future. The spec's horizon semantics (FR-009) cover both directions.

**Rationale**: Probed `2026-05-10` (well beyond publication horizon on 2026-04-22):

```
GET /v1/energyprices?fromDate=2026-05-10T00:00Z&tillDate=2026-05-11T00:00Z&interval=4&usageType=1&inclBtw=true
→ 200 OK, { "Prices": [], "average": 0 }
```

No status-code signal from the upstream that the date is out of range. The only usable signal is "empty array" + "we know today's date". Simpler: treat *any* empty-Prices response as out-of-horizon and 404. This conflates "we genuinely have no data for that day" with "day is beyond horizon", but both are identical from the caller's perspective (the requested day's prices don't exist). The `error` identifier `horizon_exceeded` captures this.

**Alternatives considered**:
- Branch on `requestedDate >= today` vs `< today`: adds complexity with no caller-visible benefit.
- Return 200 with an empty `prices[]` array and `partial: true`: misleads the caller about whether data might appear later.

---

## R-05 — `partial` flag semantics

**Decision**: `expected_slots = (window_hours_for_that_date / upstream_slot_duration_hours)`. `partial = received < expected`. Compute `window_hours_for_that_date` from the `Duration` between `fromInstant` and `tillInstant`; compute `upstream_slot_duration_hours` from the time gap between the first two slots in the response (default to 1 if < 2 slots).

**Rationale**: This makes the logic interval-agnostic so it survives R-01 being resolved. DST days fall out correctly:

| Day | Window hours | Hourly slots | Quarter-hour slots |
|---|---|---|---|
| Normal | 24 | 24 | 96 |
| Spring-forward (March) | 23 | 23 | 92 |
| Fall-back (October) | 25 | 25 | 100 |

**Edge case**: when `received = 0`, we already took the 404 branch (R-04), so this math never encounters an empty array.

**Alternatives considered**:
- Hard-code 96 for electricity / 24 for gas: breaks DST and pre-2026 cutover.
- Parse the upstream's `intervalType` field to determine expected count: more fragile than inferring from actual slot spacing.

---

## R-06 — Timeout budget for the Quarkus REST client

**Decision**: `quarkus.rest-client.energyzero.connect-timeout=2000` (ms), `read-timeout=3000` (ms). Total worst-case 5 s; typical case ≤ 500 ms from the probes.

**Rationale**: SC-001 caps end-to-end at 2 s p95. The probed median upstream latency from the developer laptop was ~200 ms (well under the budget). Set read-timeout at 3 s to cover tail latency without blowing the SLO on normal calls. Anything slower than 3 s is a fault condition; map to 502.

Context7 confirmed the property path:

```properties
quarkus.rest-client.energyzero.url=https://api.energyzero.nl
quarkus.rest-client.energyzero.connect-timeout=2000
quarkus.rest-client.energyzero.read-timeout=3000
```

**Alternatives considered**: Use the default (no timeout) — rejected, makes SC-001 non-deterministic.

---

## R-07 — BTW (VAT) inclusion

**Decision**: Pass `inclBtw=true` on every upstream request.

**Rationale**: Spec clarification requires BTW-inclusive prices. Probing confirmed the upstream's `inclBtw=true` applies 21% VAT to the wholesale price (0.09792 → 0.12 ≈ ×1.2255 with small rounding). No local computation needed — trust the upstream's VAT math.

**Alternatives considered**:
- Request BTW-exclusive and multiply locally: duplicates logic the upstream already has, at risk of drift if VAT changes.
- Pass `inclBtw` through from a query parameter: spec explicitly says no such toggle.

---

## R-08 — Error payload shape

**Decision**:

```json
{ "error": "<identifier>", "message": "<human-readable text>" }
```

Identifiers used:

| HTTP | `error` | When |
|---|---|---|
| 400 | `missing_parameter` | Required query param absent |
| 400 | `invalid_date` | `date` not `YYYY-MM-DD` or not a valid calendar date |
| 400 | `invalid_usage_type` | `usageType` not `electricity` / `gas` (case-insensitive) |
| 404 | `horizon_exceeded` | Upstream returned 0 slots |
| 502 | `upstream_unavailable` | Upstream timeout, 5xx, connection refused, or malformed JSON |

**Rationale**: Matches the pattern already documented in `CLAUDE.md` for the sibling `/optimal-window` endpoint (`{ "error": "horizon_exceeded", "knownUntil": "..." }`). `knownUntil` is omitted here because `GET /prices` doesn't know the horizon without an additional probe request — we return just the identifier and message.

**Alternatives considered**: RFC 7807 `application/problem+json` — over-engineered for a demo with two error fields.

---

## R-09 — Concurrency model: virtual threads, not reactive

**Decision**: The inbound `GET /prices` resource method is annotated `@RunOnVirtualThread` (`io.smallrye.common.annotation.RunOnVirtualThread`). The outbound `EnergyZeroClient` interface declares plain blocking return types (`EnergyZeroResponse`, not `Uni<EnergyZeroResponse>`). `PricesService` orchestration is ordinary imperative Java with `try`/`catch`.

**Rationale**:

- **Scale doesn't need reactive.** SC-001 targets 2 s p95 at demo-scale (< 10 req/minute). Reactive streams earn their complexity at much higher concurrency; below that threshold they add cognitive load without paying back.
- **Blocking call chain is one hop.** The only I/O is a single HTTP call to EnergyZero. There is no fan-out, no back-pressure, no stream composition. Reactive idioms here just wrap a single synchronous operation.
- **Virtual threads give the best of both.** With `@RunOnVirtualThread`, Quarkus still offloads the handler off the event-loop carrier thread, so a slow upstream doesn't starve the HTTP pool. When the REST client blocks on the socket, the virtual thread parks and the carrier is free to run other work. This is the current Quarkus-recommended pattern for I/O-bound handlers on Java 21.
- **Simpler error handling.** `HorizonExceededException` and `EnergyZeroUnavailableException` are ordinary checked-or-unchecked throws, mapped by a single `@Provider ExceptionMapper`. No `Uni<Response>.onFailure().recoverWithItem(...)` chains.
- **Simpler tests.** `PricesResourceIT` with RestAssured reads like any other synchronous integration test; `SlotNormalizerTest` operates on plain `List<EnergyZeroPrice>` → `List<PriceSlot>`.

**Implementation shape** (confirmed via Context7 lookup against `/quarkusio/quarkus`):

```java
@Path("/prices")
public class PricesResource {
    @Inject PricesService service;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @RunOnVirtualThread
    public PricesResponse getPrices(@QueryParam("date") String date,
                                    @QueryParam("usageType") String usageType) {
        return service.getPrices(date, usageType);
    }
}
```

```java
@Path("/v1/energyprices")
@RegisterRestClient(configKey = "energyzero")
public interface EnergyZeroClient {
    @GET
    EnergyZeroResponse getPrices(@QueryParam("fromDate") String fromDate,
                                 @QueryParam("tillDate") String tillDate,
                                 @QueryParam("interval") int interval,
                                 @QueryParam("usageType") int usageType,
                                 @QueryParam("inclBtw") boolean inclBtw);
}
```

Quarkus dev-mode logs will show requests executing on threads named `quarkus-virtual-thread-N` — a quick sanity check that the annotation is taking effect.

**Alternatives considered**:

- **Reactive (`Uni<PricesResponse>` end-to-end)**: correct but overkill; buys nothing at this scale and complicates the error path.
- **Plain blocking on a platform thread (`@Blocking`, no virtual-thread)**: works functionally, but a slow upstream would occupy a platform worker thread for the duration of the call. Virtual threads are strictly better on Java 21 with no extra effort.
- **Java 21 structured concurrency (`StructuredTaskScope`)**: no fan-out here; single upstream call. Would be the right tool if we later need to parallelise electricity + gas for the UI.

**Extension choice**: Use `quarkus-rest-client-jackson` (the RESTEasy Reactive client with blocking return types), not `quarkus-rest-client-reactive-jackson` (deprecated older name) and not the classic/blocking `quarkus-resteasy-client` (legacy). Despite "Reactive" being in the underlying engine's name, `quarkus-rest-client-jackson` fully supports synchronous method signatures and is the current recommended extension in Quarkus 3.x.

---

## Context7 cross-reference

Context7 lookups for `/quarkusio/quarkus` confirmed:

- `@RegisterRestClient` interface pattern with `@GET` + `@QueryParam` is current in Quarkus 3.x
- `@ClientExceptionMapper` is the right hook to translate HTTP 5xx from the upstream into a domain exception inside the REST client interface itself
- Timeout configuration under `quarkus.rest-client.<configKey>.{connect,read}-timeout` is the stable property path
- `@ServerExceptionMapper` on the resource (or a `@Provider ExceptionMapper<…>`) translates domain exceptions to `Response` objects; either works, the provider form is used here because it lives naturally in `PricesExceptionMapper.java`
- `@RunOnVirtualThread` from `io.smallrye.common.annotation` on a JAX-RS method makes Quarkus dispatch the handler onto a new virtual thread; the quoted guide explicitly says this is "intended for use on endpoints that are already annotated with @Blocking or are considered blocking based on their method signature" — which matches our blocking REST client signatures

No Context7 guidance was needed for the date-math or partial-flag logic — those are pure `java.time`.
