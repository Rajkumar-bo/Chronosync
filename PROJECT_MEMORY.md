# ChronoSync Engineering Notes & Regression Guardrails

Permanent project-level reference to avoid repeating resolved issues in future updates:

## 1. Firestore Database Alignment & Security Rules Deployment
- **Exact DB Match Required**: `firebase.json` (`firestore[0].database`) MUST always match `firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml` (currently `(default)`). A mismatch causes `DeployRules` to deploy rules to the wrong database while the app hits `PERMISSION_DENIED` on live writes.
- **Deploy After Every Schema Change**: Whenever fields are added or modified in `ChronoRepository.kt` (e.g. `permanent`, `durationHours`, `expiresAtMillis`, `completedDate`), update `firestore.rules`, verify with `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`, and immediately deploy the updated rules (`DeployRules`).
- **Backward-Compatible Schedule Retry**: Keep the `PERMISSION_DENIED` core-schema retry in `ChronoRepository.addScheduleItem`, `addScheduleItemsBulk`, and `updateScheduleItem` as defense-in-depth against stale rulesets.

## 2. External AI JSON Paste & Custom Tag Resolution
- **Clipboard Sanitization**: Keep `AiJsonSanitizer` active for all pasted AI JSON so trailing commas, `//` or `/* */` comments, smart quotes, NBSP/zero-width chars, unclosed markdown fences, raw newlines in strings, multi-object pastes, and truncated JSON parse cleanly.
- **Custom Tag Attachment**: `AiActionExecutor` must deduplicate existing custom tags by normalized name, resolve AI tag aliases (e.g. `dstl put` / `dstlput_tag` / `dstl-put`), auto-create unknown custom tags instead of dumping schedules into `College`, and auto-focus the updated tag on the Schedules tab after apply.
- **Large Font Scale UI**: Keep the `Paste` and `Clear` buttons on their own full-width row in `AiProviderSetupSheet.kt` (`maxLines = 1, softWrap = false`) so labels never wrap vertically on narrow screens or large font scales.

## 3. Build & Verification
- Always run offline unit tests (`gradle :app:testDebugUnitTest --tests com.example.AiScheduleBridgeTest`) and generate the debug APK (`gradle :app:assembleDebug`) after code changes.
