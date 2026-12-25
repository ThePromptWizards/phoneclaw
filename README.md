![PhoneClaw. Say what you want done. Your phone does the tapping. A phone shows the app's main screen with its Tap to Speak button.](docs/banner.png)

# PhoneClaw

PhoneClaw is a voice agent that runs on your Android phone. Ask for something out loud, and it writes a short script, reads the screen and taps through your apps to get it done. It can run on free AI models, with no card and no keys to copy.

This is The Prompt Wizards' build of [PhoneClaw by rohanarun](https://github.com/rohanarun/phoneclaw), repaired to work on current phones.

> [!NOTE]
> **Early build.** It works in an Android simulator with stand-ins for the AI services. It has not been confirmed on a physical phone, or with the live AI services, yet.

## How it works

```mermaid
flowchart LR
  A([You speak]) --> B[An AI model<br>writes a script]
  B --> C[The app reads<br>the screen]
  C --> D[It finds<br>the right button]
  D --> E[The app taps it]
  E -- next step --> C
```

The script comes from a model on [OpenRouter](https://openrouter.ai). Signing in from the app sets it to free models, and you can switch to any other model.

Android already knows the name and place of most buttons, so the app uses those first and asks the AI only when a name isn't an exact match. If you add a [Moondream](https://moondream.ai) key, it finds buttons by how they look instead, which helps in games and apps that don't name their buttons. Taps go through Android's accessibility service, so the phone doesn't need root.

## Install

1. **Build the app.** There is no ready-made download yet. You need JDK 17 or 21 and the Android SDK.

   ```sh
   git clone https://github.com/ThePromptWizards/phoneclaw.git
   cd phoneclaw
   ./gradlew assembleDebug
   ```

   Copy `app/build/outputs/apk/debug/app-debug.apk` to your phone and open it. It needs Android 7 or newer.

2. **Turn it on.** PhoneClaw opens Android's Accessibility page. Switch it on there, and allow the microphone. If Android says "Restricted setting", go to **Settings → Apps → PhoneClaw → ⋮ → Allow restricted settings** and try again.

3. **Connect the AI.** Tap **Connect AI (free)**, then **Sign in free with OpenRouter**, and approve it in the browser. The app gets its own key and switches to free models. You can also paste your own keys there.

4. **Tap to Speak.** Start with something harmless, such as "open YouTube".

On Android 10 and older, the app also asks to record the screen each time it opens. Newer versions don't need that.

## Before you rely on it

- **It acts right away.** Nothing asks you to confirm before it runs what the AI wrote.
- **It sends what it sees.** Your commands go to OpenRouter. So do the names of things on the screen when it needs help finding one, and a screenshot when it has to answer a question about the screen. With a Moondream key, screenshots go to Moondream too. Close anything private first.
- **Free models may keep what they're sent.** Some also use it for training. Your OpenRouter [privacy settings](https://openrouter.ai/settings/privacy) control this.
- **Free use has a daily limit.** OpenRouter allows about 50 free requests a day. Each command uses one or more. A scheduled task keeps the script that worked, so it doesn't need a new one each time.
- **Your key stays on the phone** and is left out of backups. You can cancel it at any time in your [OpenRouter keys](https://openrouter.ai/keys).
- **The phone must be on and unlocked.** Scheduled tasks stop if you swipe the app away.
- **Some shortcuts for specific apps can miss.** They use fixed positions measured on a 720×1600 phone.
- **Leave "Let cheatlayer.com run scripts on this phone" off** unless you trust the original author's server with full control of your phone.

## What this build changes

| | Now |
|---|---|
| **Keys** | One tap signs you in and gets a key. You can also paste your own. None are built in. |
| **Models** | The old default was retired in June 2026. Free models, Gemini 3.8 Flash and custom model IDs replace it. |
| **Finding buttons** | It works without Moondream, and the AI is now told that it can open any app and tap anything on the screen. Before, it never was. |
| **Scripts** | A script that can't run goes back to the AI once with the reason, before anything is touched. Each tap finishes before the next step starts. |
| **Taps** | Positions scale to your screen instead of assuming one phone model. |
| **Seeing the screen** | On Android 11 and newer, it takes a fresh screenshot every time it looks. Before, it could act on an outdated picture. |
| **Errors** | It says out loud what went wrong instead of reporting success. |
| **Startup** | It opens quietly. It no longer downloads and runs a remote script, joins a Wi-Fi network, taps the screen or asks for your location. |

## Scripts

PhoneClaw's scripts are JavaScript, which the original project calls ClawScript. These are the main helpers:

| Function | What it does |
|---|---|
| `openApp(name)` | Opens an installed app by its name |
| `magicClicker(description)` | Finds something on the screen, taps it and returns whether it was found |
| `magicScraper(description)` | Answers a question about what is on the screen |
| `speakText(text)` | Reads text aloud |
| `delay(ms)` | Waits |
| `schedule(task, cronExpression)` | Runs a task on a schedule |
| `clearSchedule()` | Removes all scheduled tasks |

```js
openApp("YouTube");
delay(4000);
magicClicker("Search");
delay(1500);
var title = magicScraper("The title of the first result");
speakText("The first result is " + title);
```

## Credits and license

The original app is by [rohanarun](https://github.com/rohanarun/phoneclaw). This version starts from commit [`dcbe50e`](https://github.com/rohanarun/phoneclaw/commit/dcbe50ec010ee02cc3d1b94263ec870ea237bbbd), is maintained separately, and leaves out the original's promotional material and sample account scripts.

PhoneClaw is available under the [MIT License](LICENSE). You can use, change and share it, including commercially, as long as you keep the copyright and license notice. The license file keeps the original's notice word for word and adds The Prompt Wizards' line for the changes made here.
