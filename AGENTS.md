# Shopping List for LightOS

This repo is a clone of [lightphone/light-sdk](https://github.com/lightphone/light-sdk) (remote `upstream`, SDK 0.4.4). The tool lives only in `tool/` (`com.gauthierhien.shoppinglist`, label "Shopping List"); everything else is the SDK and stays untouched so `git pull upstream main` keeps working. Always pass `-R gauthierhien/shoppinglist-app-lightos` to `gh` (plain `gh` resolves to upstream). Commits use code@hien.design (repo-local git config). The Release and Release Preview workflows are deleted (they need Light's secrets); keep them deleted on upstream merges.

`README.md` (with `screenshots/`) presents the tool and is ours: keep our version on upstream merges.

Naming: "shoppinglist" for everything internal (folder, repo, package, data folder), "Shopping List" for everything the user sees.

Spec: `spec.md` (French). Linear project: "Shopping List App LightOS" (P-GAU-30). Port of the iOS draft `~/Projects/groceries-app`.

Conventions inherited from Countdowns, Trails, Babylog, Subscriptions and To-do: command line only (no Android Studio), emulator AVD `LP3`, phone install with `tool/scripts/upload_tool.py` and the git-excluded `device/` keys, LightOS components first, bar labels in CAPS, no long-press, no swipe actions, no animation, scroll wheel left to the system, plain JVM tests with `kotlin.test`, UI in US English only. Never use the em-dash character.

The repo stays private until submission; making it public and every publishing step need Gauthier's OK.

Sharing (v1.1, spec section 6) goes through the relay in `relay/` (Cloudflare Worker + SQLite Durable Object, Workers Free plan): `cd relay && npm install && npm run check && npm test`. Deploying needs Gauthier's Cloudflare account, logged in by Gauthier himself (`npx wrangler login`); never type credentials.

## Build and test

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17) ANDROID_HOME=$HOME/Library/Android/sdk
./gradlew :tool:testDebugUnitTest :tool:assembleDebug
$ANDROID_HOME/emulator/emulator -avd LP3 -no-audio -no-snapshot-save &
$ANDROID_HOME/platform-tools/adb install -r tool/build/outputs/apk/debug/tool-debug.apk
$ANDROID_HOME/platform-tools/adb shell monkey -p com.gauthierhien.shoppinglist -c android.intent.category.LAUNCHER 1
```

Light Phone III (USB cable, Tool Manager open): `./gradlew :tool:assembleDebug && python3 tool/scripts/upload_tool.py http://lightphone-4422.local:54448 device/auth-key.txt`.

## Gotchas

- `editText` hands text entry to the LightOS keyboard app and only gets the text back on submit, so it cannot drive autocomplete. The add screen uses the SDK's embedded LP3 keyboard (`LightEmbeddedLp3Keyboard` + `TextFieldKeyboardCallback`) instead, see the spike on branch `spike/autocomplete`.
- The SDK build check rejects `LocalContext`, even in a comment.
