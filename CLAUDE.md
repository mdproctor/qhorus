<!-- GENERATED FILE — do not edit directly.
     Edit claude-md.yaml in this repo + platform.yaml in parent,
     then run: python3 ../parent/docs/claude-md/generate.py
     Source: docs/claude-md/template.md + platform.yaml + claude-md.yaml -->

# CLAUDE.md

**Name:** casehub-qhorus

## CaseHub Platform Context

**This repo:** Agent communication mesh, speech acts, commitments, A2A

**CaseHub** is a 31-repo Quarkus/Java platform for accountable multi-agent AI systems.
Four tiers:
- **Foundation:** platform, ledger, work, qhorus, eidos, neocortex, connectors, worker, ras, desiredstate, iot, pages, mosaic
- **Orchestration:** engine
- **Integration:** agency, claudony, workers, openclaw, ops, chat-app, casehub-langchain4j
- **Applications:** aml, clinical, devtown, life, drafthouse, quarkmind, soc, fsitrading, scaffold

This repo sits in the **foundation** tier.

**Pre-release discipline:**
- Best design is paramount — APIs can change across repos. No backward compatibility constraints.
- Right work in the right repo. Check platform docs first: does this already exist? Is this the right owner?
- Check decisions against the platform for coherence. Don't reinvent what another repo provides.

**Documentation — read via parent, write locally:**

Read all docs — including this repo's — through parent:
- `../parent/docs/INDEX.md` — start here, links to every repo and topic
- `../parent/docs/brief/PLATFORM-BRIEF.md` — full capability catalog
- `../parent/docs/repos/<name>/` — any repo's guides via submodule
- GitHub fallback: `https://raw.githubusercontent.com/casehubio/parent/main/docs/`

Parent aggregates all 31 repos as submodules under `docs/repos/<name>/`.
That includes this repo — don't follow links back into your own repo
through parent; you're already here.

Parent is READ-ONLY. Never commit or write to parent.

Write guide updates to this repo's local copies:
- `docs/guides/consumer-guide.md`
- `docs/guides/contributor-guide.md`

CI syncs local guides into parent's copies automatically.

---

## Project Type

**Type:** java
**Stack:** Java 21 (on Java 26 JVM), Quarkus 3.39.3, quarkus-mcp-server 1.11.1

---

## Work Tracking

**Issue tracking:** enabled
**Repository:** casehubio/qhorus

All commits reference an issue — `Refs #N` or `Closes #N`. Before implementation,
check for an active issue. If none, run issue-workflow Phase 1 first.

---

## Routing

| Artifact | Destination | Notes |
|----------|-------------|-------|
| adr | project | `docs/adr/` — promoted at epic close |
| specs | project | `docs/specs/` — promoted at epic close |
| blog | project | `docs/blog/` — promoted at work end |
| plans | workspace | stay permanently |
| design journal | workspace | JOURNAL.md stays permanently |
| snapshots | workspace | stay permanently |
| handover | workspace |  |

---

## Documentation Index

| Topic | Document | Section |
|-------|----------|---------|
| Module structure (45 modules) | `docs/guides/contributor-guide.md` | §Module Structure |
| API interface taxonomy | `docs/guides/contributor-guide.md` | §API Interface Taxonomy |
| Dispatch gate internals | `docs/guides/contributor-guide.md` | §Dispatch Gate |
| Channel gateway | `docs/guides/contributor-guide.md` | §Channel Gateway Internals |
| Delivery service | `docs/guides/contributor-guide.md` | §Delivery Service |
| Protocol enforcement SPI | `docs/guides/contributor-guide.md` | §Protocol Enforcement SPI |
| Channels & message types | `docs/guides/consumer-guide.md` | §Key Abstractions |
| Commitment lifecycle | `docs/guides/consumer-guide.md` | §Commitment Lifecycle |
| Consumer SPIs | `docs/guides/consumer-guide.md` | §Consumer SPIs |
| Configuration | `docs/guides/consumer-guide.md` | §Configuration |
| Ledger integration | `docs/guides/contributor-guide.md` | §Ledger Integration |
| Watchdog evaluation | `docs/guides/contributor-guide.md` | §Watchdog Evaluation |
| Principal integration | `docs/guides/contributor-guide.md` | §Principal Integration |
| Compliance signing | `docs/guides/contributor-guide.md` | §Compliance Signing Pipeline |
| Notification data flow | `docs/guides/contributor-guide.md` | §Notification Data Flow |
| Notification NoOp beans | `docs/guides/contributor-guide.md` | §NoOp DefaultBeans (notification SPIs) |
| Notification modules | `docs/guides/consumer-guide.md` | §Notification system |
| Notification Flyway | `docs/guides/consumer-guide.md` | §Notification Flyway locations |
| Modules to depend on | `docs/guides/consumer-guide.md` | §Modules to Depend On |
| Store SPIs | `docs/guides/consumer-guide.md` | §Store SPIs |
| MCP tool surface | `docs/guides/consumer-guide.md` | §MCP Tool Surface |
| REST API | `docs/guides/consumer-guide.md` | §REST API |

---

## Build & Test

```bash
mvn install -DskipTests -q              # install all modules
mvn verify                               # full test suite
```

**GitHub Packages:** `server-id: github` at `https://maven.pkg.github.com/casehubio/*`

**Use `mvn` not `./mvnw`** — wrapper not configured.

**Versions:** Quarkus `3.39.3`, casehub `0.4-SNAPSHOT`. Bump together across all repos.

---

## Communication Mesh

Qhorus is the agent communication mesh — the peer-to-peer coordination layer.
It has no dependency on engine or claudony. Any Quarkus app adds `casehub-qhorus`
and gets typed channels, speech-act messages, commitments, and normative audit.


---

## Critical Gotchas

These cause silent failures — read before making changes in the relevant area.

- **Named datasource required.** Qhorus entities need a `qhorus` named datasource. Without it, entities silently go to the default PU and may collide with app entities.
- **`MessageObserver` scope.** `LOCAL` observers fire in-process only. `CLUSTER` observers (WebSocket, Kafka, Webhook) need their backend module on the classpath — missing it silently drops events.
- **AllowedWriters ACL on channels.** If a channel has `allowedWriters` set, dispatches from senders not in the list are silently dropped (WARN logged). Omit `allowedWriters` for open channels.
- **Governance corpus patterns need literal anchors.** `PatternDiscriminator` strips patterns without at least one literal word at startup. Pure-variable patterns (`${decision}`) match arbitrary input.

---

## IntelliJ MCP Tools

Two servers available: `mcp__intellij__*` and `mcp__intellij-index__*`. Prefer IntelliJ over Bash for all code navigation. Check availability at session start.


---

## Writing Style Guide

Blog and diary entries: load `~/claude-workspace/writing-styles/blog-technical.md` before drafting.
