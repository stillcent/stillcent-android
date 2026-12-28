# StillCent — Android

> **StillCent — On-device money tracking. No logging. No cloud. Every cent.**

[![CI](https://img.shields.io/github/actions/workflow/status/stillcent/stillcent-android/ci.yml?branch=main&style=flat-square&logo=github)](https://github.com/stillcent/stillcent-android/actions)
[![Latest Release](https://img.shields.io/github/v/release/stillcent/stillcent-android?style=flat-square&label=Download%20APK&logo=android&color=green)](https://github.com/stillcent/stillcent-android/releases/latest)
[![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B_64--bit-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/)
[![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Database](https://img.shields.io/badge/Database-SQLCipher_Room_AES--256-005C8A?style=flat-square&logo=sqlite&logoColor=white)](https://www.zetetic.net/sqlcipher/)

StillCent is a **privacy-first, on-device financial tracker** for Android
that turns payment alerts—such as app notifications from wallets, banks, and
payment apps, or optional bank SMS—plus manual entries into an encrypted local
ledger, interactive Cash-Flow Heatmap, and Monthly Statement, with **zero cloud
inference, zero analytics trackers, and zero financial data leaving the device**.

The published APK targets **64-bit Android 8.0+ (API 26+)** (`arm64-v8a` for
physical devices and `x86_64` for emulators). 32-bit-only devices are not
supported.

## Screenshots

| Onboarding (Paper Light) | Home (Paper Light) | Home (Carbon Dark) | Llama Engine Diagnostics |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/onboarding-light.jpg" alt="Onboarding Paper Light" width="210"/> | <img src="docs/screenshots/home-light.jpg" alt="Home Cash-Flow Heatmap Paper Light" width="210"/> | <img src="docs/screenshots/home-dark.jpg" alt="Home Cash-Flow Heatmap Carbon Dark" width="210"/> | <img src="docs/screenshots/diagnostics-dark.jpg" alt="Llama Engine & GBNF Diagnostics" width="210"/> |

## Ecosystem Repositories

- **[stillcent-android](https://github.com/stillcent/stillcent-android)** —
  Android app (Kotlin, Jetpack Compose, Room + SQLCipher, `llama.cpp` JNI).
- **[stillcent-intelligence](https://github.com/stillcent/stillcent-intelligence)** —
  Canonical alert processing contracts (`stillcent.alert-pipeline/2`), golden
  prefilter vectors, prompt/grammar artifacts, and model evaluation.
- **[stillcent-ios](https://github.com/stillcent/stillcent-ios)** —
  Sibling iOS client sharing the same alert processing contracts.
- **[stillcent-web](https://github.com/stillcent/stillcent-web)** —
  Website and setup documentation for StillCent Android and iOS.

## Key Capabilities

- **Multi-Channel Capture & Currency-Aware Bank SMS**:
  Captures payment alerts locally from **App Notifications**
  (`FinancialNotificationListenerService` for wallets, banks, payment apps, and
  banking email notifications), **optional Bank SMS**, and **Manual Entry**.
  Confirming a primary currency during onboarding sets a smart default for Bank
  SMS: **ON** for 11 SMS-heavy currencies (`INR`, `AED`, `SAR`, `ZAR`, `PHP`,
  `IDR`, `MYR`, `THB`, `VND`, `TRY`, `KRW`)—with INR-only **Bank & UPI
  Notifications** vs global **Banking & Wallet Notifications**—and **OFF**
  (hidden during onboarding with a plain Settings note) for 22 global
  push/wallet-first currencies. A **Bank SMS Alerts** toggle is always available
  in **Settings → Alert Capture & Permissions**, and explicit user toggles are
  never overridden by later currency changes.
- **Consolidated On-Device Alert Pipeline (`stillcent.alert-pipeline/2`)**:
  Deterministic `SmsPrefilter` (`stillcent.alert-prefilter/2`) drops obvious
  non-transactional alerts (OTPs, promos, collect/mandate requests, telecom,
  brokerage summaries) pre-SLM as body-free `tombstoned_excluded` records.
  Eligible alerts run through advisory structural analysis and a single direct,
  non-thinking local SLM pass (`NonThinkingOutputGuard`), followed by strict
  Unicode-scalar grounding, exact minor-unit currency normalization across 33
  supported currencies, account resolution, 4-signal cross-source deduplication
  (`CrossSourceMerger`), and a 5-minute same-source duplicate window (`300_000` ms).
- **Rams Counterbalance 3-Tab UX**: Paper Light & Carbon Dark
  themes (`Auto / Light / Dark`), tabular monospace amounts (`tnum`), Home
  Cash-Flow Heatmap (`Out | In | Net` with P28/P58/P84 percentile bucketing,
  multi-currency selector, and Monthly Statement sheet), Monotonic Newest-First
  Vertical Timeline Ledger with Verified Ledger Receipt (including linked
  multi-source evidence), Manual Entry sheet, and a single reusable 4-Field
  Tap-Word Grounded Editor (multi-word toggleable Counterparty, Amount, and
  Account; word-grounded Direction with explicit `Debit | Credit` switch) for
  both Review and Edit.
- **Automatic Persistence & Grounded Review**: Complete, clear posted
  transactions persist atomically to `Transactions`; valid `none` alerts settle
  as body-free `tombstoned_none`; ambiguous, unresolved, duplicate, or invalid
  extractions enter `Review` with immutable source text, multi-word tap-to-ground
  chips, and revision-bound local feedback.
- **Encrypted Local Storage & Offline Backup/Restore**: Room (**v10**,
  migrations `v1–v10`) backed by **SQLCipher (AES-256)** with an Android
  Keystore-wrapped database key that fails closed if Keystore is unavailable,
  `android:allowBackup="false"`, and a confirmed full-erase control in Settings
  (preserving downloaded GGUF models). Under **Settings → Privacy & Data →
  Export & Backup**, users can export posted transactions to RFC 4180 **CSV**
  (formatted from exact 64-bit integer minor units with zero floating-point
  math) or save/restore a versioned **JSON** local backup
  (`stillcent.ledger-backup/1`, raw alert bodies excluded by default) via
  Android Storage Access Framework (`ACTION_CREATE_DOCUMENT` /
  `ACTION_OPEN_DOCUMENT`) with zero extra storage permissions, atomic
  duplicate-safe restore, and fail-closed validation.
- **3-Mode Alert Processing & Manual Sync**: Alert processing supports
  **Manual** (default), **Daily** (scheduled daily sync prompt notification,
  default 21:00), and **Instant** modes in Settings. When Instant mode is
  enabled, incoming alerts are admitted to an encrypted outbox and scheduled in
  WorkManager using only opaque candidate keys. Manual recent and historical
  scans remain available from Home.
- **Hardware-Tuned Local Inference**: `llama.cpp` JNI with Arm KleidiAI
  acceleration (`arm64-v8a`), dynamic KV cache precision (`F16` on FP16-capable
  CPUs, `Q8_0` fallback), auto thread sizing, and SHA-256-keyed static prefix
  KV caching on disk.

## Module Architecture

```text
stillcent-android/
├── :app            Jetpack Compose Rams Counterbalance UI, 3-tab shell (Home/Transactions/Settings), Review, Manual Entry, Live Inspector
├── :pipeline       Consolidated alert coordinator, SmsPrefilter, StructuralSmsAnalyzer, validator, AlertSourcePreferences, WorkManager
├── :notifications  FinancialNotificationListenerService, MonitoredAppsRepository, payload extraction, update debouncing
├── :inference      Process-wide SlmRuntimeCoordinator, llama.cpp C++/JNI engine, model downloader
├── :data           SQLCipher Room v10 database, migrations (v1–v10), DAOs, repositories, CrossSourceMerger, CurrencyScaleRegistry, LedgerBackupRepository, Review store
├── :sms            SMS BroadcastReceiver and Android Telephony inbox reader
└── :hardware       RAM/CPU/storage capability profiler and SLM tier selector
```

See [docs/architecture.md](docs/architecture.md) for the full pipeline dataflow,
contract verification, and concurrency/privacy invariants.

## Dynamic SLM Selection Matrix

Every tier executes the same **direct non-thinking JSON extraction** path
enforced by `NonThinkingOutputGuard`. Initial onboarding prepares the compact
starter model (`Qwen3-0.6B Q4_K_M`, ~385 MB) after explicit confirmation;
devices with higher RAM and ARMv8.2-A `i8mm` + `dotprod` CPU support can
upgrade to a larger tier from Home or Settings.

| Tier ID | Model | Quant | Approx. Size | Min RAM | CPU Requirement | Role |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `gemma4-e2b-q8_0` | Gemma 4 E2B | `Q8_0` | ~5.0 GB | 8.0 GB | ARMv8.2-A (`i8mm` + `dotprod`) | Highest quality |
| `gemma4-e2b-q4_k_m` | Gemma 4 E2B | `Q4_K_M` | ~3.1 GB | 6.0 GB | ARMv8.2-A (`i8mm` + `dotprod`) | Balanced mid-high |
| `qwen3-1.7b-q8_0` | Qwen3-1.7B | `Q8_0` | ~1.9 GB | 4.0 GB | ARMv8.2-A (`i8mm` + `dotprod`) | High-quality mid-range |
| `qwen3-1.7b-q4_k_m` | Qwen3-1.7B | `Q4_K_M` | ~1.1 GB | 3.5 GB | ARMv8.2-A (`i8mm` + `dotprod`) | Balanced mid-range |
| `qwen3-0.6b-q8_0` | Qwen3-0.6B | `Q8_0` | ~0.7 GB | 2.5 GB | Standard 64-bit ARMv8 / x86_64 | Lightweight fallback |
| `qwen3-0.6b-q4_k_m` | Qwen3-0.6B | `Q4_K_M` | ~385 MB | 2.2 GB | Standard 64-bit ARMv8 / x86_64 | Default onboarding starter |
| Blocked | — | — | — | < 2.2 GB | — | Unsupported for local SLM |

GPU offloading is intentionally disabled on Android because CPU NEON / KleidiAI
micro-kernels outperform mobile Vulkan/OpenCL JNI roundtrips for these models.

## Getting Started

### Prerequisites

- **JDK 17**
- **Android SDK 36** (`platforms;android-36`, `build-tools;36.0.0`, `platform-tools`)
- **Android NDK `27.3.13750724`** and **CMake `3.22.1`**
- **Android Studio** (recent stable release) or command-line SDK tools

Create a local `local.properties` (git-ignored):

```properties
sdk.dir=/path/to/android-sdk
ndk.dir=/path/to/android-sdk/ndk/27.3.13750724
```

### Build & Test Commands

```bash
# Clone
git clone https://github.com/stillcent/stillcent-android.git
cd stillcent-android

# Run all unit tests across all 7 modules
./gradlew testDebugUnitTest --no-daemon --stacktrace

# Verify instrumented tests compile and package cleanly
./gradlew compileDebugAndroidTestKotlin assembleDebugAndroidTest --no-daemon --stacktrace

# Run Android lint
./gradlew lintDebug --no-daemon --stacktrace

# Build the debug APK (com.stillcent.debug)
./gradlew :app:assembleDebug --no-daemon --stacktrace
```

On Windows PowerShell, substitute `.\gradlew.bat`. Stable signed release APKs
are built and published exclusively through `.github/workflows/release.yml` (see
[docs/releasing.md](docs/releasing.md)).

## Documentation

- [AGENTS.md](AGENTS.md) — engineering rules, invariants, and branch/release discipline
- [CONTRIBUTING.md](CONTRIBUTING.md) — branch workflow, Conventional Commits, and PR expectations
- [docs/architecture.md](docs/architecture.md) — modules, multi-channel alert pipeline, runtime, and security architecture
- [docs/design-system.md](docs/design-system.md) — Rams Counterbalance color tokens, typography, and spacing grid
- [docs/ux-spec.md](docs/ux-spec.md) — Canonical Rams Counterbalance UX specification (Android & iOS parity)
- [docs/testing-and-emulator.md](docs/testing-and-emulator.md) — unit/instrumented testing, `adb`, and synthetic SMS injection
- [docs/releasing.md](docs/releasing.md) — CI/CD controls, Release Please, signing, verification, and recovery

## Copyright and Usage

Copyright © 2026 Manish Aradwad. All rights reserved.

This repository is **not open source at this time**. No license is granted to
use, modify, or redistribute its code or assets.

## Acknowledgments

- [llama.cpp](https://github.com/ggml-org/llama.cpp) — core local inference engine.
- [StillCent Intelligence](https://github.com/stillcent/stillcent-intelligence) — shared alert processing contracts, golden vectors, and model evaluation.
