![PhoneClaw. Say what you want done. Your phone does the tapping. A phone shows the app's main screen with its Tap to Speak button.](docs/banner.png)

# PhoneClaw

PhoneClaw is a voice agent that runs on your Android phone. Say or type what you want. Everyday things, such as opening an app or setting a timer, happen at once, with no AI and no sign-in. For bigger jobs, it writes a short script, reads the screen and taps through your apps. It can run on free AI models, with no card and no keys to copy.

This is The Prompt Wizards' build of [PhoneClaw by rohanarun](https://github.com/rohanarun/phoneclaw), repaired to work on current phones.

> [!NOTE]
> **Early build.** It works in an Android simulator with stand-ins for the AI services. It has not been confirmed on a physical phone, or with the live AI services, yet.

## How it works

```mermaid
flowchart LR
  A([You speak or type]) --> S{Everyday<br>command?}
  S -- yes --> P[The phone does<br>it at once]
  S -- no --> B[An AI model<br>writes a script]
  B --> C[The app reads<br>the screen]
  C --> D[It finds<br>the right button]
  D --> E[The app taps it]
  E -- next step --> C
```

The script comes from a model on [OpenRouter](https://openrouter.ai). Signing in from the app sets it to free models, and you can switch to any other model.

Android already knows the name and place of most buttons, so the app uses those first and asks the AI only when a name isn't an exact match. If you add a [Moondream](https://moondream.ai) key, it finds buttons by how they look instead, which helps in games and apps that don't name their buttons. Taps go through Android's accessibility service, so the phone doesn't need root.

### What works without the AI

| Say | Examples |
|---|---|
| **Open things** | "open YouTube", "open Wi-Fi settings" |
| **Time** | "set a timer for 5 minutes", "wake me up at 6:45", "what time is it" |
| **Phone** | "flashlight on", "volume 30 percent", "set brightness to 40%", "how much battery do I have left" |
| **Music** | "pause", "next song", "play jazz on Spotify" |
| **Find things** | "search YouTube for piano music", "directions to the airport", "find coffee near me" |
| **Calls** | "call 555 0100" opens the dialer with the number filled in |
| **Repeat** | "open YouTube every day at 8:30 am", "every 10 minutes check the battery" |
| **Buttons** | "go home", "go back", "lock my phone", "take a screenshot". All but "go home" need screen control (step 4 below). |

Android doesn't let apps switch Bluetooth, airplane mode or (since Android 10) Wi-Fi. For those, PhoneClaw opens the switch and you tap it.

## Install

1. **Build the app.** There is no ready-made download yet. You need JDK 17 or 21 and the Android SDK.

   ```sh
   git clone https://github.com/ThePromptWizards/phoneclaw.git
   cd phoneclaw
   ./gradlew assembleDebug
   ```

   Copy `app/build/outputs/apk/debug/app-debug.apk` to your phone and open it. It needs Android 7 or newer.

2. **Open it.** Allow the microphone, or type your commands instead. Everyday commands work from here on. Start with something harmless, such as "open YouTube".

3. **Connect the free AI.** A card at the top of the app shows one step at a time. Tap **Connect AI (free)** and approve it in the browser. The app gets its own key and switches to free models. To paste your own keys instead, use the **Connect AI (free)** button under the command box.

4. **Turn on screen control.** The card then opens Android's Accessibility page. Find PhoneClaw and switch it on. If Android says "Restricted setting", go back to PhoneClaw. The card now shows how to allow it.

On Android 10 and older, the app also asks to record the screen each time it opens. Newer versions don't need that.

## Before you rely on it

- **It acts right away.** Nothing asks you to confirm before it runs what the AI wrote. Its own functions for calls, texts and emails stop just before sending, but the AI can also tap Send inside another app.
- **It sends what it sees.** Everyday commands don't go to the AI. All others go to OpenRouter. So do the names of things on the screen when it needs help finding one, and a screenshot when it has to answer a question about the screen. With a Moondream key, screenshots go to Moondream too. Close anything private first.
- **Free models may keep what they're sent.** Some also use it for training. Your OpenRouter [privacy settings](https://openrouter.ai/settings/privacy) control this.
- **Free use has a daily limit.** OpenRouter allows about 50 free requests a day. Each command uses one or more. A scheduled task keeps the script that worked, so it doesn't need a new one each time.
- **Your key stays on the phone** and is left out of backups. You can cancel it at any time in your [OpenRouter keys](https://openrouter.ai/keys).
- **The phone must be on and unlocked.** Scheduled tasks stop if you swipe the app away.
- **Some shortcuts for specific apps can miss.** They use fixed positions measured on a 720×1600 phone.
- **Leave "Let cheatlayer.com run scripts on this phone" off** unless you trust the original author's server with full control of your phone.

## What this build changes

| | Now |
|---|---|
| **Everyday commands** | Opening apps, timers, alarms, the flashlight and many more work with no AI and no sign-in. You can type instead of speaking. |
| **Actions** | Swipes, long presses, waiting for something to appear, typing, Enter, timers and calendar entries really happen. Before, many only said they did. Functions that did nothing are gone. |
| **Setup** | One card shows the next step. Before, the app threw you into Android's settings when you opened it. |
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
| `typeText(text)` | Types into the open text box |
| `waitForElement(text, seconds)` | Waits until a text is on the screen and returns whether it came |
| `scrollUntilFound(text)` | Scrolls down to a text and returns whether it was found |
| `openWebsite(address)` | Opens a web page, or the app it belongs to |
| `magicScraper(description)` | Answers a question about what is on the screen |
| `speakText(text)` | Reads text aloud |
| `delay(ms)` | Waits |
| `schedule(task, when)` | Repeats a task. `"0 */10 * * *"` is every 10 minutes and `"0 30 8 * *"` is every day at 8:30 |
| `clearSchedule()` | Removes all scheduled tasks |

```js
openWebsite("https://www.youtube.com/results?search_query=piano+music");
delay(4000);
var title = magicScraper("The title of the first result");
speakText("The first result is " + title);
```

## Credits and license

The original app is by [rohanarun](https://github.com/rohanarun/phoneclaw). This version starts from commit [`dcbe50e`](https://github.com/rohanarun/phoneclaw/commit/dcbe50ec010ee02cc3d1b94263ec870ea237bbbd), is maintained separately, and leaves out the original's promotional material and sample account scripts.

PhoneClaw is available under the [MIT License](LICENSE). You can use, change and share it, including commercially, as long as you keep the copyright and license notice. The license file keeps the original's notice word for word and adds The Prompt Wizards' line for the changes made here.
