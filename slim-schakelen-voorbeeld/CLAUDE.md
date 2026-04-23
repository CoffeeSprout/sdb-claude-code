# Slim Schakelen

Kleine Quarkus-REST-service bovenop EPEX day-ahead prijzen (EnergyZero API).
Antwoord op "ik moet X uur iets draaien (wasmachine, EV-laden, warmtepomp),
wat is het goedkoopste venster voor deadline Y?"

Gebouwd als demo voor de SDB Claude Code talk op 2026-04-23.

## Tech-stack

- **Quarkus** 3.34+ (Java 25, Maven)
- **REST**: Quarkus REST + Jackson, blocking met virtual threads (geen reactive)
- **UI** (latere fase): Qute templates + HTMX + Chart.js, server-side
  gerenderd, geen build step
- **HTTP client**: Quarkus REST Client (blocking signatures)
- Geen database, geen ORM, geen auth — in-memory caching is genoeg

## Externe API — EnergyZero

Basis-URL: `https://api.energyzero.nl/v1/energyprices`

**Geen auth nodig.** Undocumented maar werkt.

Parameters:
| Param | Betekenis |
|---|---|
| `fromDate` | ISO 8601 start (UTC werkt; `2026-04-23T00:00:00.000Z`) |
| `tillDate` | ISO 8601 eind (exclusief) |
| `interval` | `4` = uur-slots (andere waarden leveren empirisch leeg op) |
| `usageType` | `1` = stroom, `4` = gas |
| `inclBtw` | `true`/`false` — prijzen incl. btw |

Response: JSON met `Prices[]` (elk `{ readingDate, price }`), `average`,
`fromDate`, `tillDate`. Prijs is in €/kWh (stroom) of €/m³ (gas).

## Business rules

### Uurprijzen (EPEX day-ahead)
EnergyZero levert via deze API **alleen uurprijzen** — 24 slots per dag
(25 bij DST-overgang). Alleen `interval=4` geeft data; 1/2/3/5/6 retourneren
leeg. Zowel stroom als gas. Eerdere aannames over kwartierprijzen (96 slots
sinds 2026-01-01) klopten niet voor deze API — empirisch geverifieerd
2026-04-22.

### Mogelijke data-gaps
In theorie kan de response gaps hebben (bv. ~06:00-10:00 voor huidige dag,
anekdotisch eerder waargenomen, niet structureel in huidige data).
Service moet hier elegant mee omgaan: skip missende slots en rapporteer
`partial: true`. Niet crashen, niet gokken.

### EPEX-publicatie ~13:00–15:00 CET
Day-ahead prijzen voor *morgen* verschijnen elke werkdag rond 13:00-15:00
CET. Vóór die tijd zijn er alleen prijzen tot eind huidige dag. Ná die
tijd heb je ~30 uur horizon.

### Horizon edge case
Als de gevraagde deadline buiten de beschikbare prijshorizon valt →
**422 Unprocessable Entity** met body
`{ "error": "horizon_exceeded", "knownUntil": "<ISO timestamp>" }`. Niet
gokken, niet extrapoleren.

## Demo mode

Env var `DEMO_MODE=offline` → EnergyZero-client leest een gecachete JSON
response uit `src/main/resources/fallback/energyzero-YYYY-MM-DD.json` in
plaats van de echte API. Voor als de service eruit ligt op het moment supreme..

Lees via classpath:
```java
Thread.currentThread().getContextClassLoader()
    .getResourceAsStream("fallback/energyzero-" + date + ".json");
```

## Conventies

- **Methodes** < 30 regels, één verantwoordelijkheid
- **Geen mock-objecten** in tests tenzij expliciet gevraagd — test tegen
  de echte code / real inputs
- **Tests niet aanpassen om te laten slagen** — implementatie past op test,
  niet andersom
- **Aparte classes** verkiezen boven inner static classes (uitzondering:
  service-specifieke exceptions mogen inner static zijn)

## Endpoints (spec — zie `PROMPTS.md` voor volledige prompts)

1. `GET /prices?date=YYYY-MM-DD&usageType=electricity|gas`
   → array `[{ start, end, pricePerKwh }]` (of `pricePerM3` voor gas)
2. `GET /optimal-window?durationHours=N&deadline=ISO8601&usageType=...`
   → `{ startTime, endTime, averagePrice, savingsVsWorst, pricesPerSlot[], partial }`
3. `GET /` (UI — latere fase) — Qute template met Chart.js grafiek en
   optimal-window overlay

<!-- SPECKIT START -->
For additional context about technologies to be used, project structure,
shell commands, and other important information, read the current plan
at `specs/001-prices-endpoint/plan.md`.
<!-- SPECKIT END -->
