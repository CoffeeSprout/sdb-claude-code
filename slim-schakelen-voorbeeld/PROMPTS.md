# Prompts — SDB Claude Code talk

Volgorde voor de live demo. Lees eerst `CLAUDE.md` voor context.

## Strategie

- **Spec 1 & Spec 2** via **Spec Kit**: volledige flow met
  `/speckit-specify` → `/speckit-plan` → `/speckit-implement`. Twee keer
  de workflow = publiek ziet het patroon, en de twee specs hebben verschillend
  karakter (Spec 1 = API-plumbing, Spec 2 = algoritme + edge cases) —
  laat zien dat speckit beide aankan.
- **UI** als **directe prompt** (geen spec) — "soms is een prompt genoeg".
- **Containerfile** in **plan mode** — kritisch reviewen vóór Execute.

## Voorwaarden

- `specify init --here --ai claude --no-git --force` is gedraaid →
  `.specify/` aanwezig en slash-commands beschikbaar
- `.mcp.json` bevat context7 (project scope)
- Quarkus project is gescaffold (zie sectie 0 hieronder, of `quarkus create`
  handmatig vooraf)
- **jdtls-lsp** plugin in `~/.claude/settings.json` aan (`enabledPlugins →
  jdtls-lsp@claude-plugins-official: true`) en `jdtls` binary installed —
  geeft Claude semantische Java-intelligentie i.p.v. tekst-grep.
  Demo-verificatie: vraag om een refactor (rename / move method) en kijk
  of Claude symbols correct traceert.

---

## 0. Setup *(scaffold als nog niet aanwezig)*

> Scaffold een minimaal Quarkus 3.x project in deze folder (`pom.xml`,
> `src/main/java/...`, `src/main/resources/application.properties`).
> Java 21, Maven. Dependencies: `quarkus-resteasy-reactive`,
> `quarkus-resteasy-reactive-jackson`, `quarkus-rest-client-reactive`,
> `quarkus-rest-client-reactive-jackson`. Package:
> `cloud.coffeesprout.slimschakelen`. Geen Quarkus-demo-resource — clean
> slate. Sluit af met `mvnw compile` om te verifiëren.

*(Alternatief: `quarkus create` zelf vooraf.)*

---

## 1. Spec 1 — Price Fetcher *(via Spec Kit)*

### Stap 1a — `/speckit-specify`

Rough idea aan speckit — laat het de spec structureren:

> /speckit-specify Een HTTP-endpoint `GET /prices` dat dagprijzen ophaalt
> via de EnergyZero-API voor een gegeven `date` en `usageType`
> (`electricity` of `gas`). API levert uurprijzen (24/dag, 25 bij DST);
> gebruik `interval=4`. Response is een gewrapte JSON met een gesorteerde
> array `prices[{start, end, pricePerKwh}]` (of `pricePerM3` voor gas) en
> een `partial` boolean voor het geval er slots ontbreken. Datum buiten
> horizon → 404. Context7 kan de actuele Quarkus REST-client docs
> aanleveren; gebruik die. **Test-scope: één happy-path test + één
> edge-case test, geen exhaustive coverage — we verifiëren de rest met
> curl tijdens de demo.**

**Review de gegenereerde spec** voordat je doorgaat. Klopt de shape? Zijn
edge cases expliciet?

### Stap 1b — `/speckit-plan`

> /speckit-plan Gebruik Quarkus REST Client Reactive met
> `@RegisterRestClient` en een `configKey`. Base-URI in
> `application.properties`. `DEMO_MODE=offline` leest fallback-JSON uit
> classpath (zie `CLAUDE.md`). Tijd-zone: Europe/Amsterdam.

### Stap 1c — `/speckit-implement`

> /speckit-implement

Volg de executie, interventer als speckit iets onredelijks doet.

### Verificatie

```bash
mvnw quarkus:dev &
curl 'http://localhost:8080/prices?date=2026-04-23&usageType=electricity' | jq
# Verwacht 96 entries in prices[], partial=false of true
```

---

## 2. Spec 2 — Optimal Window *(via Spec Kit — tweede flow)*

### Stap 2a — `/speckit-specify`

Rough idea met algoritmisch karakter (anders dan Spec 1, die was plumbing):

> /speckit-specify Een endpoint GET /optimal-window dat het goedkoopste
> aaneengesloten tijdvenster zoekt voor een gegeven duur (durationHours,
> integer) en deadline, gegeven de prijs-slots uit /prices.
> Sliding-window algoritme over de uur-slots (stroom of gas).
> Response bevat startTime, endTime, averagePrice, savingsVsWorst
> (fractie t.o.v. duurste venster), pricesPerSlot en partial boolean.
> Edge cases: deadline voorbij horizon → 422 horizon_exceeded;
> duration past niet in beschikbare slots → 422 duration_exceeds_window;
> venster met een ontbrekend slot wordt niet gekozen; ongeldige input → 400.
> Hergebruik de EnergyZero-client uit /prices via een gedeelde PriceService.
> **Test-scope: maximaal 3 gerichte tests — één happy-path (window
> selection), één edge case (horizon_exceeded), één voor gap-gedrag.
> Geen exhaustive coverage; curl-verificatie volstaat voor de rest.**

### Stap 2b — `/speckit-plan`

> /speckit-plan Gebruik dezelfde Quarkus-stack als Spec 1. Tijdzone
> Europe/Amsterdam. Overweeg een `OptimalWindowFinder` die pure functies
> draait op een `List<PriceSlot>` — makkelijk unit-testbaar zonder HTTP.

### Stap 2c — `/speckit-implement`

> /speckit-implement

### Verificatie

```bash
curl 'http://localhost:8080/optimal-window?durationHours=3&deadline=2026-04-24T07:00:00%2B02:00&usageType=electricity' | jq
curl 'http://localhost:8080/optimal-window?durationHours=2.5&deadline=2026-04-24T12:00:00%2B02:00&usageType=electricity' | jq
# Horizon-error-case: deadline ver in de toekomst → 422
```

---

## 2-alt. Spec 2 — Optimal Window *(alternatief: plan mode met voorgeschreven spec)*

Als je in de dry-run het contrast wilt voelen tussen speckit-flow en directe
plan-mode, kun je deze plakken in plaats van 2a-c:

> Implementeer `GET /optimal-window?durationHours=N&deadline=ISO8601&usageType=electricity|gas`.
>
> **Gedrag:**
> - Zoekt het aaneengesloten venster van `N` uur met de laagste
>   gemiddelde prijs, met venster-einde ≤ `deadline`.
> - Werkt over uur-slots (EnergyZero levert alleen uurprijzen via
>   `interval=4`; `interval=3` retourneert leeg).
> - `durationHours` is integer ≥ 1.
> - Response:
>   ```json
>   {
>     "startTime": "2026-04-24T02:15:00+02:00",
>     "endTime": "2026-04-24T05:15:00+02:00",
>     "averagePrice": 0.08421,
>     "savingsVsWorst": 0.4312,
>     "pricesPerSlot": [{start, end, price}, ...],
>     "partial": false
>   }
>   ```
>   `savingsVsWorst` is `(worstWindowAvg - chosenAvg) / worstWindowAvg`
>   — fractie, niet percentage.
>
> **Edge cases (belangrijk — specificeer voordat Claude gokt):**
> - `deadline` voorbij bekende prijzen → **422** met
>   `{ "error": "horizon_exceeded", "knownUntil": "..." }`.
> - Data-gap in een venster → dat venster mag alleen gekozen worden als
>   *minstens 75%* van de slots bekend is; missende slots worden in het
>   gemiddelde overgeslagen; zet `"partial": true` in de response.
> - `durationHours` × slotsPerHour > beschikbare slots tot deadline →
>   **422** met `{ "error": "duration_exceeds_window" }`.
> - `durationHours ≤ 0` of `deadline` in het verleden → **400**.
>
> **Hergebruik:**
> - Zelfde EnergyZero-client als Spec 1.
> - Trek prijs-ophalen in een `PriceService` die beide endpoints gebruiken.
>
> **Verificatie:**
> - `curl 'http://localhost:8080/optimal-window?durationHours=3&deadline=2026-04-24T07:00:00%2B02:00&usageType=electricity'`
> - `curl 'http://localhost:8080/optimal-window?durationHours=2.5&deadline=2026-04-24T12:00:00%2B02:00&usageType=electricity'`
>   (non-integer uren)
> - Horizon-error-case: deadline ver in de toekomst → 422.

---

## 3. UI — via Claude Design → export naar Claude Code

Twee-staps flow: eerst visueel ontwerpen in **Claude Design**, dan de export
laten integreren in de Quarkus-app door Claude Code.

### Stap 3a — Design brief voor Claude Design

> Landingspagina voor **Slim Schakelen** — een tool die laat zien wanneer
> je het goedkoopst je wasmachine, EV of warmtepomp kunt laten draaien op
> basis van dynamische energieprijzen.
>
> **Mood**: energie / duurzaamheid. Rustige, warme duisternis met groene
> accenten; géén corporate SaaS-dashboard. Denk: avondlucht + stroom-groen.
> Default dark mode. Systeemfont of Inter.
>
> **Layout (verticaal, max-width ~960px, gecentreerd):**
> 1. **Header** — kort en punchy. "Slim Schakelen" + onderregel "Wanneer
>    draai je 'm het goedkoopst?".
> 2. **Control-kaart** — twee inputs naast elkaar:
>    - *Duur* (uren, float, default 3, stap 0.25)
>    - *Uiterlijk klaar* (datum-tijd, default morgen 07:00)
>    + Radio of toggle *stroom / gas* (default stroom).
>    + Grote groene knop "Vind goedkoopste venster".
> 3. **Resultaat-kaart** — verschijnt ná indienen. Groot, duidelijk:
>    - Startmoment + eindmoment in mensentaal ("vanavond 23:15 t/m
>      02:45").
>    - Gemiddelde prijs (€/kWh, 4 decimalen).
>    - Besparing t.o.v. het duurste venster als **percentage met groot
>      cijfer** (bv. "−43%") en een subtiele context-regel.
> 4. **Prijs-grafiek** — bar-chart met één bar per uur over de relevante
>    horizon (nu t/m deadline+paar uur buffer). Hover-tooltip toont tijd
>    en prijs. Het **gekozen venster gehighlight** met een groene overlay
>    of gekleurde bars. As-labels licht, niet schreeuwerig.
> 5. **Partial-state indicator** — als de API `partial: true` teruggeeft,
>    een subtiele notificatie boven de grafiek: "Een paar prijsslots
>    ontbreken (bekende EnergyZero-gap)."
> 6. **Error-state** — als `horizon_exceeded`: vriendelijke uitleg dat de
>    prijzen voor dat moment nog niet gepubliceerd zijn (EPEX publiceert
>    ~13:00-15:00 CET) + "bekend tot: *knownUntil*".
>
> **Interactie**: submit laadt alleen resultaat + grafiek opnieuw — geen
> full-page reload. Pagina voelt responsive op mobiel (grafiek blijft
> leesbaar, resultaat-kaart stapelt boven).
>
> **Dataformaat dat de pagina consumeert** (response van backend):
> ```json
> {
>   "startTime": "2026-04-24T02:15:00+02:00",
>   "endTime": "2026-04-24T05:15:00+02:00",
>   "averagePrice": 0.08421,
>   "savingsVsWorst": 0.4312,
>   "pricesPerSlot": [{"start":"...","end":"...","price":0.091}, ...],
>   "partial": false
> }
> ```
>
> Geen routing, geen login. Eén pagina. Nederlands. Exporteer als
> Claude-Code-compatible artifact.

### Stap 3b — Integratie-prompt voor Claude Code

Na export uit Claude Design paste je:

> Ik heb zojuist een design uit Claude Design geëxporteerd (zie bijgevoegde
> bestanden / het artifact). Integreer dit in de Quarkus-app als een
> Qute-template op `/`, server-side gerenderd, zodat de pagina:
>
> - De inputs gebruikt om via **HTMX** (`hx-get` / `hx-target`) een
>   partial te laden met het resultaat + grafiek.
> - De backend `GET /optimal-window` aanroept en de response ziet/toont
>   exact zoals het design verwacht.
> - **Chart.js** via CDN gebruikt (geen npm / webpack — geen build step).
> - CSS inline in de Qute-template laat (of één los `.css`-bestand onder
>   `resources/META-INF/resources/`).
>
> Neem de visuele elementen uit het design zo getrouw mogelijk over. Als
> het design keuzes maakt die niet passen bij server-side Qute + HTMX
> (bv. client-side routing, React-state), vereenvoudig naar het Qute/HTMX-
> equivalent en leg uit wat je weglaat. **Houd het compact: één Qute-
> template + één partial, inline CSS, geen abstractie-laagjes. Skip tests
> voor deze UI-integratie — we verifiëren visueel in de browser.**
>
> Verifieer met `./mvnw quarkus:dev` + `http://localhost:8080/`.

---

## 4. Containerfile + deploy-preview *(plan mode aan — expliciet reviewen)*

> Maak een `Containerfile` voor deze Quarkus-app. Kies zelf tussen
> **JVM-mode** en **native-image** en leg in het plan uit waarom.
> Multi-stage build. Base images uit `registry.access.redhat.com` (UBI),
> geen Docker Hub.
>
> Daarnaast: maak een korte `deploy-preview.md` die laat zien hoe ik dit
> draai op mijn Proxmox-omgeving achter HAProxy met TLS-terminatie. Een
> simpele Podman-compose of systemd-unit is voldoende — geen Kubernetes.
>
> Gebruik **plan mode**. Ik wil je plan eerst **kritisch lezen** voordat je
> Execute drukt — in het bijzonder: zijn de base images up-to-date, is de
> layer-ordening optimaal voor cache, en klopt de port-mapping met wat
> Quarkus daadwerkelijk publiceert?

---

## Escape hatches tijdens de talk

- **Claude hangt** → `cd ../slim-schakelen-voorbeeld && ./mvnw quarkus:dev` → werkende
  versie live tonen, praat verder over het proces.
- **EnergyZero down** → `DEMO_MODE=offline mvnw quarkus:dev`, dezelfde
  endpoints, fallback-JSON geladen.
- **Tijd op** → stop bij Spec 2, UI + Containerfile sla je over, ga direct
  naar wrap + discussie.
