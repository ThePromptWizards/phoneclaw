![PhoneClaw. Say what you want done. Your phone does the tapping. A phone shows the app's main screen with its Tap to Speak button.](docs/banner.png)

# PhoneClaw

PhoneClaw is a voice agent that runs on your Android phone. Ask for something out loud, and it writes a short script, looks at the screen and taps through your apps to get it done.

This is The Prompt Wizards' build of [PhoneClaw by rohanarun](https://github.com/rohanarun/phoneclaw), repaired to work on current phones.

> [!NOTE]
> **Early build.** It works in an Android simulator with stand-ins for the AI services. It has not been confirmed on a physical phone yet.

## How it works

```mermaid
flowchart LR
  A([You speak]) --> B[An AI model<br>writes a script]
  B --> C[The app takes<br>a screenshot]
  C --> D[Moondream finds<br>the button]
  D --> E[The app taps it]
  E -- next step --> C
```

The script comes from a model on [OpenRouter](https://openrouter.ai): Gemini 3.8 Flash by default, or any model you choose. [Moondream](https://moondream.ai) finds things on the screen from a plain description, such as "the blue post button". Taps go through Android's accessibility service, so the phone doesn't need root.

## Install

1. **Build the app.** There is no ready-made download yet. You need JDK 17 or 21 and the Android SDK.

   ```sh
   git clone https://github.com/ThePromptWizards/phoneclaw.git
   cd phoneclaw
   ./gradlew assembleDebug
   ```

   Copy `app/build/outputs/apk/debug/app-debug.apk` to your phone and open it. It needs Android 7 or newer.

2. **Turn it on.** PhoneClaw opens Android's Accessibility page. Switch it on there, and allow the microphone. If Android says "Restricted setting", go to **Settings → Apps → PhoneClaw → ⋮ → Allow restricted settings** and try again.

3. **Add your keys.** Tap **Add API keys** and paste a key from [OpenRouter](https://openrouter.ai/keys) and one from [Moondream](https://moondream.ai).

4. **Tap to Speak.** Start with something harmless, such as "open YouTube".

On Android 10 and older, the app also asks to record the screen each time it opens. Newer versions don't need that.

## Before you rely on it

- **It acts right away.** Nothing asks you to confirm before it runs what the AI wrote.
- **It sends what it sees.** Your commands go to OpenRouter and screenshots go to Moondream, so close anything private first. Your keys stay on the phone and are left out of backups.
- **The phone must be on and unlocked.** Scheduled tasks stop if you swipe the app away.
- **Some shortcuts for specific apps can miss.** They use fixed positions measured on a 720×1600 phone.
- **Leave "Let cheatlayer.com run scripts on this phone" off** unless you trust the original author's server with full control of your phone.

## What this build changes

| | Now |
|---|---|
| **Keys** | You enter your own in the app. None are built in. |
| **Models** | The old default was retired in June 2026. Gemini 3.8 Flash replaces it, with a free option and custom model IDs. |
| **Taps** | Positions scale to your screen instead of assuming one phone model. |
| **Seeing the screen** | On Android 11 and newer, it takes a fresh screenshot every time it looks. Before, it could act on an outdated picture. |
| **Errors** | It says out loud what went wrong instead of reporting success. |
| **Startup** | It opens quietly. It no longer downloads and runs a remote script, joins a Wi-Fi network, taps the screen or asks for your location. |

## Scripts

PhoneClaw's scripts are JavaScript, which the original project calls ClawScript. These are the main helpers:

| Function | What it does |
|---|---|
| `magicClicker(description)` | Finds something on the screen and taps it |
| `magicScraper(description)` | Answers a question about what is on the screen |
| `speakText(text)` | Reads text aloud |
| `delay(ms)` | Waits |
| `schedule(task, cronExpression)` | Runs a task on a schedule |
| `clearSchedule()` | Removes all scheduled tasks |

```js
magicClicker("Search button");
delay(1500);
var title = magicScraper("The title of the first result");
speakText("The first result is " + title);
```

## Credits and license

The original app is by [rohanarun](https://github.com/rohanarun/phoneclaw). This version starts from commit [`dcbe50e`](https://github.com/rohanarun/phoneclaw/commit/dcbe50ec010ee02cc3d1b94263ec870ea237bbbd), is maintained separately, and leaves out the original's promotional material and sample account scripts.

PhoneClaw is available under the [MIT License](LICENSE). You can use, change and share it, including commercially, as long as you keep the copyright and license notice. The license file keeps the original's notice word for word and adds The Prompt Wizards' line for the changes made here.
