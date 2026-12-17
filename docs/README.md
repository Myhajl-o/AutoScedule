# AutoSchedule Agent Documentation

This directory contains Markdown documentation for coding agents. The static website is separate and lives under `site/` (moved out of `docs/`); do not treat `docs/` as the web root and do not edit website files when working on app tasks.

## Reading order

1. **`tasks/` (outside `docs/`)** — read the current task file first for the goal and the reason/context behind the requested change. If no task file exists, use the user's request as the task context and do not invent goals.
2. **[`project.md`](project.md)** — what the app is, who uses it, main features, platforms, build artifact, and product constraints.
3. **[`code-style.md`](code-style.md)** — Java/XML/resource conventions, Ukrainian UI/comment language rule, layout/style patterns, and test conventions.
4. **[`architecture.md`](architecture.md)** — package structure, key classes, data flows, persistence and backup/uninstall behavior, build/test pipeline, and the class diagram at [`diagram/class_diagram.drawio`](diagram/class_diagram.drawio).

## Quick facts

- Native Android app in Java + XML, package `com.auto.schedule`.
- Minimum Android 8.0 (API 26); target/compile SDK 36; build-tools 36.0.0.
- Canonical build: `./build.sh` from the repository root; artifact: `app-signed.apk`.
- Fast tests: `mvn -B test` (JUnit 4 on Android-independent classes).
- UI strings and existing code comments are Ukrainian; preserve that convention.
