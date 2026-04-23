# 03 — UI Design Brief (voor Claude Design)

Nu de backend draait, bouwen we een gezicht: één pagina die de gebruiker
vraagt om duur + deadline en het optimale venster toont met een
prijsgrafiek.

## Waarom een andere tool?

[Claude Design](https://claude.ai/design) is een **visuele** design-tool. Je
beschrijft wat je wilt zien, krijgt een interactief design terug dat je
kunt exporteren naar Claude-Code-compatible artifacts.

Waarom niet in Claude Code zelf?
- UI-werk is **exploratief**: je wilt visueel itereren, niet tekstueel
- Een spec zit hier in de weg
- Je krijgt meteen gestileerde output, zonder zelf CSS te moeten schrijven

Niet alles is een spec.

## De brief

Open Claude Design in je browser. Paste:

```
Landingspagina voor Slim Schakelen — een tool die laat zien wanneer je
het goedkoopst je wasmachine, EV of warmtepomp kunt laten draaien op
basis van dynamische energieprijzen.

Mood: energie / duurzaamheid. Rustige, warme duisternis met groene
accenten; géén corporate SaaS-dashboard. Denk: avondlucht + stroom-groen.
Default dark mode. Systeemfont of Inter.

Layout (verticaal, max-width ~960px, gecentreerd):
1. Header — kort en punchy. "Slim Schakelen" + onderregel "Wanneer draai
   je 'm het goedkoopst?"
2. Control-kaart — twee inputs naast elkaar: Duur (uren, integer,
   default 3) en Uiterlijk klaar (datum-tijd, default morgen 07:00).
   Plus radio/toggle stroom/gas (default stroom). Grote groene knop
   "Vind goedkoopste venster".
3. Resultaat-kaart — verschijnt ná indienen. Startmoment + eindmoment
   in mensentaal ("vanavond 23:00 t/m 02:00"). Gemiddelde prijs (€/kWh,
   4 decimalen). Besparing t.o.v. duurste venster als percentage met
   groot cijfer ("−43%") en subtiele context-regel.
4. Prijs-grafiek — bar-chart met één bar per uur over de relevante
   horizon (nu t/m deadline+paar uur buffer). Hover-tooltip toont tijd
   en prijs. Gekozen venster gehighlight met groene overlay of
   gekleurde bars. As-labels licht.
5. Partial-state indicator — als API partial:true: subtiele notificatie
   "Een paar prijsslots ontbreken."
6. Error-state — bij horizon_exceeded: uitleg dat prijzen nog niet
   gepubliceerd zijn (EPEX publiceert ~13:00-15:00 CET) + "bekend tot:
   knownUntil".

Interactie: submit laadt alleen resultaat + grafiek opnieuw — geen
full-page reload. Responsive: grafiek leesbaar op mobiel, resultaat-
kaart stapelt boven.

Dataformaat van de backend:
{
  "startTime": "2026-04-24T02:00:00+02:00",
  "endTime": "2026-04-24T05:00:00+02:00",
  "averagePrice": 0.08421,
  "savingsVsWorst": 0.4312,
  "pricesPerSlot": [{"start":"...","end":"...","price":0.091}, ...],
  "partial": false
}

Geen routing, geen login. Eén pagina. Nederlands. Exporteer als
Claude-Code-compatible artifact.
```

## Wat je krijgt

Claude Design produceert een interactief design. Speel ermee — pas kleuren,
spacing, componenten aan tot het klopt. Dat is de *exploratieve* kracht
van de tool.

Tevreden? Exporteer als artifact (knop rechtsboven). Je krijgt een bestand
of clipboard-text die je in de volgende stap doorgeeft aan Claude Code.

Door naar [`04-ui-integration.md`](04-ui-integration.md).
