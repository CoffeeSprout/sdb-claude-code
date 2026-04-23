# 05 — Containerfile via Plan Mode

Laatste stuk: verpak de app voor deployment.

## Waarom plan mode?

Infra-werk is de plek waar **review-vóór-execute** het meest oplevert.
Een Containerfile lijkt simpel tot hij niet werkt — verkeerde base image,
suboptimale layer-volgorde, port-mismatches. Je wilt Claude's plan
*lezen* voordat Claude begint.

Plan mode in Claude Code: druk **Shift-Tab** twee keer (je ziet het in de
balk onderaan). Claude bouwt dan eerst een plan; jij drukt Execute als je
'm goedkeurt.

## De prompt

Zet plan mode aan. Paste:

```
Maak een Containerfile voor deze Quarkus-app (multi-stage, kies zelf
tussen JVM-mode en native-image en leg uit waarom). Base images uit
registry.access.redhat.com (UBI), geen Docker Hub.

Maak ook een korte deploy-preview.md die laat zien hoe ik dit draai op
Proxmox achter HAProxy met TLS-terminatie. Een simpele Podman-compose of
systemd-unit is voldoende — geen Kubernetes.

Ik wil je plan eerst kritisch lezen — in het bijzonder: zijn de base
images up-to-date, is de layer-ordening optimaal voor cache, en klopt de
port-mapping met wat Quarkus daadwerkelijk publiceert?
```

## Waar op letten in het plan

Voordat je Execute drukt, check:

1. **Base image**: wordt een concrete versie genoemd (bv. `ubi9`) of iets
   vaags als "latest"? Latest = breekt later.
2. **Layer-ordening**: staan dependencies *vóór* source? Dat is cruciaal
   voor cache-hits bij rebuilds.
3. **Port-mapping**: Quarkus default = 8080, plan zegt ook 8080? Check.
4. **Native vs. JVM**: Claude's keuze onderbouwen? Native = kleinere image,
   langere build. JVM = snellere builds, hogere memory. Is de keuze juist
   voor *jouw* situatie?
5. **Non-root user**: draait het container-proces niet als root? (Security-
   hygiëne.)

Als iets ontbreekt of niet klopt: **stop, vraag om aanpassing, lees
opnieuw**. Pas dan Execute.

## Verificatie

```bash
podman build -t slim-schakelen:latest .
podman run --rm -p 8080:8080 slim-schakelen:latest
# in andere terminal:
curl http://localhost:8080/prices?date=2026-04-23&usageType=electricity
```

## Klaar

Vergelijk je resultaat met `../slim-schakelen-voorbeeld/` om te zien waar
ik andere keuzes maakte dan jij.
