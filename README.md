# Quiet Launcher

A minimalist Android home screen: a big clock and the date, up to 7 home apps shown as plain text, an A–Z app list with search, and tools to cut down on distracting apps.

## Features
- **Home:** tap the clock for alarms and the date for your calendar. Phone, Focus, Settings and Camera sit along the bottom.
- **App list:** swipe up (or tap the hint). The keyboard opens for search, and Enter opens the first match. Swipe down or press Back to close it.
- **Long-press any app:** add it to home or remove it, move it up, mark it as distracting, open App info or uninstall it.
- **Distracting apps:** these ask how long you need (1, 5, 10 or 15 min) and show how many times you've opened them today. A notification tells you when the time is up.
- **Focus:** blocks distracting apps for 25 min, 1 h, 2 h or 4 h.
- **Settings:** 12 or 24-hour clock, text size, dark or light theme, your list of distracting apps, today's usage, and set as default home app.

## Get the APK
**Option A: GitHub (no Android Studio needed)**
1. Create a new GitHub repo and upload this folder (or `git push` it).
2. Open the **Actions** tab. The "Build APK" workflow runs on its own (or tap *Run workflow*).
3. When it finishes, download **QuietLauncher-apk** from the run page and unzip it to get `app-release.apk`.

**Option B: Android Studio**
Open this folder, wait for Gradle to sync, then choose *Build > Build APK(s)*, or press Run with your phone plugged in.

## Install
Copy the APK to your phone, open it and allow "install unknown apps". Then open Quiet Launcher and tap **Set as home**.

## Tip: grayscale the whole phone
Android can't let an app turn the whole screen gray. Turn it on yourself in Settings > Digital Wellbeing > Bedtime mode > Grayscale (on Pixel, this is under Accessibility > Color correction).
