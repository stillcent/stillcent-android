---
name: ship-issue
description: >-
  End-to-end swarm workflow for picking up a GitHub issue in the StillCent
  workspace (stillcent-android, stillcent-ios, stillcent-web, or
  stillcent-intelligence), syncing local repos with remote first, implementing
  with usage-limit-aware model and reasoning selection, running local build,
  unit, and Simulator/Emulator verification (with Xcode on macOS or Android
  Studio on Windows), opening a linked PR, and iterating until GitHub Actions CI
  is green. Use whenever the user asks to pick up, ship, implement, or work on a
  GitHub issue (e.g. "/ship-issue #75", "ship stillcent-android#75", or passing
  a GitHub issue URL).
---

# Ship Issue (Usage-Aware Swarm Workflow)

Pick up a GitHub issue, sync local state with remote, coordinate a right-sized
swarm with budget-conscious model and reasoning tiers, verify locally **and on
the iOS Simulator / Android Emulator**, open a PR linked to the issue, and drive
GitHub Actions CI to green.

> **Swarm authorization:** This skill explicitly instructs you to use the
> `swarm` tool (`models`, `title`, `add`, `status`, `model`, `kill`) to execute
> multi-part or cross-module issue work, unless the issue is a tiny single-file
> change where spawning workers would waste more tokens than doing it directly.

## Host Machine Assumptions

Work is typically split across two machines—respect the active platform:

- **macOS (MacBook):** Used for **`stillcent-ios`** and **`stillcent-web`**.
  Assume **Xcode is already running** and iOS Simulators (`xcrun simctl`) are
  available for build, test, and interactive/visual UI verification.
- **Windows (Gaming PC):** Used for **`stillcent-android`**. Assume **Android
  Studio is already running** and an Android Emulator (AVD) + `adb` are
  available for `installDebug`, connected instrumentation tests, and visual UI
  verification. Use `.\gradlew.bat` on Windows PowerShell (`./gradlew` on
  macOS/Linux) and never assume macOS-only absolute paths.

---

## Step 1: Resolve Issue & Sync Local Repository First

1. Identify the target repository (`stillcent/stillcent-android`,
   `stillcent/stillcent-ios`, `stillcent/stillcent-web`, or
   `stillcent/stillcent-intelligence`) and issue number from the user's prompt.
   - If ambiguous, list open issues via
     `gh issue list --repo stillcent/<repo> --state open` and confirm.
2. Fetch the full issue specification:
   ```sh
   gh issue view <number> --repo stillcent/<repo>
   ```
3. **Sync local repository with remote BEFORE starting any work:**
   - Inspect working tree state first (`git status -sb`). **Never** discard,
     reset, or overwrite unrelated uncommitted changes—if dirty changes conflict
     with syncing `main`, stop and ask the user how to handle them.
   - Fetch latest remote refs and fast-forward local `main`:
     ```sh
     git -C <repo> fetch --prune origin
     git -C <repo> checkout main
     git -C <repo> pull --ff-only origin main
     ```
   - Create a fresh short-lived branch from up-to-date `origin/main` matching
     repo conventions (`feat/<slug>`, `fix/<slug>`, `docs/<slug>`,
     `build/<slug>`, `chore/<slug>`):
     ```sh
     git -C <repo> checkout -b <type>/<slug> origin/main
     ```
   - If the issue touches shared contracts, schemas, or golden vectors, also
     pull latest `main` in `stillcent-intelligence` (`git -C stillcent-intelligence fetch --prune origin && git -C stillcent-intelligence pull --ff-only origin main`) when clean.
4. Read the target repo's source-of-truth docs before designing:
   - `<repo>/AGENTS.md` (if present) and `<repo>/.github/pull_request_template.md`
   - For Android emulator specifics: `stillcent-android/docs/testing-and-emulator.md`
   - Any cross-linked companion issue (e.g., matching Android/iOS issue) so
     schemas, file formats, and UX semantics stay consistent across platforms.

---

## Step 2: Plan Scope & Model Budget (Usage-Limit Discipline)

Before calling `swarm(action="add")`, call `swarm(action="models")` to inspect
currently available models and reasoning levels.

### Model & Reasoning Selection Policy

Match every worker's model and reasoning effort to the **minimum tier that
reliably solves its slice**—never default the whole swarm to the heaviest model:

| Task Type | Target Model / Reasoning Tier | Examples |
| :--- | :--- | :--- |
| **Light / Mechanical** | Cheapest fast / Low-to-Medium reasoning model from `swarm(action="models")` | Codebase file search, docs/MDX pages, unit tests & synthetic fixtures, `swift-format`/lint fixes, PR body drafting, CI log inspection |
| **Standard Implementation** | Mid-tier / Medium reasoning model | Bounded feature code (UI screens, ViewModels, DAOs, SwiftData queries, export/import serializers, Settings toggles) |
| **Hard / High-Risk** | Strong / High reasoning model (avoid XHigh unless truly blocked) | Complex multi-module architecture, Room/SwiftData schema migrations, concurrency/encryption invariants, stubborn build/CI root-cause bugs, final adversarial review on sensitive PRs |

### Swarm Sizing & Quota Hygiene

- **Tiny issue (1–2 files, e.g., a single docs page or minor fix):** Skip
  spawning a swarm and implement directly as the coordinator.
- **Focused single-repo feature (typical issue):** Spawn **1–2 workers**
  (e.g., `implementer` on a mid-tier model + `verifier` on a light model for
  tests/lint/simulator verification), not 5 overlapping workers.
- **Two workers editing the same repo simultaneously:** Give the second editor
  `workspace: "share"` (or partition work strictly sequentially / by disjoint
  modules) so edits never collide.
- **Reuse before respawning:** Keep finished workers `waiting` until CI is green
  so you can `@mention` them for review/CI fixes instead of spawning cold
  workers.
- **Quota/capacity fallback:** If any worker hits quota or rate limits, switch
  it via `swarm(action="model", name="...", model="...")` rather than killing
  and re-adding it.
- **Cleanup:** Once work is committed, verified, and CI is green, `kill` workers
  cleanly so no shared workspaces linger.

---

## Step 3: Implementation Rules

1. Set a concise swarm title (`swarm(action="title", title="<repo> #<n>: <short title>")`).
2. Never commit or push directly to `main`.
3. Never edit Release Please files (`version.txt`, `CHANGELOG.md`,
   `Config/Version.xcconfig`, `.release-please-manifest.json`) in feature/fix
   PRs.
4. Include these invariants in every worker brief:
   - **100% synthetic data only** in all tests, fixtures, and simulator/emulator
     runs (zero real alerts, phone numbers, account IDs, or personal paths).
   - **Zero financial/private logging** (never log raw alerts, amounts,
     counterparties, or exported payloads).
   - **Exact 64-bit integer minor-unit math** (no floating-point money math).
   - **iOS network ban:** Zero `URLSession`, `Network`, `CloudKit`, or remote
     SPM packages in `StillCent/`.
   - **Windows LF contract assets (Android):** Keep LF line endings intact under
     `pipeline/src/main/assets/sms_processing/` (see `docs/testing-and-emulator.md`).

---

## Step 4: Local Build, Test & Simulator / Emulator Verification (Before Pushing)

Run **both** automated build/test gates **and** live Simulator/Emulator
verification before opening the PR. Keep all screenshots, dumps, and test
artifacts in the scratch directory—**never commit them to git**.

### `stillcent-ios` (MacBook — Xcode running)

1. **Automated gates:**
   ```sh
   scripts/format.sh --lint
   CONFIGURATION=Release scripts/build.sh
   scripts/test.sh
   ```
   *(Also run `python ../stillcent-intelligence/scripts/sync_native_assets.py --check --target ios` if contract assets changed.)*
2. **iOS Simulator verification (required for app/UI/persistence changes):**
   - Inspect available/booted simulators (`xcrun simctl list devices available`),
     reuse the booted simulator (or boot an available iPhone simulator).
   - Build for simulator, install, and launch `com.stillcent` via `xcrun simctl`.
   - Exercise the new/changed flow end-to-end using 100% synthetic data.
   - For UI changes, capture and visually inspect screenshots (`xcrun simctl io booted screenshot <scratch-path>`) in both **Paper Light** and **Carbon Dark** (and check Dynamic Type / VoiceOver labels per PR template).

### `stillcent-android` (Windows Gaming PC — Android Studio running)

1. **Automated gates** (use `.\gradlew.bat` on Windows PowerShell, `./gradlew` on macOS/Linux):
   ```powershell
   .\gradlew.bat testDebugUnitTest --no-daemon --stacktrace
   .\gradlew.bat compileDebugAndroidTestKotlin assembleDebugAndroidTest --no-daemon --stacktrace
   .\gradlew.bat lintDebug --no-daemon --stacktrace
   .\gradlew.bat :app:assembleDebug --no-daemon --stacktrace
   ```
2. **Android Emulator verification (required for app/UI/persistence changes):**
   - Verify a running emulator via `adb devices` (Android Studio is running; if
     no AVD is booted yet, check available AVDs or ask/launch one cleanly).
   - Build, install, and launch `com.stillcent.debug`:
     ```powershell
     .\gradlew.bat installDebug --no-daemon
     adb shell am force-stop com.stillcent.debug
     adb shell am start -n com.stillcent.debug/com.stillcent.MainActivity
     ```
   - Run relevant connected instrumentation tests for affected modules (e.g.,
     `.\gradlew.bat :app:connectedDebugAndroidTest --no-daemon` or targeted
     `--tests` / `-Pandroid.testInstrumentationRunnerArguments.class=...`).
   - Exercise the changed UI/flow end-to-end on the emulator with 100% synthetic
     data, and capture/inspect screenshots (`adb exec-out screencap -p > <scratch-path>`)
     or UI hierarchy (`uiautomator dump`) in both **Paper Light** and **Carbon
     Dark**. Check `adb logcat -d -s StillCent:D AndroidRuntime:E` for crashes or
     leaked financial strings.

### `stillcent-web` (MacBook)

```sh
ASTRO_TELEMETRY_DISABLED=1 npx astro sync
npx tsc --noEmit
ASTRO_TELEMETRY_DISABLED=1 npm run build
```
*(For new/modified pages or interactive components, verify rendered output cleanly before pushing.)*

---

## Step 5: Open PR & Drive GitHub Actions CI to Green

1. Commit cleanly with focused commit(s) and push the branch to `origin`:
   ```sh
   git -C <repo> push -u origin <branch>
   ```
2. Open the pull request with `gh pr create`:
   - **Title:** Valid Conventional Commit title (`feat:`, `fix:`, `docs:`,
     `build:`, `refactor:`, `chore:`) matching what squash-merge should record
     on `main`.
   - **Body:** Follow `<repo>/.github/pull_request_template.md`, include
     `Closes #<number>`, and clearly separate **Unit/Build results**,
     **Simulator/Emulator verification results**, and any remaining
     **physical-device checks**.
3. Watch GitHub Actions checks until every required check completes:
   ```sh
   gh pr checks <pr-number> --repo stillcent/<repo> --watch
   ```
   *(If long-running, let it run as a background task or use a scheduled check—never busy-poll in a loop.)*
4. **If any CI check fails:**
   - Fetch failed run logs:
     `gh run view <run-id> --repo stillcent/<repo> --log-failed`
   - Fix the root cause (reuse the existing `waiting` worker if applicable),
     re-run affected local gates + simulator/emulator check if runtime behavior
     changed, push the fix commit, and re-watch `gh pr checks` until **every
     required check is green**.
5. Do **not** merge the PR unless the user explicitly asked to merge it.

---

## Step 6: Concise Handoff Report

When CI is green, stop active workers (`swarm(action="kill", ...)`) and report:
- **PR URL** and linked **Issue (`Closes #<n>`)**
- **CI status** (every required check green)
- **Verification summary** (unit/build gates + Simulator/Emulator checks clearly separated)
- **Swarm / model usage** summary (which worker roles ran on which models)
- Any physical-device or manual checks left for the user (if applicable)
