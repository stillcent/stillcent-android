# Testing & Emulator Guide

All automated tests, scripts, and manual fixtures in StillCent Android
must be **100% synthetic**. Never commit or log real SMS bodies, phone numbers,
bank account identifiers, or personal filesystem paths.

## Evidence Discipline

Keep verification claims strictly separated:

- **JVM unit tests** verify pure logic, Robolectric/Room schemas, migrations,
  contracts, coordinators, and ViewModels. They do not prove Android JNI/SQLCipher
  or UI behavior.
- **Emulator instrumentation / manual runs** verify Android runtime integration,
  SQLCipher reopen, Compose semantics, and WorkManager behavior on an AVD. They
  are **not** physical-device evidence.
- **Physical-device runs** are required for final hardware performance, thermal,
  battery, memory/LMK, and end-to-end model quality validation.

## Test Suite Layout

| Module | Unit Tests (`src/test`) | Instrumented Tests (`src/androidTest`) |
| :--- | :--- | :--- |
| `:app` | ViewModels (`Onboarding`, `Review`, `Transactions`, `Settings`, `SettingsBackupViewModelTest`), `AlertPipelineV2VerificationTest`, Home/Setup card presentation & multi-currency heatmap, manual entry & grounded editor, manual sync state & privacy scrubbing, model upgrade policy, local erase boundary & recovery, flow coordination | Compose tests (`DirectionBThemeComposeTest`, `Phase2ShellAndInspectorComposeTest`, `HomeHeatmapComposeTest`, `Phase4TimelineAndEditorComposeTest`, `EvidenceSelectionComposeTest`, `ReviewAndHomeUpgradeComposeUiTest`, `SettingsScreenComposeUiTest`, `SmsProcessingComposeUiTest`), `NonThinkingModelAndroidTest` |
| `:pipeline` | `SmsContractAssets` & `CurrencyProfileRegistry`, `SmsPrefilter` (75 golden vectors, `stillcent.alert-prefilter/2`), `StructuralSmsAnalyzer`, `SmsExtractorValidator`, `DefaultSmsProcessingCoordinator`, `PipelineService`, `SmsWorkSchedulerImpl`, `SmsParserWorkerPolicy`, `AlertSourcePreferences`, automatic processing modes & notifications | `PackagedSmsContractTest` (verifies packaged APK LF assets and SHA-256 digests), `SmsPrefilterAndroidTest` |
| `:notifications` | `FinancialNotificationListenerServiceTest` (channel filtering, monitored apps, payload extraction, update debouncing) | — |
| `:inference` | `LlamaEngine`, `DirectCandidateSelector` + `NonThinkingOutputGuard`, `SlmRuntimeCoordinator`, `ModelDownloader`, `ParallelRangeDownloader` | `ModelDownloaderAndroidFilesystemTest` |
| `:data` | Room migrations (`v1 -> v10`), `CurrencyScaleRegistryTest`, `LedgerExportAndBackupCodecTest`, `LedgerBackupRepositoryTest`, `CrossSourceMergerAndTombstoneTest`, `TransactionDao`, `AccountDao`, `AccountRepository`, `TransactionRepository`, `ProcessingConfigurationRepository`, `GroundedAccountResolver`, `SmsReviewGrounding`, `SmsReviewRepository`, `SmsAutomaticPersistence`, `SmsIngestionRepository`, `SmsSourceIdentity`, `SmsDatabaseKeyProvider` | `SmsProcessingRecoveryDeviceTest` (encrypted SQLCipher reopen, atomic persistence, tombstones, recovery) |
| `:sms` | `SmsReader`, `SmsRepository`, `SmsReceiver` | — |
| `:hardware` | `DeviceCapabilities`, `SlmSelector` | — |

## Local Verification Commands

Run from the repository root (`.\gradlew.bat` on Windows PowerShell,
`./gradlew` on Linux/macOS):

```powershell
# 1. All debug unit tests (all 7 modules)
.\gradlew.bat testDebugUnitTest --no-daemon --stacktrace

# 2. Verify every androidTest source compiles and packages into test APKs
.\gradlew.bat compileDebugAndroidTestKotlin assembleDebugAndroidTest --no-daemon --stacktrace

# 3. Android lint
.\gradlew.bat lintDebug --no-daemon --stacktrace

# 4. Build debug APK (com.stillcent.debug)
.\gradlew.bat :app:assembleDebug --no-daemon --stacktrace
```

Targeted module examples:

```powershell
.\gradlew.bat :pipeline:testDebugUnitTest --tests "com.stillcent.pipeline.sms.SmsPrefilterTest" --no-daemon
.\gradlew.bat :data:testDebugUnitTest --tests "com.stillcent.data.db.AppDatabaseMigrationTest" --no-daemon
```

### Windows Line-Ending Verification

`SmsContractAssets` validates exact SHA-256 digests over LF-encoded assets in
`pipeline/src/main/assets/sms_processing/`. `.gitattributes` pins those paths to
`eol=lf`. If `SmsContractAssetsTest` fails on Windows after a checkout, refresh
the working tree line endings (`git add --renormalize` is not needed; use
`git checkout -- pipeline/src/main/assets/sms_processing pipeline/src/test/resources`).

## Connected Emulator / Device Verification

### Install & Launch Debug Build

```powershell
# Build and install com.stillcent.debug
.\gradlew.bat installDebug --no-daemon

# Restart the app cleanly
adb shell am force-stop com.stillcent.debug
adb shell am start -n com.stillcent.debug/com.stillcent.MainActivity
```

### Run Connected Instrumentation Suites

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest :data:connectedDebugAndroidTest :pipeline:connectedDebugAndroidTest :inference:connectedDebugAndroidTest --no-daemon
```

### Synthetic SMS Injection on an Emulator

1. **Single synthetic incoming SMS (real-time broadcast path)**:

   ```powershell
   adb emu sms send "SYNTHBANK" "INR 245.00 debited from A/c XX4321 at DEMO CAFE"
   adb emu sms send "SYNTHOTP" "Your OTP is 482910. Do not share with anyone."
   ```

2. **Bulk synthetic inbox seed (`inject_sms.py`)**:

   > [!WARNING]
   > `inject_sms.py` **clears the emulator SMS inbox** before inserting messages.
   > Never run it on a device or AVD with messages you need to keep.

   ```powershell
   python inject_sms.py --dataset /path/to/stillcent-intelligence/DATA/extraction_ds.jsonl
   ```

   Without `--dataset`, the script looks for a sibling
   `../stillcent-intelligence/DATA/extraction_ds.jsonl` checkout.

### Local Export & Backup Verification (Manual Emulator Check)

1. Open **Settings → PRIVACY & DATA → Export & Backup** in both **Paper Light**
   and **Carbon Dark** themes and verify `Export CSV`, `Export JSON`, and
   `Restore JSON Backup` render cleanly and disable while sync is active.
2. Export a `.csv` via SAF (`ACTION_CREATE_DOCUMENT`) with synthetic
   multi-currency transactions and verify RFC 4180 escaping, exact minor-unit
   decimals, and absence of raw alert bodies.
3. Export a `.json` backup (`stillcent.ledger-backup/1`,
   `includes_raw_alerts: false`), restore it on a clean DB (and re-restore to
   confirm idempotent duplicate skipping), and verify corrupt or
   unsupported-version JSON files fail closed without altering existing Room
   rows.

### Useful `adb` Debugging Commands

```powershell
# Dump UI hierarchy for accessibility / bounds inspection
adb shell uiautomator dump /sdcard/window_dump.xml
adb pull /sdcard/window_dump.xml .\window_dump.xml

# Inspect app-private downloaded GGUF models
adb shell run-as com.stillcent.debug ls -la files/models/

# Inspect recent logs (remember: never share logs containing private data)
adb logcat -d -s StillCent:D AndroidRuntime:E
```
