# 04 — UI Integratie in Quarkus

Je hebt een design uit Claude Design. Nu moet het landen in je Quarkus-app
als een Qute-template die tegen je backend praat.

## Waarom een directe prompt?

Hier gaat het om **integratie, niet ontwerp**. Je hebt een concreet
artifact, Claude moet het omzetten naar de juiste stack (Qute + HTMX +
Chart.js, geen build-step). Een spec zou overkill zijn — je weet al
precies wat er moet gebeuren.

## De prompt

Plak het design-artifact in je Claude Code sessie, gevolgd door:

```
Ik heb zojuist een design uit Claude Design geëxporteerd (zie bijgevoegde
bestanden / het artifact). Integreer dit in de Quarkus-app als een
Qute-template op /, server-side gerenderd, zodat de pagina:

- De inputs gebruikt om via HTMX (hx-get / hx-target) een partial te
  laden met het resultaat + grafiek.
- De backend GET /optimal-window aanroept en de response ziet/toont
  exact zoals het design verwacht.
- Chart.js via CDN gebruikt (geen npm / webpack — geen build step).
- CSS inline in de Qute-template laat (of één los .css-bestand onder
  resources/META-INF/resources/).

Neem de visuele elementen uit het design zo getrouw mogelijk over. Als
het design keuzes maakt die niet passen bij server-side Qute + HTMX
(bv. client-side routing, React-state), vereenvoudig naar het Qute/HTMX-
equivalent en leg uit wat je weglaat. Houd het compact: één Qute-
template + één partial, inline CSS, geen abstractie-laagjes. Skip tests
voor deze UI-integratie — we verifiëren visueel in de browser.

Verifieer met ./mvnw quarkus:dev + http://localhost:8080/.
```

## Wat je ziet

Claude leest het design, maakt de Qute-template aan (meestal onder
`src/main/resources/templates/` of als index.html in
`META-INF/resources/`), en verbindt de HTMX-calls met je bestaande
endpoints.

## Verificatie

```bash
./mvnw quarkus:dev
# open http://localhost:8080/
# probeer:
#  - submit met default duration (3) en deadline (morgen 07:00)
#  - grafiek zichtbaar, groen venster gehighlight
#  - deadline ver in de toekomst → nette error-state
```

Door naar [`05-containerfile.md`](05-containerfile.md).
