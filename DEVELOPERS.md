# Amantran for developers

Amantran is a native Android app written in Kotlin with Jetpack Compose. Everything runs on the
phone: there is no server and no account. For what the app does from the host's side, see the
[README](README.md).

## What you need

- **Android Studio.** It brings the Android SDK and a Java 21 JDK.
- **Node 22.** Only for the build scripts in `scripts/`.
- An Android phone or emulator running Android 8.0 (API 26) or newer.

The scripts find the SDK and JDK in their usual places on Windows, macOS and Linux. Set
`ANDROID_HOME` or `JAVA_HOME` if yours are somewhere else.

## Build and test

```bash
npm install
npm run android:test      # unit tests
npm run android:apk       # debug build  -> apk/amantran-debug.apk
npm run android:release   # signed build -> apk/amantran-v<version>.apk
```

You can also open the `android` folder in Android Studio.

### Running Gradle yourself on Windows

The scripts set three things that Gradle needs on Windows. Set them yourself if you call
`gradlew.bat` directly:

```bash
export JAVA_HOME="C:/Program Files/Android/openjdk/jdk-21.0.8"
export GRADLE_OPTS=-Djava.net.preferIPv4Stack=true
export JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=D:/Amantran/android/.sock
cd android && cmd.exe //d //c ".\\gradlew.bat -q :app:testDebugUnitTest"
```

- `preferIPv4Stack`: some networks time out on IPv6 when Gradle downloads itself.
- `unixdomain.tmpdir`: Java talks to the Gradle daemon through a socket file. A long temp path makes
  that fail with "Unable to establish loopback connection", so the socket goes in a short folder.

## Folders

| Folder | What's in it |
| --- | --- |
| `android/app/src/main/java/com/amantran/app` | The app (see [Code map](#code-map)) |
| `android/app/src/main/assets/fonts` | Card fonts from Google Fonts (Open Font License, `OFL.txt`) |
| `android/app/src/main/assets/indicxlit` | The name-spelling model (ONNX) and its vocabulary |
| `android/app/src/debug` | Helpers that exist only in debug builds (see [Debug builds](#debug-builds)) |
| `android/app/src/test` | Unit tests. They run on the computer, not on a phone. |
| `scripts` | Build, release-key and translation-check scripts |
| `tools/indicxlit` | How the name-spelling model was made, and how to check it ([README](tools/indicxlit/README.md)) |
| `docs` | Older plans and audits, and the README pictures |
| `api`, `public` | An old card-reading server. The app no longer uses it (see [The api folder](#the-api-folder)). |

## Code map

All paths are under `android/app/src/main/java/com/amantran/app`.

| Folder | What's in it |
| --- | --- |
| `ui/AppController.kt` | The one controller for the whole app: the project, the steps, every action. `AmantranApplication` holds it, so the screens and the floating panel share it. |
| `ui/screens` | One file for each step (`CardScreen`, `GuestsScreen`, `NamesScreen`, `LanguagesScreen`, `MessageScreen`, `ReviewScreen`, `SendScreen`), plus `NamePlacer`, `SettingsScreen` and `Guide` (help and the welcome tour). |
| `ui/components` | Shared pieces. `MessageEditing.kt` has the message box, the B / I / S buttons, the selection menu and the WhatsApp-style preview bubble. |
| `logic` | Plain Kotlin with no Android code, so it's easy to unit test. Names, phone numbers, messages, translation, text fitting, imports and the send order. |
| `platform` | Code that needs Android: loading and drawing the card, contacts, WhatsApp, the floating panel, the translator and the name-spelling model. |
| `data` | Saving the project as JSON in the app's private storage. |
| `model` | The data classes (`Models.kt`) and `L10n.kt`, which picks the text for the app's language. |

## How the main parts work

### The card

`CardLoader` turns a photo or one page of a PDF into a bitmap. In `NamePlacer` the host shows where
the name goes. `CardPainter` writes each guest's name on a copy of the card with the bundled
fonts, so cards look the same with no internet. `logic/Fit.kt` shrinks long names, and wraps very
long ones onto two lines.

### Guests and names

- `Phonebook` reads the phone's contacts and marks the ones on WhatsApp. `logic/Import.kt` reads
  pasted lists and `.vcf` and `.csv` files.
- `logic/Phone.kt` checks numbers with libphonenumber.
- `logic/Names.kt` cleans contact names for the card ("Prem College" becomes "Prem").
  `NameChips.kt` adds and removes titles, bhai and ben, and "& Family".
- `logic/NameSpeller.kt` spells names in Hindi and Gujarati letters. It tries these in order:
  1. The host's own spelling for this event.
  2. Spellings the host fixed in earlier events (`NameMemory`, kept in `name_memory.json`).
  3. Amantran's checked word list (`Translit`): titles, relations and common names.
  4. The IndicXlit model.
  5. Spelling rules (`Translit`), only if the model can't run.

  IndicXlit runs on the phone through ONNX Runtime (`platform/IndicXlit.kt`). ONNX Runtime's usage
  reports to Microsoft are turned off in `AndroidManifest.xml`. See
  [tools/indicxlit/README.md](tools/indicxlit/README.md) for where the model comes from.

### Messages

- `logic/Templates.kt` has the ready-made messages in all three languages. Tags like `{name}` and
  `{date}` are filled in for each guest.
- `logic/WaFormat.kt` handles WhatsApp formatting: `*bold*`, `_italic_` and `~strikethrough~`.
- `logic/MessageTranslator.kt` is the translation pipeline. It protects tags, names and times,
  translates, checks the result, and refuses a bad one. The translating itself is done by Google
  ML Kit on the phone (`platform/OnDeviceTranslator.kt`). Each language downloads once.
  [docs/translation-audit.md](docs/translation-audit.md) has the details.

### Sending

- `platform/WhatsApp.kt` opens WhatsApp with an `ACTION_SEND` share: the card as an image, the
  message as its caption, and the guest's chat chosen with the `jid` extra. The host taps Send in
  WhatsApp.
- `logic/SendQueue.kt` decides who is next.
- `platform/NextGuestBubble.kt` is the optional floating panel ("Sent · next guest", Previous,
  Next, Skip). It needs the "Display over other apps" permission.
- `platform/SendTrampolineActivity.kt` is an invisible screen the panel uses to start WhatsApp.
  WhatsApp opens the right chat reliably only when started from a visible screen.

## Rules for changes

- **Never automate WhatsApp.** The app must never read or tap anything inside WhatsApp, and must not
  use an accessibility service. The host always taps Send.
- **Guests' details stay on the phone.** Don't send them anywhere, and never put personal data in
  a URL.
- **Every piece of text comes in three languages.** Use `t("English", "हिन्दी", "ગુજરાતી")`.
- **Keep the message box alive.** In Compose 1.7, a text field that loses focus sends its text once
  more through `onValueChange`. If the box is swapped for a new one (for example with `key(...)`),
  the old box can write the old text back. `MessageScreen.kt` keeps one box, resets its text with
  `remember(edits, lang)`, and treats only a change of words as the host's edit.

## Tests

`npm run android:test` runs every unit test. The main ones:

| Test | What it checks |
| --- | --- |
| `LogicTest` | Name cleaning, phone numbers, imports, tags, name fitting, WhatsApp formatting, saving the project |
| `MessagesTest`, `MessageTranslatorTest`, `TranslationGoldenTest`, `InvitationTranslationTest` | Messages in each language and the translation pipeline |
| `NameSpellerTest` | The order spellings are tried in, and the name memory |
| `ScriptTest` | Hindi and Gujarati names in English letters, and Hindi ↔ Gujarati letters |
| `IndicXlitTest` | Runs the real model and expects the same answers as AI4Bharat's own engine |
| `PhoneFormatsTest`, `WhatsAppNumbersTest` | Numbers saved in many different ways, and matching guests to the numbers WhatsApp lists |

The unit tests use the desktop build of ONNX Runtime, so `IndicXlitTest` runs the real model on the
computer.

## Debug builds

Debug builds have a few extra helpers. Release builds have none of them.

- **Send log.** `SendLog` records each time Amantran asks WhatsApp to open a chat. It goes to logcat
  under the tag `AmantranSend` and to `send-log.txt` in the app's files.
- **Paste Hindi or Gujarati in a test.** `adb` can't type these scripts. Put the text in a file and
  copy it to the clipboard:
  ```bash
  adb push clip.txt /data/local/tmp/clip.txt
  adb shell am broadcast -n com.amantran.app/.debug.CopyText
  ```
- **Translation check.** `python scripts/translation_check.py` translates every message in
  `scripts/translation_corpus.json` through the app's real pipeline on a running emulator or phone,
  checks each result, and writes `scripts/translation_report.json`.

### Emulator tips

- Release builds contain only the ARM translator libraries, so they don't run on an x86_64
  emulator. Use the debug build there.
- In Git Bash, run `export MSYS_NO_PATHCONV=1` first, or `adb` paths like `/sdcard/...` get
  rewritten.

## Releasing

1. Raise `versionCode` and `versionName` in `android/app/build.gradle.kts`, and `version` in
   `package.json`.
2. Build the signed APK:
   ```bash
   npm run android:release
   ```
3. Publish it as a GitHub release:
   ```bash
   gh release create v0.12.0 apk/amantran-v0.12.0.apk --title "Amantran 0.12.0" --notes "..."
   ```

### The release key

The release key signs every release. Make it once:

```bash
node scripts/make-release-key.mjs
```

This creates `android/keystore/amantran-release.jks` and `android/keystore.properties`.
**Never commit them** (git already ignores them), and keep a backup somewhere safe. Android installs
an update over the app only when it's signed with the same key.

## The api folder

`api/` holds Vercel functions from an earlier version that read the card with Claude and spelled
names. The app doesn't call them now: `data/ServerApi.kt` is still in the code but nothing uses it.
`npm run typecheck` checks that they still compile. They read `ANTHROPIC_API_KEY` and `PILOT_CODE`
from the environment; never commit either one.

## Other documents

- [docs/PHASE1.md](docs/PHASE1.md): the first plan for the app. Some of it has changed since (the
  app has seven steps now and no server).
- [docs/translation-audit.md](docs/translation-audit.md): how message translation works and how it
  was checked.
- [tools/indicxlit/README.md](tools/indicxlit/README.md): the name-spelling model, its files and
  their checksums.
