# StillCent — Rams Counterbalance UX & UI Design Specification

> **Canonical Cross-Platform Blueprint** for `stillcent-android` (Jetpack Compose) and `stillcent-ios` (SwiftUI).

---

## 1. Design Philosophy & First Principles

- **Rams Counterbalance — Swiss Precision Editorial:** Inspired by Dieter Rams / Braun industrial instruments (*"Less, but better"*).
- **Materiality:** Flat warm gallery paper (Light) and machined carbon (Dark), crisp `1px` structural hairlines, disciplined `12–16dp/pt` corner radii, generous breathing room, zero decorative gradients, zero drop shadows, zero fake glassmorphism bloat.
- **Color as Signal Only:** Neutral paper/carbon carries 90% of the interface. Color carries exact semantic meaning:
  - **Signal Vermilion** = Outflow intensity, Needs Review / attention, Amount grounded highlight, destructive actions.
  - **Ledger Green** = Inflow intensity, positive net, Account grounded highlight, healthy / verified states.
  - **Warm Amber** = Direction grounded highlight (`debited` / `credited` / `Sent` / `Spent`).
- **True Cross-Platform Parity with Honest OS Forks:** Same 3 tabs, same tokens, same Cash-Flow Heatmap, same Vertical Timeline, same 4-field Tap-Word Grounded Editor for Review & Edit, same currency-aware onboarding & Settings hierarchy. Differences exist *only* where OS capabilities genuinely differ (Android Notification Access + optional Bank SMS + `llama.cpp` live token stream vs. iOS Shortcuts automation for Apple Pay / App Notifications / optional Bank SMS + Apple Foundation Models stage transitions).
- **Theme Default:** **Follow System** (`Auto`), with an explicit in-app `Auto / Light / Dark` override in Settings.

---

## 2. Shared Design Tokens (Exact Values)

### 2.1 Color Palette

| Token | Paper Light (`Auto` Day / `Light`) | Carbon Dark (`Auto` Night / `Dark`) | Usage |
| :--- | :---: | :---: | :--- |
| `canvas` | `#F4F1EA` | `#121315` | Screen background & timeline time-badge mask |
| `surface` | `#FAF8F4` | `#1B1C1F` | Cards, bottom navigation bar, modal sheets |
| `surfaceRecessed` | `#EAE5DA` | `#24262B` | Empty heatmap cells, segmented control wells, timeline date header bands |
| `inkPrimary` | `#121315` | `#F4F1EA` | Primary text, active filter pills, Counterparty highlight |
| `inkMuted` | `#68635B` | `#9A958B` | Secondary text, captions, inactive icons/labels |
| `rule` | `#DDD7CB` | `#2B2D32` | `1px` card borders and internal list dividers |
| `ruleStrong` | `#C5BEB0` | `#3E4148` | Vertical timeline spine, month dividers, switch outlines |
| `vermilion` | `#DF4926` | `#E85B3A` | Outflow peak, review dot/badge, Amount highlight, destructive button |
| `vermilionSoft` | `rgba(223,73,38,0.12)` | `rgba(232,91,58,0.18)` | Tinted pill/banner backgrounds (Needs Review header, jump highlight, erase fill) |
| `green` | `#1A7A4C` | `#2CA56A` | Inflow peak, positive net, Account highlight, healthy permission/model status |
| `greenSoft` | `rgba(26,122,76,0.12)` | `rgba(44,165,106,0.18)` | Verified / positive pill tint |
| `amber` | `#B4691E` | `#E09B4B` | Direction grounded token highlight |
| `amberSoft` | `rgba(180,105,30,0.14)` | `rgba(224,155,75,0.20)` | Direction badge tint |

### 2.2 Heatmap 4-Step Intensity Scales

| Level | Outflow (Light) | Outflow (Dark) | Inflow (Light) | Inflow (Dark) |
| :---: | :---: | :---: | :---: | :---: |
| `0` (empty) | `#EAE5DA` | `#24262B` | `#EAE5DA` | `#24262B` |
| `1` | `#F2D2C7` | `#3E241E` | `#CFE4D7` | `#1B3327` |
| `2` | `#EBAA95` | `#6B3224` | `#9AC8AD` | `#205239` |
| `3` | `#E47A5A` | `#A8442C` | `#57A37B` | `#257A50` |
| `4` (peak) | `#DF4926` | `#E85B3A` | `#1A7A4C` | `#2CA56A` |

### 2.3 Typography & Layout Rules
- **UI Text:** Native sans (`SF Pro` on iOS, clean system sans on Android).
- **Numeric / Technical Text:** Monospace with **tabular digits** (`fontFeatureSettings = "tnum"` in Compose; `.monospacedDigit()` / `.monospaced()` in SwiftUI) for all amounts, timestamps, dates, account suffixes (`··4821`), source evidence, and live decoded tokens.
- **No Wrapping on Compact Arrow Readouts:** Directional arrows (`↑`, `↓`) and figures (`₹1.5L`, `₹71.9k`) must always stay on a single line (`maxLines = 1` / `.fixedSize()`).
- **Corner Radii:** Cards & sheets `16dp/pt`; inner rows/buttons/inputs `12dp/pt`; chips/pills full capsule or `8dp/pt`; heatmap cells `3dp/pt`.

---

## 3. Information Architecture (3 Tabs — Full Parity)

Both Android and iOS standardize on **3 tabs**:

| Tab | Android / iOS Role | Active Indicator |
| :--- | :--- | :--- |
| **Home** | Cash-Flow Heatmap instrument, contextual readout, single quiet engine strip (when active), Needs Confirmation strip (when `> 0`), Recent / Selected-Day activity or Day-1 Get Started card | Icon + label in `inkPrimary` + `4dp` Vermilion dot underneath |
| **Transactions** | Vertical Chronological Timeline, Search + Direction/Account filters, single deduplicated live processing row, pinned Needs Confirmation queue | Same + Vermilion count badge when `reviewCount > 0` |
| **Settings** | Consumer sections (`GENERAL`, `ACCOUNTS`, `ALERT CAPTURE & SYNC`, `ON-DEVICE AI`, `PRIVACY & DATA`, `ADVANCED` → `Diagnostics & Processing`) + quiet version footer | Same |

---

## 4. Detailed Feature & Interaction Specifications

### 4.1 Home Screen & Cash-Flow Heatmap

1. **Header Bar:**
   - Left: Rams Counterbalance brand mark (`24dp/pt`) + `StillCent` + subtle mono eyebrow `ON-DEVICE · <PRIMARY_CURRENCY>`.
   - Right:
     - **Android:** Compact `Sync` button visible when **Bank SMS is enabled** or a sync is actively running; hidden when Bank SMS is off and idle. Plus `+` Quick Add button.
     - **iOS:** Compact `+ Alert` button (opens Manual Alert Import).
2. **At Most One Operational Strip Above Heatmap (Strict Priority):**
   1. Unconfirmed primary currency banner (localized currency dropdown via `CurrencyFormatter.displayLabelFor`).
   2. Active live engine strip (`Reading alerts on this phone` · `View ›`).
   3. Blocking setup / permission / model card (never duplicated for open review count — open reviews live exclusively in the strip below the heatmap).
   4. Model upgrade banner (if available and not dismissed).
   - When healthy & idle, **zero operational banners appear** above the Heatmap.
3. **Hero + Cash-Flow Heatmap Instrument Card:**
   - **Top Header Row:**
     - Left: Context label — defaults to current month (e.g. `DEC 2026 · THIS MONTH`). When a day tile is selected, changes to `<DAY_HEADING>` (e.g. `SAT 29 NOV`) + inline `Reset` button.
     - Right: 3-way segmented control **`Out` | `In` | `Net`** (**default: `Out`**).
     - Multi-currency rule: StillCent never blends currencies without FX rates. If the user has transactions in `> 1` currency, display a compact currency selector pill (`INR ▾`) alongside the mode switch defaulting to primary currency.
   - **Hero Readout (Full Width Below Top Row):**
     - Large tabular mono headline amount matching the active mode (`Out` = outflow total, `In` = inflow total in green, `Net` = signed net).
     - Single-line breakdown beneath: mode label (`Outflow` / `Inflow` / `Net cash flow`) + inline `↑ <inflow>` (green, non-wrapping) + inline `↓ <outflow>` (vermilion, non-wrapping).
   - **Horizontally Scrollable Heatmap Grid:**
     - **7 rows** (Mon–Sun) with pinned left weekday rail (`M`, `W`, `F`, `S`).
     - **Scroll anchor:** Defaults scrolled all the way to the **right edge (Today)**, scrolling left into prior months. Today's tile has a crisp `1.5dp` inset border in `inkPrimary`.
     - **Clean Month-Column Breaks:** Each month begins on its own column aligned to its true weekday row (empty slots before the 1st of the month stay blank), separated from the preceding month by a straight `1px` vertical hairline (`ruleStrong`) with a breathing gutter and a clickable uppercase mono month header (`SEP ↗`, `OCT ↗`, `NOV ↗`, `DEC ↗`; include year on January crossings e.g. `JAN '26 ↗`).
     - **Intensity Scaling (Percentile Bucketing):** Never use linear max-scaling. Compute thresholds from non-zero daily values in the active currency across the loaded range at **P28 / P58 / P84** → levels `1..4`.
       - `Out` mode: `out1..out4` on daily debits.
       - `In` mode: `in1..in4` on daily credits.
       - `Net` mode: diverging `in1..in4` for `net > 0`, `out1..out4` for `net < 0`, `surfaceRecessed` for no activity, and `surfaceRecessed` with a subtle center ring/dot for non-zero balanced days (`in == out`).
     - **Empty / Day-1 State:** Render a clean trailing 12-week grid of recessed empty cells with Today framed so the instrument looks purposeful even with 0 transactions.
   - **Tap-a-Month → Monthly Statement Sheet:**
     - Tapping any month label opens a modal bottom sheet displaying:
       1. 3-up Cash Flow cards (`Outflow`, `Inflow`, `Net`).
       2. `Top Outflow Counterparties` (ranked horizontal progress bars using real counterparty names — no speculative AI categories). Tapping any counterparty row dismisses the sheet and jumps to `Transactions` pre-filtered by search query.
       3. `By Account` split (entry count, outflow, inflow per account). Tapping any account row dismisses the sheet and jumps to `Transactions` pre-filtered to that account.
       - Empty state copy: `"No outflows in this month"`.
   - **Tap-a-Day → Coupled Activity Feed + Contextual Timeline Jump:**
     - Tapping any day tile locks a `inkPrimary` selection ring onto that tile (tapping again clears selection), updates the Hero Readout to that day (heading `<DAY_HEADING>`, e.g. `SAT 29 NOV`, without an `ENTRIES ·` prefix), and filters the Activity Feed below to that day's transactions.
     - **Activity Feed Header Action (`Timeline ›`):**
       - **No day selected:** Enabled `Timeline ›` → switches to `Transactions` at the top (latest).
       - **Selected day has ≥ 1 entry:** Enabled `Timeline (<d MMM>) ›` → switches to `Transactions`, clears conflicting search/direction/account filters so the day is guaranteed visible, scrolls directly to that date's section header, and highlights that header band with a `vermilionSoft` tint + `3dp` Vermilion left bar.
       - **Selected day has 0 entries:** Disabled & muted (`~35%` opacity, non-clickable) right next to `"No transactions on this day"`.
   - **Day-1 Get Started Card:** When `totalTransactionCount == 0` and no day is selected, replace the passive empty state with an actionable **Get Started** card (`Add Your First Entry`, plus `Manage Alert Capture` when alert capture is not yet active). Disappears once `totalTransactionCount >= 1`.
4. **Compact Needs Confirmation Strip:**
   - Rendered **only when `openReviewCount > 0`**. Single card with Vermilion dot, `"1 transaction to confirm"` / `"<N> transactions to confirm"`, `"Quick check before they're saved"`, and `"Review ›"` action opening the confirmation flow.

---

### 4.2 Transactions Screen — Vertical Chronological Timeline

1. **Ordering (Locked):** **Monotonic Newest-First** — days ordered newest-first (`TODAY` → `YESTERDAY` → older) AND entries within each day ordered newest-first (`18:42` → `08:51`). Scrolling downward always moves continuously backward in time; freshly captured transactions appear at the very top of `TODAY`.
2. **Sticky Top Chrome (Unified Parity):**
   - Header: `Transactions` + eyebrow `CHRONOLOGICAL TIMELINE`, plus Search icon button, manual entry action (`+` → Amount-First **Add Transaction** sheet), and conditional platform sync/import action (`Sync` on Android when **Bank SMS is enabled** or sync is running; `+ Import` on iOS). Expanding Search replaces the header inline with a crisp search bar (`Counterparty, amount, account…`).
   - Horizontal filter strip: Direction pills (`All`, `Out`, `In`) `|` Account pills (`All Accounts`, each owned account e.g. `HDFC ··4821`, plus `Unassigned` if any exist). Active pills use inverted `inkPrimary` fill + `canvas` text.
3. **Pinned Active Sections Above Timeline (Only when non-empty):**
   - **Single Deduplicated Live Processing Row** (see §4.4).
   - **Pinned `NEEDS CONFIRMATION (N)` Card** (`Tap to confirm`) with `vermilionSoft` header band; tapping any item opens the Unified 4-Field Editor in Quick Check mode.
4. **Day-Bounded Vertical Timeline:**
   - **Date Header Band:** Full-width bar on `surfaceRecessed` bordered top & bottom by `rule`: left shows uppercase mono date (`TODAY · THU 04 DEC`, `YESTERDAY · WED 03 DEC`, `SAT 29 NOV`), right shows daily inflow (`+₹...` in green) and outflow (`−₹...` in muted/ink).
   - **Vertical Spine:** A `1px` line (`ruleStrong`) runs vertically through the left rail (`~42dp/pt` from leading edge), **starting cleanly beneath the Date Header and terminating at the day's last transaction** — breaking cleanly across date boundaries (never running through date headers).
   - **Overlapping Time Nodes:** Centered over the vertical rail for each entry is a `canvas`-filled pill bordered by `rule` containing a `6px` semantic dot (`vermilion` for debit, `green` for credit) + tabular mono `HH:MM`.
   - **Entry Row (Right of Rail):** Compact `surface` card bordered by `rule`: Counterparty name + account label (`HDFC ··4821`) on left; signed tabular mono amount on right (`green` for credit, `inkPrimary` for debit).
   - **Empty State:** `"No transactions yet"` — `"Payment alerts appear here automatically once capture is enabled, or tap + to add one."`
5. **Amount-First Quick Add (`Add Transaction`):**
   - Eyebrow: `QUICK ADD`. Centered Hero card with `Outflow (−)` | `Inflow (+)` toggle, auto-focused `34.sp` tabular monospace amount input, and compact currency pill dropdown using localized names (`₹ INR — Indian Rupee`).
   - Details card: **Counterparty**, **Account** chips + inline `+ New Account`, **editable Date & Time row** (`DatePickerDialog` + `TimePicker`), and optional **Note**.
   - Footer helper: `"Saved directly to your local ledger — great for cash or split expenses."` · CTA: `"Save Transaction"`.
6. **Receipt Sheet (Tap any Transaction):**
   - Header: **`Receipt`** + **`Edit`** button (enabled on **BOTH Android and iOS**) + Close button.
   - Body:
     - Hero card (Direction eyebrow, large tabular mono amount, Counterparty).
     - Metadata card (`Account`, `Date & Time`, `Captured via` with quiet `Edited` pill when edited).
     - **Separate Original Alert Card** (retained locally for saved transactions on both platforms):
       - **Android:** Header `ORIGINAL ALERT` (or `ORIGINAL ALERTS (N)` when merged across channels), inner provenance bar, monospace full raw alert body.
       - **iOS:** Header `SOURCE ALERT · LOCAL EVIDENCE`, monospace full forwarded alert body (`InboxAlert.rawBody`), showing `from <sender>` *only* if `sender` is non-empty.
     - Quiet **`Processing & Audit Details ›`** card opening the **Processing Details** sheet (see §4.3.1).
     - **`Delete Transaction`** button (destructive vermilion, with confirmation dialog).

---

### 4.3 Unified 4-Field Tap-Word Editor (Confirm & Edit — Both Platforms)

One reusable UI component powers **both** confirming pending alerts (**`Confirm Transaction`** / **`QUICK CHECK`**) **and** editing saved transactions (**`EDIT TRANSACTION`**) across **both Android and iOS**:

1. **Context Banner:**
   - In **Review / Quick Check mode:** `"Why review: <reason>"`.
   - In **Edit mode:** `"Select a field below and tap words in the alert to update this saved transaction."`
2. **Step 1 — 2×2 Field Selector Switches (`1 · SELECT A DETAIL TO FIX`):**
   - **`Counterparty`** (`inkPrimary` highlight, **multi-word** toggleable)
   - **`Amount`** (`vermilion` highlight, **multi-word** toggleable — e.g. `INR` + `1,450.00` or `Rs.` + `640.00`, sorted by token index and parsed cleanly to exact minor units)
   - **`Direction`** (`amber` highlight, word-grounded — tapping words like `debited` / `Spent` / `Sent` / `credited` / `received` auto-infers Debit/Credit — **plus** an explicit `Debit | Credit` segmented switch shown whenever `Direction` is active so ambiguous or wording-free alerts are always solvable!)
   - **`Account`** (`green` highlight, **multi-word** toggleable — e.g. `HDFC` + `Bank` + `A/c` + `*4821` or `ICICI` + `Card` + `XX9012`, sorted by token index with owned account matching/creation)
   - Hint beneath field grid: `"Editing: <field>"`.
3. **Step 2 — Tap-Word Source Evidence Box (`2 · TAP WORDS IN THE ALERT`):**
   - Source alert rendered as tappable monospace word chips inside a `surface` frame (`ruleStrong` border). Tapping a word assigns it to the currently selected field and highlights it in that field's semantic color (automatically unassigning it from any previous field).
4. **Optional Manual Fallback (Collapsed Disclosure):**
   - Subtle expandable `"Type custom value / Pick saved account"` section beneath the token box for edge cases where a counterparty code is cryptic (e.g. `RAZORPAY*BLRTK` → `Blue Tokai`), the user wants to switch to a different owned account, or no source body is attached. Keeps box-tapping as the effortless 95% default.
5. **Footer Actions:**
   - **Review mode:** `Not a Transaction` (discards safely on-device) + `Confirm & Save` (or `Save as Separate` for possible duplicates).
   - **Edit mode:** `Cancel` + `Save Changes` (commits projection edit & preserves audit revision history).
6. **Review Inbox & Detail Copy (Android):**
   - `ReviewInboxScreen`: `"Needs Confirmation"` / `"ALERTS WAITING FOR YOUR CHECK"`.
   - `ReviewDetailScreen`: `"Confirm Transaction"` / `"QUICK CHECK"`, with quiet **`Processing details ›`** link opening `ProcessingDetailsSheet`.

#### 4.3.1 Processing Details & Audit Inspector Sheet (Android)

Progressive-disclosure modal sheet (`ProcessingDetailsSheet`) reachable quietly from both **`Receipt`** and **`Confirm Transaction`**:
1. **Outcome Summary Card (Always Visible):** Status badge (`Saved`, `Edited`, `Needs Confirmation`, `Manual Entry`), plain-English outcome sentence, linked amount & account summary.
2. **Audit Inspector Card (Single grouped card of 4 collapsed disclosures):**
   - **Decision Trace:** Contract release ID, operation state, persistence gate result, and Direction B–styled `DecisionTraceTimeline`.
   - **Extractor Request & Response:** Model name, runtime profile / token metrics, completion status, request JSON, raw output, and validated selection JSON.
   - **Source Metadata:** Channel, source app/package, sender, retention state, and raw alert body (or privacy-cleared indicator).
   - **Database Record Values:** Transaction ID, exact minor units & currency scale, timestamps, account ID & label.

---

### 4.4 Live Processing Transparency Architecture (Fixing Home/Transactions Redundancy)

Replaces the previous Android redundancy where `TransactionsScreen` could render *both* a generic unsettled Room `"Processing"` card and `SmsPipelineActivityCard` for the exact same SMS, while `HomeScreen` duplicated full telemetry cards and sheets.

1. **Single Root Sheet (`Syncing Alerts` / `LiveEngineInspectorSheet`):**
   - Lifted to the app root (`StillCentRoot` on Android; `AppRootView` on iOS).
   - **Android:** Header **`Syncing Alerts`** / **`ON-DEVICE · PRIVATE`**, progress summary row (`Reading alert X of Y` + thin progress bar), Source Alert card, consumer-friendly 4-stage pipeline (`1 · Prefilter` → `2 · Local Extraction` → `3 · Verification` → `4 · Encrypted Save` with `DONE / LIVE / WAIT` statuses), **expanded-by-default `LIVE OUTPUT`** streaming terminal box (`tok/s` + real-time token delta from `llama.cpp`), and **`Stop Sync`**.
   - **iOS:** Displays forwarded alert text and honest Apple Foundation Models stage transitions (no fake token streaming).
2. **Zero Duplicate Cards:**
   - **Home:** At most **one compact 40dp strip** while work is running (`pulsing vermilion dot` · `Reading alerts on this phone` · `1/3 · Decoding` · `View ›`). Disappears completely when idle.
   - **Transactions:** **One single deduplicated live row** above `Needs Confirmation` (`Processing · <sender>` · `View ›` on Android / `Details ›` on iOS). Any in-flight operation currently represented by live telemetry **must suppress** its corresponding unsettled `sms_processing_operations` DB row so two cards never represent the same SMS.
   - Tapping `View ›` from *either* tab opens the exact same root `LiveEngineInspectorSheet`.

---

### 4.5 Onboarding & Currency-Aware Bank SMS

- **Welcome Copy (`Your finances stay yours`):** 3 crisp Direction B privacy points — *Automatic from your alerts*, *No bank login or account linking*, and *Completely on-device* — explaining what payment alerts mean on each platform.
- **Localized Currency Picker:** Uses `CurrencyFormatter.displayLabelFor(currency)` (e.g., `₹ INR — Indian Rupee`, `$ USD — US Dollar`).
- **Currency-Driven Bank SMS Defaults (Shared Across Android & iOS):**
  - **11 SMS-heavy currencies** (`INR`, `AED`, `SAR`, `ZAR`, `PHP`, `IDR`, `MYR`, `THB`, `VND`, `TRY`, `KRW`) default **Bank SMS** `ON` and display both App Notifications (plus Apple Pay on iOS) and Bank SMS during onboarding.
  - **22 global push/wallet-first currencies** (`USD`, `EUR`, `GBP`, `CAD`, `AUD`, `NZD`, `CHF`, `SEK`, `NOK`, `DKK`, `PLN`, `CZK`, `HUF`, `RON`, `JPY`, `HKD`, `SGD`, `TWD`, `ILS`, `BRL`, `MXN`, `CNY`) default **Bank SMS** `OFF`, hide the Bank SMS card and SMS permission prompts during onboarding, and display a plain, non-clickable note: *"Get bank alerts over SMS too? You can enable Bank SMS anytime in Settings."*
  - **Currency-Aware Notification Copy:** `"Bank & UPI Notifications"` appears only for `INR`; all other currencies use `"Banking & Wallet Notifications"`.

---

### 4.6 Settings Screen & Dedicated Diagnostics (Option A Progressive Disclosure)

Plain `Settings` title (no buzzword subtitles) grouped cleanly into 6 consumer sections + quiet version footer:

1. **`GENERAL`**:
   - Primary currency picker using `CurrencyFormatter.displayLabelFor(currency)`. Steady-state shows no permanent disabled `"Confirmed <CODE>"` button; an inline **`Confirm <CODE>`** button appears **only** when `primaryCurrency != confirmedPrimaryCurrency` (preserving exact confirmation safety). Changing currency later never overrides an explicit user Bank SMS toggle.
   - `Appearance` 3-way segmented control: `Auto` (Follow System) · `Light` · `Dark`.
2. **`ACCOUNTS`**:
   - `Manage Accounts (N)` row with quiet `›` chevron (rename or merge confirmed owned accounts).
3. **`ALERT CAPTURE & SYNC`**:
   - *Android:*
     - `App Notifications` switch + `Allow Notification Access` / `Reconnect Alert Listener` + `Monitored Apps`.
     - Always-visible `Bank SMS Alerts` switch for all currencies (`"Reads bank & card SMS alerts on this phone"` / `"Off — SMS permission not requested"`).
     - `Sync Timing` 3-way segmented control (`Instant` · `Daily` · `Manual`) with configurable `Daily Reminder` time chip when `Daily` is selected.
     - **Streamlined Permissions:** Top-level Settings hides healthy green permission rows and surfaces actionable rows **only** when a required permission or notification channel needs attention. The full permission matrix & sensitive-redaction counter live in `Diagnostics & Processing`.
   - *iOS:* `Automation Setup` navigation link, always-visible `Bank SMS Alerts` switch, `ShortcutsLink` / Open Shortcuts, and `Retry Saved Alerts`.
4. **`ON-DEVICE AI`** (compact consumer card):
   - *Android:* Active selected model (`Qwen3-0.6B Q4_K_M` starter, or upgraded tier such as `Qwen3-1.7B` / `Gemma 4 E2B`), clean status pill (`Ready` / `Downloaded` / `Downloading` / `Not prepared`), plain-English description, and download/upgrade actions when applicable.
   - *iOS:* `Apple Foundation Models` availability status + `Strict span coordinate check` switch.
5. **`PRIVACY & DATA`**:
   - Plain-English storage summary (*"Your transactions and original alerts are encrypted and stored only on this phone. Non-transaction messages are discarded after processing. No cloud sync or tracking."*).
   - **Export & Backup** block (`Export CSV`, `Export JSON`, `Restore JSON Backup`): 100% offline local file export/restore via native document pickers (Android SAF `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`; iOS `fileExporter` / `fileImporter`), excluding raw alert bodies by default, using exact minor-unit decimal formatting, failing closed on corrupt/unsupported backups without mutating existing data, and disabled while active sync or local erase is running.
   - Destructive **`Erase All Local Data`** button (`vermilion` text & border on `vermilionSoft` fill), safely disabled while model/import/backup work runs.
6. **`ADVANCED`**:
   - *Android:* Single navigation row **`Diagnostics & Processing ›`** pushing the dedicated `DiagnosticsScreen` (`settings/diagnostics`, keeping the Settings tab highlighted) containing:
     - `SLM PROCESSING`: `Use GBNF grammar` + `Strict span coordinate check`.
     - `PERMISSIONS & LISTENER HEALTH`: full permission matrix, alert listener status, sensitive redactions counter + `Clear`, `App settings`.
     - `DEVICE HARDWARE`: RAM, GPU, CPU, SoC, Storage, Fits model.
     - `LLAMA ENGINE`: Status, queue depth, active owner, artifact info, `Download` / `Load` / `Unload`.
   - *iOS:* `Local Inbox Diagnostics` counts (`Waiting`, `Needs review`, `Imported`, `Rejected safely`, `Duplicates`).
7. **Quiet Footer:** Centered muted version label `StillCent · v$versionName`.

---

## 5. Implementation Milestones (Completed)

All 5 Rams Counterbalance phases plus `stillcent.alert-pipeline/2` and currency-aware Bank SMS defaults are live across Android and iOS:

- **Phase 1 — Rams Counterbalance Theme & Tokens Foundation**
  - Android: `ui/theme/{Color,Theme,Type,AppTypography}.kt`, `AppearancePreferences` (`Auto / Light / Dark`), `RamsCounterbalanceMark`.
  - iOS: `Shared/Theme/` Rams Counterbalance token system (`Color`, `Typography`, `Surface` modifiers), `Auto / Light / Dark` `@AppStorage` preference, Rams Counterbalance vector mark.
- **Phase 2 — 3-Tab Shell & Root Deduplicated Live Engine Inspector**
  - Android: 3-tab shell (`Home`, `Transactions`, `Settings`), root `LiveEngineInspectorSheet` in `StillCentRoot`, deduplicated live telemetry in `TransactionsViewModel`/`TransactionsScreen`, compact active strip on Home.
  - iOS: 3-tab `MainTabView` with review badge, root processing inspector sheet in `AppRootView`, Home compact active strip + Transactions single live row.
- **Phase 3 — Home & Cash-Flow Heatmap + Monthly Statement Sheet**
  - Android & iOS: Shared-math Cash-Flow Heatmap (`Out | In | Net` defaulting to `Out`, P28/P58/P84 percentile bucketing, multi-currency selector, clean month-column breaks with vertical hairlines, tap-a-day coupling, tap-a-month Monthly Statement Sheet, and Jump-to-Day navigation into Transactions).
- **Phase 4 — Vertical Timeline Ledger & Unified 4-Field Grounded Editor**
  - Android & iOS: Monotonic Newest-First day-bounded Vertical Timeline with overlapping `HH:MM` nodes, unified Search/Direction/Account filter bar, Manual Entry, Verified Ledger Receipt (`SOURCE ALERT · LOCAL EVIDENCE` / `LINKED SOURCES`), and unified 4-field tap-word Grounded Editor (`Counterparty`, `Amount`, `Direction` + fallback switch, `Account`) for Review & Edit.
- **Phase 5 — Settings Redesign, Multi-Channel Capture & Currency-Aware Bank SMS**
  - Android & iOS: 7-group Rams Counterbalance Settings, multi-channel App Notifications + optional Bank SMS (`stillcent.alert-pipeline/2`), 3-mode Alert processing (`Manual | Daily | Instant`), currency-aware Bank SMS smart defaults (11 SMS-heavy vs 22 global currencies), and always-visible Settings Bank SMS toggle.
- **Phase 6 — Consumer UX Overhaul (Option A Progressive Disclosure)**
  - Android: Consumer-first copy across Onboarding (3 privacy points, localized currency labels), Home (conditional `Sync` button, max 1 operational strip, no duplicate review card, Day-1 Get Started card, tappable Monthly Statement filter jumps), `Syncing Alerts` (expanded `LIVE OUTPUT`), Amount-First Quick Add (editable Date & Time), `Receipt` + dedicated `Processing Details` Audit Inspector (`DecisionTraceTimeline` restyled to Direction B), `Confirm Transaction` / `QUICK CHECK`, and streamlined Settings + dedicated `Diagnostics & Processing` screen (`settings/diagnostics`).
