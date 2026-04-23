# Feature Specification: Day-ahead Prices Endpoint

**Feature Branch**: `001-prices-endpoint`
**Created**: 2026-04-22
**Status**: Draft
**Input**: User description: "Een HTTP-endpoint GET /prices dat dagprijzen ophaalt via de EnergyZero-API voor een gegeven date en usageType (electricity of gas). Stroom gebruikt kwartierprijzen (sinds 2026-01-01, 96 slots/dag), gas blijft uurlijks. Response is een gewrapte JSON met een gesorteerde array prices[{start, end, pricePerKwh}] en een partial boolean voor het geval er slots ontbreken door de bekende EnergyZero-gap tussen 06:00-10:00. Datum buiten horizon → 404."

## Clarifications

### Session 2026-04-22

- Q: Should prices be returned inclusive or exclusive of BTW (VAT)? → A: Include 21% BTW — the response reflects what an end-consumer would pay.
- Q: Which timezone should `start` / `end` timestamps carry? → A: CET/CEST local offset (e.g., `2026-04-24T00:00:00+02:00`), pre-localized so consumers don't need to convert.
- Q: What HTTP status should the endpoint return when the EnergyZero upstream is unreachable, times out, or returns malformed data? → A: `502 Bad Gateway`, distinguishing upstream-side failures from in-service failures (`500`) and from known data-horizon gaps (`404`).
- Q: How does the service handle electricity granularity given the live upstream behavior on 2026-04-22? → A: Ship with hourly for both electricity and gas (`interval=4` upstream). Probing showed EnergyZero's `interval=3` returns an empty `Prices` array for every date tested; hourly is the only granularity actually available. The slot-count math is interval-agnostic so the service transparently upgrades to quarter-hour (96 slots) when the upstream begins populating them — no code change required. See research R-01.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Fetch electricity prices for a given day (Priority: P1)

A consumer of the service (the later optimal-window endpoint, the demo UI, or a `curl` probe) needs the full day-ahead electricity price curve for a specific calendar date so it can reason about cheap and expensive slots. The consumer issues one request naming the date and the usage type, and gets back a complete, ordered list of price slots for that day at whatever granularity the upstream publishes (hourly today; quarter-hour when EnergyZero enables it).

**Why this priority**: This is the foundational data access for the whole product. Without it, the optimal-window endpoint and the UI have no prices to reason over. It must ship first and work correctly.

**Independent Test**: Call `GET /prices?date=<yesterday>&usageType=electricity` and verify the response is a well-formed object containing the day's slots sorted ascending by start time (24 hourly on a normal day; 96 once quarter-hour is live) with plausible €/kWh values and `partial: false`. This alone delivers visible value: a caller can retrieve and chart a day.

**Acceptance Scenarios**:

1. **Given** a fully published past date, **When** the consumer requests electricity prices for that date, **Then** the response contains the day's slots sorted ascending by start time (24 hourly slots today; 96 quarter-hour slots once EnergyZero enables them — see Clarifications), each with a price in €/kWh, and `partial` is `false`.
2. **Given** the current day after the EPEX publication window, **When** the consumer requests electricity prices, **Then** the response contains the available slots sorted ascending and indicates whether any slots are missing via the `partial` flag.
3. **Given** a valid date and `usageType=electricity`, **When** the upstream returns prices, **Then** every slot's `end` equals the next slot's `start`, and the first `start` is at the top of the day in the local day's timezone.

---

### User Story 2 - Fetch gas prices for a given day (Priority: P2)

A consumer needs the gas price curve for a specific date to support gas-fueled decisions (e.g., hybrid heat pump logic in a later phase). Gas prices follow a different granularity than electricity: one price per hour.

**Why this priority**: Gas is a legitimate usage type in the demo domain and exercises the endpoint's ability to switch granularity. It is lower priority than electricity because the first demo scenarios (washing machine, EV charging, heat pump on electricity) are all electric.

**Independent Test**: Call `GET /prices?date=<yesterday>&usageType=gas` and verify the response contains 24 hourly slots sorted ascending with €/m³ pricing.

**Acceptance Scenarios**:

1. **Given** a fully published past date, **When** the consumer requests gas prices, **Then** the response contains 24 hourly slots sorted ascending by start time, each with a price in €/m³, and `partial` is `false`.
2. **Given** a valid date and `usageType=gas`, **When** the upstream returns prices, **Then** each slot's duration is exactly one hour and slots together cover the full day.

---

### User Story 3 - Graceful handling of partial-day data (Priority: P3)

The upstream EnergyZero feed has a known and reproducible gap in the current day's data around 06:00–10:00 local time. Consumers of this endpoint need to be able to trust that the endpoint will not crash, stall, or invent data when slots are missing — it must return what is available and clearly signal that the response is incomplete.

**Why this priority**: This is a correctness-and-trust guarantee rather than a new capability. Without it, the endpoint looks unreliable during exactly the hours the demo might be given.

**Independent Test**: During the gap window, call `GET /prices?date=<today>&usageType=electricity` and verify the response returns successfully with `partial: true` and fewer slots than the day's expected count (24 hourly; 96 once quarter-hour is live), with no filler or null-priced entries.

**Acceptance Scenarios**:

1. **Given** the upstream is missing some slots for the requested date, **When** the consumer requests prices, **Then** the response returns HTTP 200 with `partial: true` and the missing slots are omitted from the `prices` array.
2. **Given** every expected slot is present in the upstream response, **When** the consumer requests prices, **Then** `partial` is `false`.
3. **Given** the upstream response is missing slots, **When** the consumer inspects `prices`, **Then** no slot has a null, zero-filler, or interpolated price value.

---

### User Story 4 - Date outside the publication horizon (Priority: P3)

Day-ahead prices for tomorrow are typically published between 13:00 and 15:00 CET on weekdays. Before that window, the service cannot know tomorrow's prices. A consumer that asks for a date the service cannot possibly know must receive a clear, machine-readable "not available" signal instead of a fabricated or empty response.

**Why this priority**: Required for correctness, but only a small fraction of production calls hit this case. It is a second-line correctness concern after the main happy paths.

**Independent Test**: Call `GET /prices?date=<date beyond horizon>&usageType=electricity` and verify the response is HTTP 404 with a machine-readable error body and no `prices` payload.

**Acceptance Scenarios**:

1. **Given** the requested date is beyond what the upstream has published, **When** the consumer requests prices, **Then** the response is HTTP 404 with a machine-readable error identifier and no prices payload.
2. **Given** the requested date is so far in the past that the upstream returns no data, **When** the consumer requests prices, **Then** the response is HTTP 404 with the same error shape.

---

### Edge Cases

- **Invalid `usageType`** (e.g., `hydrogen`, empty, misspelled): respond with HTTP 400 and a machine-readable error identifier.
- **Invalid `date` format** (e.g., `2026/04/22`, `22-04-2026`, missing): respond with HTTP 400 and a machine-readable error identifier.
- **Daylight-saving transition day** (March spring-forward, October fall-back): electricity and gas return 23 or 25 hourly slots (or 92/100 quarter-hour slots when that granularity is live upstream). `partial` remains `false` when the upstream is complete; the reduced/extended count is not treated as missing slots.
- **Upstream unreachable, timing out, or returning malformed data**: respond with HTTP `502 Bad Gateway`; do not crash, hang, or leak stack traces to the caller.
- **Duplicate slots in the upstream response**: deduplicate by `start` time before responding; never return overlapping or duplicate slots.
- **Out-of-order slots from the upstream**: sort ascending by `start` before responding.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST expose `GET /prices` accepting the query parameters `date` (ISO calendar date `YYYY-MM-DD`) and `usageType` (one of `electricity`, `gas`).
- **FR-002**: System MUST return, for a fully published electricity request, a response containing the hourly price slots that EnergyZero publishes for the requested date (24 on a normal day). The service MUST transparently upgrade to quarter-hour output (96 slots) whenever the upstream starts populating the quarter-hour feed — no client or service code change required (see Clarifications).
- **FR-003**: System MUST return, for a fully published gas request, a response containing 24 hourly price slots for the requested date.
- **FR-004**: Each slot MUST carry a `start` timestamp, an `end` timestamp, and a price value — named `pricePerKwh` for electricity and `pricePerM3` for gas. Prices MUST be inclusive of BTW (Dutch VAT). Timestamps MUST be ISO 8601 with an explicit CET/CEST offset (`+01:00` in winter, `+02:00` in summer).
- **FR-005**: System MUST return slots sorted ascending by `start` with no duplicates and no overlaps; each slot's `end` MUST equal the next slot's `start` when a next slot exists.
- **FR-006**: System MUST wrap the slot array in an object exposing `prices[]` and a boolean `partial`.
- **FR-007**: System MUST set `partial` to `true` if and only if one or more expected slots for the requested date are absent from the upstream response.
- **FR-008**: System MUST omit missing slots from `prices[]` — it MUST NOT emit null, zero-filler, interpolated, or fabricated entries for absent slots.
- **FR-009**: System MUST respond with HTTP 404 and a machine-readable error body when the requested date lies outside the upstream's publication horizon (future beyond day-ahead publication, or past beyond upstream availability).
- **FR-010**: System MUST respond with HTTP 400 and a machine-readable error body when required query parameters are missing, malformed, or use values outside the allowed set.
- **FR-011**: System MUST remain responsive when the upstream is slow, unavailable, or returning malformed data: requests MUST fail fast with HTTP `502 Bad Gateway` and a machine-readable error body rather than hanging or leaking stack traces.
- **FR-012**: System MUST correctly handle daylight-saving transition days by returning the actual number of slots produced by the upstream (23/25 hourly slots for both electricity and gas at today's granularity; 92/100 quarter-hour electricity slots once quarter-hour becomes live) without marking the response `partial`.
- **FR-013**: System MUST deduplicate slots by `start` timestamp before responding, even if the upstream returns duplicates.

### Key Entities

- **PriceSlot**: One pricing interval for one usage type. Attributes: `start` (ISO 8601 timestamp with CET/CEST offset), `end` (ISO 8601 timestamp with CET/CEST offset), and a price value whose unit depends on usage type (€/kWh for electricity, €/m³ for gas), inclusive of BTW. Slots are half-open `[start, end)` and do not overlap within a response.
- **PricesResponse**: The body returned for a successful request. Attributes: `prices` (ordered list of PriceSlot), `partial` (boolean indicating whether expected slots are missing).
- **ErrorResponse**: The body returned on 4xx/5xx. Attributes: a machine-readable error identifier and a human-readable message; no prices payload.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: For a fully published past date, the endpoint returns 24 electricity slots or 24 gas slots on a normal day (hourly today; 96 electricity slots once EnergyZero enables quarter-hour; ±1–4 on daylight-saving days) sorted ascending, in under 2 seconds at the 95th percentile.
- **SC-002**: A request for the current day during the known upstream gap returns HTTP 200 with `partial: true` and fewer slots than the day's expected count, with the endpoint logging no unhandled errors.
- **SC-003**: A request for a date beyond the publication horizon returns HTTP 404 in under 1 second with a machine-readable error identifier.
- **SC-004**: Every successful response has slots sorted ascending by start time with zero overlaps, zero duplicates, and contiguous half-open intervals between adjacent slots within the same day.
- **SC-005**: During the SDB demo on 2026-04-23, 100% of `/prices` requests succeed when `DEMO_MODE=offline` and a matching fallback file for the requested date is present.
- **SC-006**: The endpoint returns the correct unit in the price field (€/kWh for electricity, €/m³ for gas), inclusive of BTW, on 100% of valid requests.

## Assumptions

- The consumer is trusted (same Quarkus application, demo audience, or internal tooling); no authentication or rate limiting is in scope for v1.
- The price field is named `pricePerKwh` for electricity and `pricePerM3` for gas, matching the conventions already committed in `CLAUDE.md`. Price values are always inclusive of BTW (21%); no request parameter toggles this.
- Timestamps in the response are ISO 8601 with an explicit CET/CEST offset — the endpoint pre-localizes so downstream consumers (UI, optimal-window) can render or reason about local time without further conversion. The upstream EnergyZero API returns UTC; conversion is a responsibility of this endpoint.
- The EnergyZero API remains unauthenticated, responds on the documented URL, and continues to honor the `interval`, `usageType`, and date query parameters as used by the service.
- Quarter-hour granularity for electricity is permanent from 2026-01-01 onward; supporting hourly electricity is out of scope.
- Fallback files for `DEMO_MODE=offline` are pre-staged on disk for the demo dates; generating or refreshing them is out of scope for this feature.
- No in-memory or on-disk cache of upstream responses is required for v1; per-request upstream fetches are acceptable.
- The service operates in a single timezone context (Europe/Amsterdam) for "day" semantics; the meaning of `date=YYYY-MM-DD` is "the calendar day in CET/CEST".
