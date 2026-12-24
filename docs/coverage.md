# Code coverage

Kover report of the JVM and Android host test runs (`./gradlew koverHtmlReport`), measured on
21 Dec 2026. Generated code (SQLDelight queries, Compose resource accessors) is excluded.
Kotlin/Native and the Swift code cannot be measured by Kover; the iOS side is covered by the
same shared tests running on the iOS Simulator and by the Maestro flows.

## Total

| Line | Method | Class | Branch | Instruction |
| --- | --- | --- | --- | --- |
| 85.0% | 81.6% | 85.2% | 54.5% | 74.9% |

## By module

| Module | Line | Branch | Method |
| --- | --- | --- | --- |
| `shared:domain` | 99.0% | 83.6% | 96.8% |
| `shared:protocol` | 100.0% | 59.7% | 100.0% |
| `shared:data` | 93.8% | 75.4% | 93.2% |
| `shared:ui` | 76.5% | 37.5% | 69.7% |
| `server` | 79.8% | 48.6% | 81.8% |

## By package

| Module | Package | Line | Branch |
| --- | --- | --- | --- |
| `shared:domain` | `domain.insights` | 100.0% | 83.3% |
| `shared:domain` | `domain.model` | 96.8% | – |
| `shared:domain` | `domain.money` | 98.7% | 84.2% |
| `shared:domain` | `domain.platform` | 95.2% | – |
| `shared:domain` | `domain.repository` | 100.0% | 62.5% |
| `shared:domain` | `domain.rules` | 100.0% | 80.6% |
| `shared:domain` | `domain.sync` | 100.0% | 86.4% |
| `shared:protocol` | `protocol` | 100.0% | 59.7% |
| `shared:data` | `data` | 31.2% | 0.0% |
| `shared:data` | `data.di` | 100.0% | 25.0% |
| `shared:data` | `data.local` | 100.0% | 100.0% |
| `shared:data` | `data.receipts` | 100.0% | 100.0% |
| `shared:data` | `data.remote` | 100.0% | 66.7% |
| `shared:data` | `data.repository` | 92.2% | 83.3% |
| `shared:data` | `data.sync` | 94.4% | 74.0% |
| `shared:ui` | `ui.app` | 69.8% | 36.8% |
| `shared:ui` | `ui.components` | 73.2% | 52.1% |
| `shared:ui` | `ui.dashboard` | 87.2% | 33.3% |
| `shared:ui` | `ui.di` | 95.2% | 100.0% |
| `shared:ui` | `ui.expense` | 72.0% | 36.8% |
| `shared:ui` | `ui.format` | 72.0% | 25.0% |
| `shared:ui` | `ui.lock` | 96.6% | 50.0% |
| `shared:ui` | `ui.navigation` | 0.0% | 0.0% |
| `shared:ui` | `ui.search` | 82.9% | 28.3% |
| `shared:ui` | `ui.settings` | 79.1% | 48.8% |
| `shared:ui` | `ui.theme` | 98.0% | 56.0% |
| `server` | `server` | 79.8% | 48.6% |

Lower numbers are expected in a few places: `ui.navigation` and `ui.lock` are mostly Compose
wiring that the Maestro flows exercise on real devices, and `data` holds the platform factories
(SQLite driver, HTTP engine) that only run inside the apps.
