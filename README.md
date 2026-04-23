# Claude Code voor Java-developers

Materiaal van mijn Claude Code talk bij SDB (23 april 2026). 1 à 2 uur,
live coding, Java-focus — rond Claude Code, Spec Kit, Plan mode, context7
en jdtls-lsp.

We bouwen live een kleine Quarkus-service ("Slim Schakelen") die het
goedkoopste venster vindt om bijvoorbeeld je wasmachine te draaien, op
basis van dynamische energieprijzen via de EnergyZero-API.

## Structuur

| Pad | Wat | Hoe te gebruiken |
|---|---|---|
| [`slides/`](slides/) | De deck als `.pdf` (lees-offline) én `.html` (interactief in browser) | `open slides/presentation.pdf` of `open slides/presentation.html` |
| [`starter/`](starter/) | Lege Quarkus-scaffold met `CLAUDE.md`, `.mcp.json` (context7), Spec Kit en de fallback-JSON's. Bevat ook `prompts/` met stap-voor-stap uitleg per demo-beat. | `cd starter && claude` — lees `starter/prompts/README.md` en volg de stappen |
| [`slim-schakelen-voorbeeld/`](slim-schakelen-voorbeeld/) | De volledige werkende implementatie zoals tijdens de talk gebouwd — incl. UI, tests en speckit-output per feature | `cd slim-schakelen-voorbeeld && ./mvnw quarkus:dev` → `http://localhost:8080/` |

## Quick-start voor attendees

Vereist: Claude Code + Spec Kit (zie [Benodigde tools](#benodigde-tools)).

```bash
git clone https://github.com/CoffeeSprout/sdb-claude-code.git
cd sdb-claude-code/starter
specify init --here --ai claude --force   # eenmalig: installeer speckit-skills
claude
# lees starter/prompts/README.md en volg 01 → 05
```

Je kunt de demo ook "offline" draaien met gecachete EnergyZero-data:

```bash
DEMO_MODE=offline ./mvnw quarkus:dev
```

## Benodigde tools

Alles getest op macOS (arm64); Linux werkt meestal hetzelfde, Windows
mogelijk met aanpassingen.

### Claude Code

- Website: <https://claude.com/claude-code>
- Install (macOS/Linux): `curl -fsSL https://claude.ai/install.sh | bash`
- Docs: <https://code.claude.com/docs/en/overview>

### Spec Kit (`specify`)
Het framework achter de `/speckit-*` slash-commands. Spec-driven development
workflow: constitution → specify → plan → tasks → implement.

- GitHub: <https://github.com/github/spec-kit>
- Install (Homebrew, macOS): `brew install specify`
- Install (uv, elk OS): `uv tool install specify-cli --from git+https://github.com/github/spec-kit.git`
- Vereist: Python 3.11+ (voor de uv-route), Git
- Verifieer: `specify version` en `specify check`

### Context7 (MCP-server voor live library-docs)
Injecteert actuele library-documentatie in je Claude-sessie — geen
hallucinated API's meer.

- Website: <https://context7.com>
- GitHub: <https://github.com/upstash/context7>
- Install (recommended, interactief): `npx ctx7 setup --claude` (OAuth +
  gratis API-key voor hogere rate-limits)
- Install (anoniem, geen key): `claude mcp add -s user context7 --transport http https://mcp.context7.com/mcp`
- Werkt per-project via het `.mcp.json` in `starter/` of
  `slim-schakelen-voorbeeld/` — als je `claude` daar start is hij al actief
- Verifieer: in je sessie `/mcp` → moet `context7` tonen als `connected`

### jdtls (Eclipse JDT Language Server)
Geeft Claude Code **semantische** Java-intelligentie — refactors,
find-references, go-to-definition. Geen tekst-grep meer voor symbols.

- GitHub: <https://github.com/eclipse-jdtls/eclipse.jdt.ls>
- Install (macOS): `brew install jdtls`
- Vereist: JDK 21+ (Temurin / OpenJDK)

### jdtls-lsp (Claude Code plugin)
De integratie tussen Claude Code en `jdtls`.

- Plugin-pagina: <https://claude.com/plugins/jdtls-lsp>
- Install: `claude plugins install jdtls-lsp@claude-plugins-official`
- Activeert automatisch zodra Claude een `.java` bestand aanraakt

## Over het framework

Tijdens de talk bouwden we met **Quarkus** omdat het publiek Java-devs
waren. De prompts en `CLAUDE.md` zijn Quarkus-specifiek geformuleerd — pas
ze aan voor Spring Boot, Micronaut, of welk framework je ook prefereert. De
*aanpak* (spec-driven + plan mode + context7 + LSP) is
framework-onafhankelijk.

## Licentie

MIT — zie [LICENSE](LICENSE).

---

Vragen? Mail <barry@coffeesprout.com> of open een issue.
