---
layout: post
title: "Notifications Come Home"
date: 2026-12-29
entry_type: note
subtype: diary
projects: [casehubio/qhorus]
tags: [architecture, migration, notifications, subscriptions, delivery]
---

# Notifications Come Home

The notification infrastructure never belonged in platform. It ended up there because platform was the first repo that existed, and notifications were one of the first things we built. But notifications are a coordination concern — who gets told what, through which channel, based on which subscriptions. That's qhorus territory. The notification-bridge module in qhorus, which existed solely to shuttle events across the repo boundary into platform's subscription engine, was the clearest symptom: a bridge that shouldn't need to exist.

So we moved everything. Not incrementally, not behind a compatibility layer — a full extraction. Eighty-two API types across four packages (notification, subscription, delivery, and notification settings), thirty-three implementation modules (the full matrix: core, inmem, jpa, spring-jpa variants for notifications, subscriptions, dispatch, delivery tracking, and digests), ten NoOp `@DefaultBean` implementations, and all the CDI wiring that connects them. The package prefix changed from `io.casehub.platform.api` to `io.casehub.qhorus.api` for the SPIs, and from `io.casehub.platform` to `io.casehub.qhorus` for the implementations.

The migration touched all ten repos in the slot. Every consumer — engine, devtown, work, connectors, iot, soc, fsitrading, life — imports notification or subscription types. Three hundred and thirty files needed import updates. The heaviest consumers were devtown (fourteen files), connectors (thirteen), and soc (ten). Three repos had explicit Maven module dependencies that needed repointing: devtown, soc, and life.

What stayed in platform was deliberate. The `DataSourceRegistry` and `DataSource` abstractions are general-purpose alpha network infrastructure — the Rete-derived event matching engine that the subscription system sits on top of. `SubscriptionHandle` (despite the name suggesting notifications) is the alpha network's processor lifecycle handle, unrelated to notification subscriptions. `ExpressionEvaluator`, `Path`, and the MCP annotation types all stayed too. The notification types in qhorus-api reference these through its existing transitive dependency on platform-api, so no circular dependency.

The interesting bugs were both about files that scripts don't reach. The migration script updated all Java package declarations and imports correctly, but the directory structure within the thirty-three implementation modules still had the old `io/casehub/platform/` paths — a mismatch that Java compilers don't tolerate. One hundred and thirty-six files needed their directories physically restructured to match the new package declarations. Then the Spring Boot `AutoConfiguration.imports` files — five META-INF files that reference auto-configuration classes by fully qualified name. The package changed, the FQCNs didn't. Spring Boot would have silently skipped auto-configuration at runtime, with no compile-time signal that anything was wrong. Both were caught before any build ran with tests.

The notification-bridge in qhorus is now importing from local packages instead of reaching across to platform. It still works as a bridge — converting qhorus commitment lifecycle events into subscribable notifications — but the type boundary it was designed to cross no longer exists. Whether it should be inlined into the notification runtime is a separate question, filed as qhorus#575.

The broader point: CaseHub's repo topology was shaped by build order, not by domain boundaries. Platform accumulated coordination infrastructure because it was the dependency root. Moving notifications to qhorus is the first correction — qhorus owns coordination, so the subscription engine, dispatch pipeline, delivery tracking, and notification preferences now live where they conceptually belong. The DataSource alpha network stays in platform because it genuinely is foundational infrastructure — it's not tied to notifications any more than a database is tied to whatever schema you put in it.
