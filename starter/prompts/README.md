# Prompts

Volg deze stappen in volgorde. Elke prompt zit in z'n eigen bestand met een
korte uitleg eromheen — *waarom* deze aanpak, wat je kunt verwachten, en
waar je op moet letten.

## Strategie in één oogopslag

Vier demo-momenten, drie verschillende werkwijzen — bewust gekozen om je
te laten voelen *wanneer* welke aanpak werkt:

| Stap | Wat | Hoe | Waarom die keuze |
|---|---|---|---|
| 01 | Prices endpoint | **Spec Kit** — `/speckit-specify` → `/speckit-plan` → `/speckit-implement` | Nieuwe feature met externe API — je wilt Claude een scherpe spec laten schrijven vóór er code is |
| 02 | Optimal-window endpoint | **Spec Kit** (tweede keer) | Algoritmisch probleem i.p.v. plumbing — zelfde workflow, ander type denkwerk |
| 03 | UI design | **Claude Design** (aparte tool), brief apart | Visueel werk is exploratief; een spec zou overkill zijn |
| 04 | UI integratie | **Directe prompt** in Claude Code na export | Je hebt een artifact, nu wil je dat het ergens landt |
| 05 | Containerfile | **Plan mode** | Infra-werk — je wilt Claude's plan lezen en kritisch beoordelen vóór execute |

## Voordat je start

Check dat alles geïnstalleerd is:

```bash
claude --version            # Claude Code
specify version             # Spec Kit ≥ 0.7
jdtls --help | head -1      # Java LSP
```

**Éénmalig per clone** — installeer de speckit slash-commands in deze
folder:

```bash
specify init --here --ai claude --force
```

Dit plaatst `.claude/skills/` en `.specify/` met de juiste registratie
zodat `/speckit-specify`, `/speckit-plan` en `/speckit-implement`
automatisch werken in je Claude-sessie.

Context7 hangt al via `.mcp.json` in deze map — automatisch actief als je
`claude` start vanuit deze folder.

## Tip: eerst editten, dan pasten

De prompts hieronder zijn vrij lang. Als je ze direct in Claude Code
paste't, worden ze in de input-buffer getoond als `[N lines pasted]` —
een *collapsed block* dat je niet inline kunt bewerken. Wil je iets
aanpassen (andere framework, andere test-scope, andere edge cases), doe
dat dan **eerst in je editor** en paste daarna het eindresultaat.

Alternatieven:
- Paste toch en corrigeer in een volgende prompt (*"wijzig X in de
  vorige instructie naar Y"*). Claude onthoudt de context.
- Open een scratch-file, pas daar aan, dan copy-paste-aanroep.

## Volgorde

1. [`01-prices-fetcher.md`](01-prices-fetcher.md) — eerste speckit-flow
2. [`02-optimal-window.md`](02-optimal-window.md) — tweede speckit-flow
3. [`03-ui-design-brief.md`](03-ui-design-brief.md) — brief voor Claude Design
4. [`04-ui-integration.md`](04-ui-integration.md) — integratie van de UI-export
5. [`05-containerfile.md`](05-containerfile.md) — plan mode voor infra

## Verwachtingen over tijd

Ruw: 10-15 min per endpoint als het loopt. De UI-stap hangt af van Claude
Design (5-10 min ontwerp + 10-20 min integratie). Containerfile: 5 min plan,
evt. 5 min execute.

Als het lang duurt: check of Claude in een test-loop vastzit. Zo ja:
Ctrl+C, vraag "waar sta je nu", herformuleer.
