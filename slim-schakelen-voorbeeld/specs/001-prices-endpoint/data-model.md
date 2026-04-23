# Data Model: Day-ahead Prices Endpoint

**Date**: 2026-04-22
**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md)

Only four types are needed: one enum, a sealed interface + two slot records, a response wrapper, and an error body. No database, no persistence.

---

## `UsageType` (enum)

Values: `ELECTRICITY`, `GAS`.

Deserialised case-insensitively from the query parameter:

```java
public enum UsageType {
    ELECTRICITY(1, "pricePerKwh"),
    GAS(4, "pricePerM3");

    private final int upstreamCode;
    private final String priceFieldName;

    public static UsageType fromParam(String raw) {
        if (raw == null) throw new InvalidRequestException("missing_parameter", "usageType");
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "electricity" -> ELECTRICITY;
            case "gas"         -> GAS;
            default            -> throw new InvalidRequestException(
                "invalid_usage_type", "usageType must be 'electricity' or 'gas'");
        };
    }
}
```

`upstreamCode` matches EnergyZero's `usageType` parameter (1 = electricity, 4 = gas).

---

## `PriceSlot` (sealed interface)

Sealed interface with two record implementations so the JSON field name differs per usage type — no Jackson polymorphic tricks required. Jackson serialises each record's declared fields literally.

```java
public sealed interface PriceSlot permits ElectricitySlot, GasSlot {
    OffsetDateTime start();
    OffsetDateTime end();
}

public record ElectricitySlot(
    OffsetDateTime start,
    OffsetDateTime end,
    BigDecimal pricePerKwh
) implements PriceSlot {}

public record GasSlot(
    OffsetDateTime start,
    OffsetDateTime end,
    BigDecimal pricePerM3
) implements PriceSlot {}
```

**Attributes**:

| Field | Type | Notes |
|---|---|---|
| `start` | `OffsetDateTime` with CET/CEST offset | Inclusive. Serialised as `2026-04-23T00:00:00+02:00`. |
| `end` | `OffsetDateTime` with CET/CEST offset | Exclusive. `end` of slot *N* equals `start` of slot *N+1* when present. |
| `pricePerKwh` (electricity only) | `BigDecimal` | €/kWh including BTW. |
| `pricePerM3` (gas only) | `BigDecimal` | €/m³ including BTW. |

**Invariants** (enforced in `SlotNormalizer`, verified by `SlotNormalizerTest`):

- `start < end`
- `Duration.between(start, end)` is constant across all slots in a single response (1 hour or 15 minutes)
- No duplicates by `start`
- No overlaps: for consecutive slots, `end(i) == start(i+1)`
- Prices are not null and not NaN; zero and negative prices are legal (negative wholesale prices happen on sunny/windy days — probed at `2026-04-21T11:00Z → -0.01` BTW-exclusive)

---

## `PricesResponse` (record)

```java
public record PricesResponse(
    List<PriceSlot> prices,
    boolean partial
) {}
```

**Attributes**:

| Field | Type | Notes |
|---|---|---|
| `prices` | `List<PriceSlot>` | Sorted ascending by `start`. Contains only present slots (never filler). |
| `partial` | `boolean` | `true` iff fewer slots were received than expected for the Dutch calendar day. |

**Serialised example** (electricity, 24 hourly slots, fully published):

```json
{
  "prices": [
    { "start": "2026-04-23T00:00:00+02:00", "end": "2026-04-23T01:00:00+02:00", "pricePerKwh": 0.13 },
    { "start": "2026-04-23T01:00:00+02:00", "end": "2026-04-23T02:00:00+02:00", "pricePerKwh": 0.13 }
  ],
  "partial": false
}
```

**Serialised example** (electricity, current day during the 06:00–10:00 gap):

```json
{
  "prices": [
    { "start": "2026-04-22T00:00:00+02:00", "end": "2026-04-22T01:00:00+02:00", "pricePerKwh": 0.14 },
    { "start": "2026-04-22T05:00:00+02:00", "end": "2026-04-22T06:00:00+02:00", "pricePerKwh": 0.18 },
    { "start": "2026-04-22T10:00:00+02:00", "end": "2026-04-22T11:00:00+02:00", "pricePerKwh": 0.09 }
  ],
  "partial": true
}
```

---

## `ErrorResponse` (record)

```java
public record ErrorResponse(String error, String message) {}
```

Used for all non-2xx responses.

**Identifiers**:

| HTTP | `error` | `message` example |
|---|---|---|
| 400 | `missing_parameter` | `"Required query parameter 'date' is missing"` |
| 400 | `invalid_date` | `"date must be in YYYY-MM-DD format"` |
| 400 | `invalid_usage_type` | `"usageType must be 'electricity' or 'gas'"` |
| 404 | `horizon_exceeded` | `"No prices available for 2026-05-10"` |
| 502 | `upstream_unavailable` | `"EnergyZero upstream did not respond in time"` |

---

## State transitions

Stateless. Every request is independent.

---

## Upstream-side records (internal, not exposed)

These live in the `energyzero` package and are never returned to the caller. They exist only to decode the upstream JSON.

```java
public record EnergyZeroResponse(
    List<EnergyZeroPrice> Prices,       // note capital P to match upstream field
    int intervalType,
    Instant fromDate,
    Instant tillDate,
    BigDecimal average
) {}

public record EnergyZeroPrice(
    Instant readingDate,
    BigDecimal price
) {}
```

`SlotNormalizer` transforms `List<EnergyZeroPrice>` → `List<PriceSlot>`:

1. Filter out `readingDate >= tillInstant` (drop the inclusive boundary entry — R-03).
2. Sort by `readingDate` ascending.
3. Deduplicate by `readingDate`.
4. Compute slot duration from the gap between the first two remaining entries (fallback to 1 hour for a single-entry response, but that case already took the 404 path).
5. Build `ElectricitySlot` / `GasSlot` with `start = readingDate.atZone(Europe/Amsterdam).toOffsetDateTime()`, `end = start.plus(slotDuration)`.
6. Verify `start(i+1) == end(i)`; if not, the gap is real — keep the order, `partial` will be set in the next step.
7. `partial = (slots.size() < expected_slots_for_local_day(slotDuration))`.
