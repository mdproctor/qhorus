---
layout: post
title: "The Compiler Finds the Edges"
date: 2026-12-29
entry_type: note
subtype: diary
projects: [casehubio/qhorus]
tags: [architecture, migration, verification, circular-dependency, cdi, maven]
series: notification-migration-to-qhorus
---

# The Compiler Finds the Edges

*Continues from [Notifications Come Home](2026-12-29-mdp01-notifications-come-home.md).*

The migration moved eighty-two API types and thirty-three implementation modules from platform to qhorus. All ten repos compiled with `-DskipTests`. That proved the happy path — imports resolve, Maven reactor builds. Running `mvn verify` proved the rest: everything the compiler, Quarkus CDI validation, and test suites actually exercise at runtime.

Three categories of issues surfaced, none of them visible to `-DskipTests`.

![Issue categories uncovered by mvn verify](images/verify-issue-categories.svg)

## SubscribableEvent was in the wrong place

The first compilation failure was a circular dependency. `CapacityPressureEvent` in platform-api imports `SubscribableEvent` — but the migration had moved `SubscribableEvent` to qhorus-api. Platform-api can't depend on qhorus-api. That's the wrong direction.

Seven platform types implement `SubscribableEvent`: capacity pressure, certificate expiry, and five registration events. These are foundational events that happen to be subscribable — the interface is a contract that says "I can flow through the subscription engine," not a notification-specific type. It belongs with the events that implement it, not with the engine that consumes it.

![SubscribableEvent circular dependency — before and after](images/subscribable-event-circular-dep.svg)

The fix: move `SubscribableEvent` back to `platform-api` at `io.casehub.platform.api.subscription`. Every consumer gets it transitively through platform-api, which qhorus-api already depends on. Thirty-five files across six repos needed the import updated — the script that fixed them the first time only handled the `import` statement form, missing three fully-qualified references buried in test assertions.

The deeper circular dependency was subtler. Platform's observability, spring-actuator, and spring modules all referenced delivery and subscription types that had migrated to qhorus: `DeliveryChannelRegistry` for health checks, `SubscriptionStore` for REST controller wiring, `NotificationDispatcher` for engagement tracking. These weren't in platform-api — they were in higher-level platform modules that could theoretically depend on qhorus-api. But platform builds first. If platform needs qhorus-api in the Maven reactor, the build order breaks.

The right answer: these are notification-specific integrations that belong in qhorus. I removed `DeliveryChannelHealthCheck`, `DeliveryChannelHealthIndicator`, the delivery gauge from `PlatformGaugeBinder`, and the notification REST controller wiring from `RestControllersAutoConfiguration`. They need to be re-created in qhorus's spring and quarkus layers — filed as qhorus#582.

## The references that survived -DskipTests

The migration script updated package declarations and imports for 136 files. What it missed:

Eight files had the directory structure corrected to `io/casehub/qhorus/` but the `package` declaration still said `io.casehub.platform`. Java's compiler doesn't always enforce directory-to-package matching strictly in all Maven configurations, so these compiled. But downstream modules referencing them by the declared package name — which was wrong — failed.

The spring-boot-starter POM still listed five notification JPA modules under their old `casehub-platform-*` artifact IDs. The GraphQL code generator in platform-spring still pointed to `../subscriptions-core`, which no longer existed in platform's directory tree. The REST code generator pointed to `../notification-dispatch` and `../notification-dispatch-core`, also gone. The `index-dependency` entries in test `application.properties` files referenced old artifact IDs. All of these survived `-DskipTests` because Maven doesn't resolve provided-scope or test-scope dependencies during compilation of main sources.

## CDI wiring gaps

Quarkus CDI validation runs at build time during `@QuarkusTest`, not during `mvn compile`. Two unsatisfied dependencies emerged in the notifications module's tests: `ReplyHintResolver` and `EntityWatcherProvider` had no `@DefaultBean` on the test classpath. The implementations live in `casehub-qhorus-runtime-core` — adding it as a test dependency seemed right until it pulled in ledger JPA entities transitively, triggering a Quarkus datasource configuration error. The fix was to drop the runtime-core dependency and provide minimal `@DefaultBean` producers directly in the test module. Two method references, no transitive baggage.

The jandex Maven plugin version was another casualty. The migrated module POMs used `${jandex-maven-plugin.version}`, a property defined in platform's parent POM. Qhorus's parent POM manages the same plugin through `pluginManagement` at a fixed version. Removing the explicit version references from twenty-one POMs let them inherit from pluginManagement. And qhorus-api needed a `maven-jar-plugin` test-jar execution that platform-api had — the migrated modules' test dependencies expected `casehub-qhorus-api:test-jar`, which didn't exist until the execution was added.

## Where it stands

Platform and qhorus pass `mvn verify` — all modules compile, all tests green. The consumer repos (engine, devtown, connectors, iot, soc, fsitrading, life) have their POM dependency versions and import fixes committed. Engine and IoT have pre-existing test failures unrelated to the migration — an `AgentProvider`-to-`ChatModel` refactoring that wasn't completed in test code.

The pattern across all three categories is the same: `-DskipTests` checks that Maven can resolve dependencies and the compiler can find symbols. It doesn't check that CDI can wire beans, that Quarkus can build its augmented application, that Spring Boot can discover auto-configuration classes, or that fully-qualified references in test assertions point to the right package. Every one of these failures was invisible until the full `verify` lifecycle ran. The lesson is old but it doesn't stop being true: compilation is necessary but nowhere near sufficient. The interesting bugs live in the runtime model — the things the compiler can't see.
