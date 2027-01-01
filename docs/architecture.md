# Architecture & Invariants

StillCent Android is a 7-module Kotlin/Android application implementing an
offline, encrypted, grounded multi-channel financial alert processing pipeline
(App Notifications, optional Bank SMS, and Manual Entry).

## Module Graph

```text
:app            Compose Rams Counterbalance UI (Home/Transactions/Settings), ViewModels, Hilt root, Live Inspector, Review/Edit & Manual Entry UI
  ├── :pipeline       DefaultSmsProcessingCoordinator, SmsPrefilter, StructuralSmsAnalyzer,
  │                   SmsExtractorValidator/Normalizer, SmsContractAssets, AlertSourcePreferences,
  │                   AutomaticProcessingPreferences (3-mode), WorkManager scheduling
  ├── :notifications  FinancialNotificationListenerService, MonitoredAppsRepository,
  │                   NotificationPayloadExtractor, NotificationIngestionBridge,
  │                   NotificationUpdateDebouncer, NotificationListenerHealth
  ├── :inference      SlmRuntimeCoordinator, LlamaEngine (llama.cpp JNI), DefaultDirectCandidateSelector,
  │                   NonThinkingOutputGuard, ModelDownloader / ParallelRangeDownloader
  ├── :data           AppDatabase (Room v10 + SQLCipher AES-256), migrations v1–v10, DAOs,
  │                   SmsProcessingStore, SmsReviewRepository, GroundedAccountResolver,
  │                   CrossSourceMerger, CurrencyScaleRegistry, LedgerBackupRepository
  ├── :sms            SmsReceiver (BroadcastReceiver), SmsReader (ContentProvider), SmsRepository
  └── :hardware       DeviceCapabilities profiler, SlmSelector, active tier resolution
```

## Consolidated Alert Pipeline (`stillcent.alert-pipeline/2`)

All new alert operations (from App Notifications or optional Bank SMS) execute
through one contract release (`stillcent.alert-pipeline/2`) coordinated by
`DefaultSmsProcessingCoordinator`.

```mermaid
flowchart LR
    A["App Notification / Bank SMS + Immutable Receipt Time"] --> B["Admitted Encrypted Operation"]
    B --> P["SmsPrefilter (stillcent.alert-prefilter/2)"]
    P -->|"excluded"| X["Body-free tombstoned_excluded"]
    P -->|"eligible"| C["StructuralSmsAnalyzer (advisory)"]
    C --> D["SlmRuntimeCoordinator -> Direct Non-Thinking SLM"]
    D --> E["SmsExtractorValidator + Normalizer"]
    E -->|"valid none"| N["Body-free tombstoned_none"]
    E -->|"abstain / invalid"| R["Review (review-case/2)"]
    E -->|"valid posted"| G["GroundedAccountResolver + CrossSourceMerger + 5-min Duplicate Window"]
    G -->|"unique account & clear"| T["Atomic Commit -> Transactions"]
    G -->|"unresolved / ambiguous / duplicate"| R
```

### Stage Responsibilities

1. **Channel Gating, Admission & Snapshot (`AlertSourcePreferences`, `SmsOperationSnapshotFactory`, `SmsProcessingStore`)**:
   - **App Notifications** (`FinancialNotificationListenerService`) capture
     alerts from enabled apps in `MonitoredAppsRepository`, debounce rapid
     notification updates (`NotificationUpdateDebouncer`), and track Android
     15/16 sensitive-redaction diagnostics.
   - **Bank SMS** (`SmsReceiver` / `SmsReader`) is optional and governed by
     `AlertSourcePreferences`: confirming a primary currency during onboarding
     applies a currency-driven default (`ON` for the 11 SMS-heavy currencies in
     `CurrencyScaleRegistry.smsHeavyCurrencies`: `INR`, `AED`, `SAR`, `ZAR`,
     `PHP`, `IDR`, `MYR`, `THB`, `VND`, `TRY`, `KRW`; `OFF` for the 22 global
     push/wallet-first currencies) without overwriting any explicit user toggle
     (`KEY_BANK_SMS_EXPLICIT`).
   - Admission persists the unchanged alert body, sender, source identity
     (`sourceChannel`, `sourceConnector`), immutable receipt timestamp, release
     manifest hash, currency/profile hashes, per-operation GBNF grammar and
     strict span-coordinate flags (both default `false`), and real GGUF SHA-256
     model identity into an owner-claimed operation row.
2. **Pre-SLM Exclusion (`SmsPrefilter` / `stillcent.alert-prefilter/2`)**:
   Deterministically excludes empty bodies, no-digit messages, gaming promos,
   collect/mandate requests, OTP/verification codes, telecom/data alerts,
   brokerage EOD summaries, and messages with no financial cue. Excluded messages
   settle immediately as **body-free `tombstoned_excluded`** records
   (`rawMessage = ""`, retaining only `sourceId`, body SHA-256 digest, safe
   reason code, and timestamp) without invoking the analyzer or SLM.
3. **Advisory Structural Analysis (`StructuralSmsAnalyzer`)**:
   Produces clause segments, normalized Unicode spans, candidate amounts,
   directions (blocked inside negated/pending/request/expectation/hold clauses),
   accounts (bank, card, VPA), counterparties, and cues. This output is strictly
   **advisory**—it assists the model and reviewer but never acts as a terminal
   allowlist or semantic verdict.
4. **Direct Non-Thinking SLM Extraction (`DefaultDirectCandidateSelector`)**:
   Executes one direct JSON extraction pass with chat-template thinking disabled
   for every model tier. `NonThinkingOutputGuard` aborts immediately on a
   non-JSON opening token or streamed/final thought markers across token
   boundaries, recording `runtime_mode_violation` without storing or displaying
   violating output. No thinking fallback exists.
5. **Strict Host Validation & Normalization (`SmsExtractorValidator`, `SmsExtractorNormalizer`)**:
   Validates schema, UTF-8 byte limits, verbatim Unicode-scalar spans against the
   unchanged source text (enforcing exact model-reported coordinates only when
   `strictSpanCoordinates` is enabled for the operation), and exact minor-unit
   money parsing (`CurrencyProfileRegistry` / `CurrencyScaleRegistry`).
   If validation or normalization fails, safely grounded partial fields are
   collected independently for Review.
6. **Account Resolution, Cross-Source Merging, Duplicate Window & Routing**:
   - `valid none` -> settles as body-free `tombstoned_none`.
   - `abstain` or validation/runtime failure -> retains for `Review`.
   - `posted` -> resolves normalized account reference (card/bank suffix, app
     account, or VPA) via `GroundedAccountResolver` against confirmed owned
     account aliases, evaluates 4-signal cross-source corroboration via
     `CrossSourceMerger` (merging companion alerts across distinct channels such
     as `Google Wallet + Bank Push` or `Google Pay + Bank SMS` without silently
     collapsing same-source repeats), and checks source-event idempotency,
     transaction fingerprint, and the **5-minute same-source duplicate window
     (`300_000` ms)** across `(accountId, direction, minorUnits, currency)`
     excluding the current source/operation.
   - Complete valid `posted` extractions with one uniquely resolved account and a
     clear duplicate assessment persist in **one Room transaction** (transaction,
     initial revision, processing result, persistence decision, and owner-fenced
     settlement). Any unresolved/ambiguous account, possible duplicate, or write
     conflict routes to `Review`.

## Cross-Repo Contract Synchronization

Canonical contract files are owned by
[stillcent-intelligence](https://github.com/stillcent/stillcent-intelligence):

- **Android packaged assets** (`pipeline/src/main/assets/sms_processing/`):
  `release-manifest.json` plus 18 Android artifacts (prompt, GBNF grammar, 8
  profiles including `app-catalog.json`, 8 schemas; 2 iOS-only Apple Foundation
  Models artifacts out of 20 manifest entries are skipped by `SmsContractAssets`).
- **Golden prefilter vectors** (`pipeline/src/test/resources/prefilter-vectors.json`):
  75 synthetic vectors (`stillcent.alert-prefilter/2`) verified by `SmsPrefilterTest`.
- **Line-ending invariant**: `.gitattributes` pins both directories to `eol=lf`.
  `SmsContractAssets.verify()` hashes raw asset bytes at runtime and fails closed
  on any CRLF byte (`\r`) or digest mismatch.

## Runtime, Model Identity & Performance

- **Single runtime boundary**: All production inference flows acquire leases
  through `SlmRuntime` / `SlmRuntimeCoordinator` (coordinated with app-level
  flows via `SlmAppFlowCoordinator`). Callers must not access `LlamaEngine`
  directly.
- **File-backed model identity**: `SmsModelIdentity` enforces a real 64-char
  lowercase SHA-256 of the loaded GGUF file bytes for every eligible operation.
- **CPU & KV cache tuning**:
  - Arm KleidiAI micro-kernels enabled on `arm64-v8a` (`dotprod`, `i8mm`, `sme`).
  - Dynamic KV cache precision: `F16` when native FP16 hardware is present,
    `Q8_0` fallback otherwise.
  - Native auto-threading (`0` delegates to `llama.cpp`, capping performance
    threads sensibly without thermal thrashing).
  - Disk-backed static prefix KV cache (`session_<sha256>.bin`) keyed to the
    prompt prefix hash, automatically pruning stale session files when
    `prompts/sms-extractor.txt` changes.
  - Parallel HTTP Range downloads write to `.part` temporary files and publish
    atomically only after transport completion.

## Security, Persistence & Recovery

- **SQLCipher Room v10**: Encrypted with AES-256 using a random key stored in
  Android Keystore-backed encrypted preferences (`EncryptedSharedPreferences`).
  Initialization fails closed if Keystore is unavailable. Explicit schema
  migrations cover `v1 -> v10` and preserve stored `native-integration-v4`,
  `native-integration-v5`, and `native-integration-v6` history alongside
  `stillcent.alert-pipeline/2` multi-channel source metadata and linked evidence.
- **3-Mode Alert Processing & Background Work**: `FinancialNotificationListenerService`,
  `SmsReceiver`, and `SmsWorkSchedulerImpl` respect `AlertSourcePreferences` and
  `AutomaticProcessingPreferences` (`SmsProcessingMode`: `MANUAL` default,
  `DAILY_PROMPT` with configurable daily prompt schedule, and `INSTANT`) inside a
  serialized consistency boundary. When Instant mode is enabled, raw alert
  evidence is admitted into the encrypted Room outbox and WorkManager receives
  **only** the opaque `candidate_key`.
- **Local Ledger Export & Backup/Restore (`stillcent.ledger-backup/1`)**:
  Because `android:allowBackup="false"` intentionally prevents cloud backups,
  **Settings → Privacy & Data → Export & Backup** provides 100% offline local
  portability via Android Storage Access Framework (`ACTION_CREATE_DOCUMENT` /
  `ACTION_OPEN_DOCUMENT`) with zero extra storage permissions:
  - **CSV Export (`LedgerCsvExporter` + `ExactMinorUnitDecimalFormatter`)**:
    Exports posted transactions with RFC 4180 escaping (`\r\n` line endings)
    and exact decimal amounts formatted purely from 64-bit integer minor units
    (zero `Double`/`Float` money math across 0-, 2-, and 3-decimal currencies).
    Raw alert bodies are excluded.
  - **JSON Backup & Restore (`LedgerBackupCodec` + `LedgerBackupRepository`)**:
    Exports accounts, account aliases, and posted transactions under versioned
    schema `stillcent.ledger-backup/1` (`schema_version = 1`,
    `includes_raw_alerts = false` by default). Restore strictly validates JSON
    types, schema/version, currency scales, duplicate IDs, and account
    references **before** opening a database transaction, then applies merges
    atomically inside `AppDatabase.withTransaction` with duplicate-safe,
    idempotent semantics (`insertIgnore` + source identity checks). Corrupt or
    unsupported files fail closed without mutating existing SQLCipher Room
    data, and error messages never echo financial values.
  - **Consistency boundary**: Export and restore actions are disabled while
    active sync, runtime work, or local erase is running
    (`SettingsUiState.canExportOrRestoreBackup`) and acquire a
    `SlmAppFlowCoordinator` lease (`SETTINGS_MANUAL`).
- **Confirmed local financial erase**: Settings exposes a confirmed erase flow
  (`runLocalFinancialEraseCriticalSection` + `LocalFinancialEraseRecovery`) that
  persists an erase marker, bumps the process-wide deletion epoch in
  `AlertSourcePreferences` (checked by live notification and SMS listeners),
  pauses/drains active admissions and ledger edits, clears all encrypted database
  tables, cancels financial notifications, resets setup and alert source
  preferences (including `KEY_BANK_SMS_EXPLICIT`), and recovers automatically on
  restart if interrupted mid-erase—while keeping downloaded GGUF model files intact.

## Review & Transparency Invariants

- Review displays the full immutable source alert with accessible per-field
  highlights and a single active native text selection, plus source-backed quick
  choices and an explicit Debit/Credit fallback when no direction wording appears.
- Confirmation creates or reuses the matching owned account and commits the
  transaction atomically with an initial revision. User edits/corrections append
  immutable, revision-bound `SmsUserFeedbackEventEntity` rows locally and never
  silently become training data.
- Live processing telemetry presents one growing cumulative structured output
  pane, coalesced and fenced by exact operation/attempt/claim, and scrubs
  transient text on completion, cancellation, or stale ownership.
