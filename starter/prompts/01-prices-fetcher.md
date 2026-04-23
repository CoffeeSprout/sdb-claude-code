# 01 — Prices Endpoint via Spec Kit

Ons eerste endpoint: `GET /prices?date=YYYY-MM-DD&usageType=electricity|gas`
dat dagprijzen ophaalt via de EnergyZero-API.

## Waarom Spec Kit hier?

Een feature met een externe API is precies het type werk waar spec-first
loont: Claude moet response-shape, edge cases en error-contracts kennen
vóórdat er een regel Java is. Spec Kit knipt dat op in drie stappen, met
review-moment ertussen:

1. **`/speckit-specify`** — rough idea → structured spec.md
2. **`/speckit-plan`** — spec → technische keuzes + plan.md
3. **`/speckit-implement`** — voer het plan uit

### Over fallback-data

In `src/main/resources/fallback/energyzero-2026-04-23.json` (en de
gas-variant) staat een gecachete EnergyZero-response van 23 april 2026.
Bedoeld als verzekering voor als je live-demo geeft en de service op dat
moment down is, of als je het offline wilt kunnen draaien.

`CLAUDE.md` beschrijft het contract: `DEMO_MODE=offline` → client leest
het JSON-bestand uit de classpath in plaats van de echte API. Claude neemt
dit mee in het plan en de implementatie — je ziet de branch-logica
terugkomen in de REST-client-wrapper.

## Stap 1 — `/speckit-specify`

In je Claude-sessie (gestart vanuit deze folder met `claude`):

```
/speckit-specify Een HTTP-endpoint GET /prices dat dagprijzen ophaalt via
de EnergyZero-API voor een gegeven date en usageType (electricity of gas).
API levert uurprijzen (24/dag, 25 bij DST); gebruik interval=4. Response
is een gewrapte JSON met een gesorteerde array prices[{start, end,
pricePerKwh}] (of pricePerM3 voor gas) en een partial boolean voor het
geval er slots ontbreken. Datum buiten horizon → 404. Context7 kan de
actuele Quarkus REST-client docs aanleveren; gebruik die. Test-scope:
één happy-path test + één edge-case test, geen exhaustive coverage — we
verifiëren de rest met curl tijdens de demo.
```

Claude maakt een branch `NNN-prices-endpoint`, genereert een spec.md onder
`.specify/specs/NNN-prices-endpoint/spec.md`, en legt open vragen voor.
Lees de spec — klopt het? Zo niet: laat aanpassen vóór je doorgaat.

## Stap 2 — `/speckit-plan`

```
/speckit-plan Gebruik Quarkus REST Client (blocking, virtual threads — niet
reactive) met @RegisterRestClient en een configKey. Base-URI in
application.properties. DEMO_MODE=offline leest fallback-JSON uit
classpath (zie CLAUDE.md). Tijdzone: Europe/Amsterdam.
```

Je krijgt een `plan.md` met keuze-rationale, plus `tasks.md`,
`data-model.md`, `research.md` en `contracts/`. Lees vooral het plan —
zijn de keuzes logisch? Laat Claude uitleggen waar je twijfelt.

## Stap 3 — `/speckit-implement`

```
/speckit-implement
```

Claude draait de taken af. Laat het lopen; onderbreek alleen bij duidelijke
fouten of als je iets anders wilt.

## Verificatie

```bash
./mvnw quarkus:dev
# in een andere terminal:
curl 'http://localhost:8080/prices?date=2026-04-23&usageType=electricity' | jq
# verwacht: 24 (of 25) entries, partial: false
```

Werkt-ie niet live? Val terug op fallback-mode:

```bash
DEMO_MODE=offline ./mvnw quarkus:dev
```

Door naar [`02-optimal-window.md`](02-optimal-window.md).
