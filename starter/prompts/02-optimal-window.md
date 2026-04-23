# 02 — Optimal Window via Spec Kit

Tweede endpoint: `GET /optimal-window?durationHours=N&deadline=ISO8601&usageType=...`
— zoekt het goedkoopste aaneengesloten venster van N uur vóór de deadline.

## Waarom weer Spec Kit?

Zelfde workflow, ander probleem. Eerste endpoint was plumbing (HTTP +
mapping), dit is een **algoritme met meerdere edge cases**. De specify-stap
haalt die edge cases boven vóór Claude gaat gokken — "wat als de deadline
voorbij de bekende horizon ligt?" is precies de vraag die je *voor* het
coden wilt hebben.

## Stap 1 — `/speckit-specify`

```
/speckit-specify Een endpoint GET /optimal-window dat het goedkoopste
aaneengesloten tijdvenster zoekt voor een gegeven duur (durationHours,
integer) en deadline, gegeven de prijs-slots uit /prices. Sliding-window
algoritme over uur-slots (stroom of gas). Response bevat startTime,
endTime, averagePrice, savingsVsWorst (fractie t.o.v. duurste venster),
pricesPerSlot en partial boolean. Edge cases: deadline voorbij horizon →
422 horizon_exceeded; duration past niet in beschikbare slots → 422
duration_exceeds_window; venster met een ontbrekend slot wordt niet
gekozen; ongeldige input → 400. Hergebruik de EnergyZero-client uit
/prices via een gedeelde PriceService. Test-scope: maximaal 3 gerichte
tests — één happy-path (window selection), één edge case
(horizon_exceeded), één voor gap-gedrag. Geen exhaustive coverage;
curl-verificatie volstaat voor de rest.
```

### Waar op letten
Deze spec benoemt **vier** edge cases expliciet. Probeer de prompt eens
zonder die edge cases en kijk wat Claude zelf bedenkt — scherp zie je hier
dat **spec-kwaliteit = output-kwaliteit**.

## Stap 2 — `/speckit-plan`

```
/speckit-plan Gebruik dezelfde Quarkus-stack als het prices endpoint.
Tijdzone Europe/Amsterdam. Overweeg een OptimalWindowFinder die pure
functies draait op een List<PriceSlot> — makkelijk unit-testbaar zonder
HTTP.
```

### Waar op letten
De hint "pure functies" is niet vanzelfsprekend — vraag Claude *waarom* die
keuze helpt.

## Stap 3 — `/speckit-implement`

```
/speckit-implement
```

## Verificatie

```bash
curl 'http://localhost:8080/optimal-window?durationHours=3&deadline=2026-04-24T07:00:00%2B02:00&usageType=electricity' | jq
# zou een startTime + endTime van 3 uur apart moeten geven, plus savings

curl 'http://localhost:8080/optimal-window?durationHours=24&deadline=2026-04-24T10:00:00%2B02:00&usageType=electricity' | jq
# duration groter dan beschikbaar → 422 duration_exceeds_window

curl 'http://localhost:8080/optimal-window?durationHours=2&deadline=2030-01-01T00:00:00%2B02:00&usageType=electricity' | jq
# deadline ver in de toekomst → 422 horizon_exceeded
```

Door naar [`03-ui-design-brief.md`](03-ui-design-brief.md).
