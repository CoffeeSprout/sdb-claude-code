# Quickstart: Day-ahead Prices Endpoint

**Feature**: [spec.md](./spec.md) | **Plan**: [plan.md](./plan.md) | **Date**: 2026-04-22

End-to-end walkthrough once the implementation is in place. Use this to verify the service against the real upstream and against the demo fallback.

---

## 1. Prerequisites

- Java 21 (`java --version` → `21.x`)
- Maven 3.9+ (`mvn -v`)
- Network access to `https://api.energyzero.nl` for non-demo runs, OR a pre-staged fallback file at `src/main/resources/fallback/energyzero-YYYY-MM-DD.json`

---

## 2. Start the service

Dev mode with hot reload:

```sh
./mvnw quarkus:dev
```

The REST endpoint is served at `http://localhost:8080/prices`. Quarkus dev mode prints the effective REST client URL on startup — confirm it reads `https://api.energyzero.nl`.

**Sanity-check virtual threads** — dev-mode logs should show handler threads named `quarkus-virtual-thread-N`:

```sh
curl -s 'http://localhost:8080/prices?date=2026-04-21&usageType=electricity' > /dev/null
# In the quarkus:dev log you should see something like:
#   INFO  [com.co…PricesResource] (quarkus-virtual-thread-3) Handling /prices
```

Offline/demo mode (reads from `src/main/resources/fallback/energyzero-<date>.json`):

```sh
DEMO_MODE=offline ./mvnw quarkus:dev
```

---

## 3. Happy-path requests

Fetch yesterday's electricity prices (24 hourly slots today; 96 once the upstream enables quarter-hour — see R-01):

```sh
curl -s 'http://localhost:8080/prices?date=2026-04-21&usageType=electricity' | jq .
```

Expected shape:

```json
{
  "prices": [
    { "start": "2026-04-21T00:00:00+02:00", "end": "2026-04-21T01:00:00+02:00", "pricePerKwh": 0.13 }
  ],
  "partial": false
}
```

Fetch yesterday's gas prices (24 hourly slots, €/m³):

```sh
curl -s 'http://localhost:8080/prices?date=2026-04-21&usageType=gas' | jq .
```

---

## 4. Error cases

Out-of-horizon (date beyond published prices) — expect `404`:

```sh
curl -si 'http://localhost:8080/prices?date=2026-06-01&usageType=electricity'
# HTTP/1.1 404 Not Found
# { "error": "horizon_exceeded", "message": "No prices available for 2026-06-01" }
```

Invalid date format — expect `400`:

```sh
curl -si 'http://localhost:8080/prices?date=01-06-2026&usageType=electricity'
# HTTP/1.1 400 Bad Request
# { "error": "invalid_date", "message": "date must be in YYYY-MM-DD format" }
```

Invalid usage type — expect `400`:

```sh
curl -si 'http://localhost:8080/prices?date=2026-04-21&usageType=hydrogen'
# HTTP/1.1 400 Bad Request
# { "error": "invalid_usage_type", "message": "usageType must be 'electricity' or 'gas'" }
```

Upstream failure (simulate by pointing the REST client at an unreachable host in a test profile) — expect `502`:

```sh
QUARKUS_REST_CLIENT_ENERGYZERO_URL=http://127.0.0.1:1 \
  ./mvnw quarkus:dev
curl -si 'http://localhost:8080/prices?date=2026-04-21&usageType=electricity'
# HTTP/1.1 502 Bad Gateway
# { "error": "upstream_unavailable", "message": "EnergyZero upstream did not respond in time" }
```

---

## 5. Partial-day scenario

During the upstream gap window (roughly 06:00–10:00 local time on the current day), request today's electricity:

```sh
curl -s "http://localhost:8080/prices?date=$(date +%Y-%m-%d)&usageType=electricity" | jq '.partial, (.prices | length)'
```

Expected: `partial: true`, slot count `< 24` (or `< 96` once quarter-hour is live).

---

## 6. DEMO_MODE=offline

Pre-stage a fallback file for the demo date:

```sh
curl -s 'https://api.energyzero.nl/v1/energyprices?fromDate=2026-04-22T22:00:00.000Z&tillDate=2026-04-23T22:00:00.000Z&interval=4&usageType=1&inclBtw=true' \
  > src/main/resources/fallback/energyzero-2026-04-23.json
```

Then restart with `DEMO_MODE=offline`. Requests for `2026-04-23` electricity will be served from disk; any other date yields `404`.

---

## 7. Run the tests

```sh
./mvnw test
```

Test coverage:

- `SlotNormalizerTest` — pure date-math tests (UTC→CET, tillDate trim, DST days, gap detection). No network.
- `UsageTypeTest` — parameterised case-insensitive enum parsing.
- `PricesResourceIT` — `@QuarkusTest` hitting the real upstream for the happy path + `404` for a far-future date. Set `DEMO_MODE=offline` and use a fixture file for CI-reproducible runs.

Per `CLAUDE.md`: no mock objects in the default test run. Tests exercise either the real upstream or the `DEMO_MODE=offline` fallback files.

---

## 8. Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| `200 OK` but `prices` is empty | Upstream returned `Prices: []` and our horizon check missed it | Verify `PricesService` converts `empty upstream` → `HorizonExceededException` (R-04) |
| 25 entries in response instead of 24 | `SlotNormalizer` not trimming the inclusive `tillDate` boundary | Check the `readingDate < tillInstant` filter (R-03) |
| `pricePerKwh` ≈ 0.80 × expected | Called upstream with `inclBtw=false` | Verify REST client builds the URL with `inclBtw=true` (R-07) |
| Off-by-one hour on DST day | Using a fixed `+01:00` or `+02:00` offset instead of `ZoneId.of("Europe/Amsterdam")` | Fix the date-math in `PricesService` (R-02) |
| `502` on every request | REST client URL wrong, or timeout too tight | Check `quarkus.rest-client.energyzero.*` in `application.properties` (R-06) |
