# TV home, Forest build

A calm home screen for Google TV and Android TV, and a screensaver for your own photos. No ads, no recommendations, and the TV wakes
straight to the last thing you watched. The home screen is the launcher of [cleanyourtv](https://github.com/Gathin23/cleanyourtv) with a
look and a wake-up of its own.

![Home: what has the focus in large type, its picture in the lava lamp, and rows of four tiles below](docs/forest/home.jpg)

## What you get

### Home

- **Rows of four tiles,** as many rows as you like, with your own names. What has the focus stands above them in large type
- **Lava lamp:** soft blobs that rise, sink and melt into each other. Nothing moves while an app is open
- **Inputs as tiles:** your console or player on HDMI 2, with a name, a colour and a sign
- **All other apps** in a row of their own, so nothing gets lost
- **A line of your own** under the clock, if you want one: the same every day, or another one each day
- **Or the dock and the grid** of the original, in the same colours: a theme without `rows`

| Apps | The last game |
|---|---|
| ![The row Watch with the first app in focus](docs/forest/apps.jpg) | ![A game's picture in the lava lamp, with how long ago it was played](docs/forest/game.jpg) |

### Going on

- **The last film and the last game** of a Batocera box beside the TV as tiles: one press starts it and shows its input. The lamp shows its
  picture. The film needs the add-on Fen Light in the box's Kodi. Off, and not in the launcher, until you [set it up](docs/continue.md)

### Waking up

- **Straight to the last input or app.** After standby Android starts Home on top of the input that is just coming back. This launcher
  notices and steps aside before the picture is there
- **HDMI is back in front 0.46 seconds** after the power button, measured on one TV

### Motion

- **Focus, rows and menus move in 120 to 180 ms**
- **Home keeps its tiles** between visits, and comes back to the one you used

### Forest Photos, the screensaver

A second, separate app in [`saver/`](saver), in the look of the photo screensaver of
[kodi-forest-theme](https://github.com/carsoreo/kodi-forest-theme).

![A landscape with the time, the date, the weather, a line of your own and the picture's name](docs/forest/saver.jpg)

- **Your photos** for 30 seconds each, every one once before one comes again, darker from 23:00 to 7:00
- **Below them** the time, the date, the weather, a line of your own, and the photo's title from its file name
- **Against burn-in** the text moves a little every five minutes
- **Works offline:** photos and texts come from a small web server at home and stay on the TV
- **Small:** 180 KB, two photos in memory, no wake locks, any key ends it

Pictures: Home is drawn by the launcher's own code on a computer, the screensaver comes from an Android emulator. Apps, film and game are made up,
their pictures drawn.

## Install the home screen

You need

- a TV or stick with **Android TV or Google TV**. Samsung, LG and Fire TV do not work
- a computer in the same network, with git, Python 3, Java 17 and the Android SDK (platform 34). [Android Studio](https://developer.android.com/studio)
  brings the last two, and the scripts find them there. Elsewhere than in their usual places, `JAVA_HOME` and `ANDROID_HOME` have to name their folders

**On the TV:** Settings > System > About, press OK on "Android TV OS build" seven times, then Developer options > **USB debugging** on, and "Network
debugging" if there is one. The names differ a little from TV to TV. Its address stands in the network settings. [When it does not connect](docs/TROUBLESHOOTING.md#connecting)

**On the computer.** With Google TV read [the next part](#google-tv-the-setup-wizard) before the line with `build-and-install`:

```sh
git clone https://github.com/carsoreo/tv-home-forest.git
cd tv-home-forest
python3 -m venv tools/venv && tools/venv/bin/pip install -r tools/requirements.txt
TV_HOST=192.168.1.30 tools/venv/bin/python -I tools/tv.py --probe   # the TV asks whether it may be debugged: allow it, always
TV_HOST=192.168.1.30 launcher/build-and-install.sh      # builds the launcher, installs it and makes it Home
TV_HOST=192.168.1.30 tools/theme.sh themes/forest-bloom # the rows, the colours and the lava lamp
```

Put your TV's address in place of `192.168.1.30`. On Windows, in PowerShell:

```powershell
git clone https://github.com/carsoreo/tv-home-forest.git; cd tv-home-forest
python -m venv tools\venv; tools\venv\Scripts\python.exe -m pip install -r tools\requirements.txt
$env:TV_HOST = '192.168.1.30'; tools\venv\Scripts\python.exe -I tools\tv.py --probe   # the TV asks whether it may be debugged: allow it, always
powershell -ExecutionPolicy Bypass -File launcher\build-and-install.ps1 -TvHost 192.168.1.30
powershell -ExecutionPolicy Bypass -File tools\theme.ps1 -TvHost 192.168.1.30 themes\forest-bloom
```

Nothing on the TV is uninstalled: the old home screen is only switched off, and switched on again by itself if the new one does not come up.

### Google TV: the setup wizard

On many TVs with Google TV the setup wizard of the first start takes the Home button as soon as the old home screen is off. The install then says "Home
resolves to com.google.android.tungsten.setupwraith" and switches the old one on again; on Google TV 14 the TV may restart over and over instead. So switch
the wizard off first, from the repository's folder:

```sh
echo com.google.android.tungsten.setupwraith > my-tv.txt
TV_HOST=192.168.1.30 tools/disable.sh my-tv.txt
```

```powershell
"com.google.android.tungsten.setupwraith" | Out-File -Encoding ascii my-tv.txt
powershell -ExecutionPolicy Bypass -File tools\disable.ps1 -TvHost 192.168.1.30 my-tv.txt
```

Then `build-and-install` and the theme, as above.

- **Says it "Skipping"?** The TV's Wi-Fi was set up in the wizard and would go with it. On the TV, forget the network, join it again, and repeat
- **On Google's Chromecast and Google TV Streamer** casting from a phone stops working without the wizard: [why, and what helps](docs/TROUBLESHOOTING.md#working-on-the-tv)
- **The TV restarts over and over, or Home opens the wizard:** the old home screen back with
  `TV_HOST=192.168.1.30 tools/venv/bin/python -I tools/tv.py 'pm enable --user 0 com.google.android.apps.tv.launcherx'`
- Keep `my-tv.txt`: it is what brings the wizard back, see [below](#take-it-off-again). Do that before a factory reset

### Your rows

They stand in `themes/forest-bloom/config.json`. Change it, or a copy of the folder, then push it again. How they work:
[Home in rows](themes/README.md#home-in-rows), all other keys: [themes](themes/README.md#keys).

```json
{
  "background_color": "#0F261F",
  "drift_colors": ["#FF616B", "#FAED8F"],
  "lines": ["Tonight|Movie night|Popcorn at eight"],
  "rows": [
    { "name": "Now", "tiles": [
      { "name": "Console", "line": "Games on HDMI 2", "icon": "game", "color": "#FF616B", "input": 2 },
      "live_tv"
    ] },
    { "name": "Watch", "tiles": ["com.google.android.youtube.tv", "org.xbmc.kodi"] },
    { "name": "More", "tiles": ["*"] }
  ]
}
```

## Install the screensaver

1. On a computer that is always on: [`saver/server/today.py`](saver/server/today.py) with a `settings.json` beside it, then
   `python3 today.py serve`. The file's first lines and [the guide](docs/screensaver.md) say what can stand in it. The least is

   ```json
   {"photos": "/home/you/tv-photos"}
   ```

   On Windows: `python today.py serve`, and `"C:/Users/you/tv-photos"` with `/`

2. From the computer with the Android SDK. `adb` is in its folder `platform-tools`, `JAVA_HOME` and `ANDROID_HOME` have to name the
   folders of Java and the SDK, and on Windows it is `.\gradlew.bat`. With Android Studio there:
   `$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'; $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"`. `192.168.1.30` is the TV, `192.168.1.20` the computer of step 1:

   ```sh
   cd saver
   ./gradlew assembleRelease
   adb connect 192.168.1.30
   adb install -r app/build/outputs/apk/release/app-release.apk
   adb shell am start -n com.carsoreo.forestsaver/.SettingsActivity --es address http://192.168.1.20:8095
   adb shell settings put secure screensaver_components com.carsoreo.forestsaver/.PhotoDream
   adb shell settings put secure screensaver_enabled 1
   ```

   "Start now" in the TV's screensaver settings shows it at once.

The address can also be typed on the TV, in its screensaver settings. Some TVs do not let a new app start
by itself. If the screensaver stays black: `adb shell cmd appops set com.carsoreo.forestsaver APP_AUTO_START allow`. A TV that
answers "Unknown operation" has no such lock.

## Take it off again

With `adb`, first `adb connect 192.168.1.30`.

| | |
|---|---|
| The theme | `TV_HOST=192.168.1.30 tools/theme.sh --reset` |
| The home screen | `adb shell pm enable com.google.android.apps.tv.launcherx` brings Google TV's own back (on Android TV: `com.google.android.tvlauncher`), then `adb uninstall com.gathin.tvhome` |
| The setup wizard, or a list from the original project | `TV_HOST=192.168.1.30 tools/restore.sh my-tv.txt com.google.android.apps.tv.launcherx`, before the new home screen is uninstalled |
| The screensaver | `adb uninstall com.carsoreo.forestsaver`, then choose another one in the TV's settings |
| Debugging | Developer options > USB debugging off, once all is done. An open one lets others in the network ask to get in; the apps do not need it |

On Windows: `tools\theme.ps1 -TvHost 192.168.1.30 -Reset` and
`tools\restore.ps1 -TvHost 192.168.1.30 my-tv.txt -Stock com.google.android.apps.tv.launcherx`, each behind `powershell -ExecutionPolicy Bypass -File`.

## What it does not do

- It does not remove ads inside apps such as YouTube
- It does not switch off the TV's advertising and tracking apps by itself. That is part of the original project; the steps and the
  lists for 147 models are in its [README](docs/upstream-readme.md)
- The launcher has no internet access, unless you build it with [the last film and game](docs/continue.md). The screensaver only asks the address you give it
- There is no APK to download: you build both apps yourself

## What differs from the original

This build starts from cleanyourtv of 21 October 2026. The original has grown a lot since; what is new there is not in here.

- Home in rows, with tiles for inputs
- The Forest look: lava lamp, focus ring, typeface, margins, motion
- A line of your own under the clock
- Waking to the last input or app without showing Home
- Tiles that stay loaded between visits
- No blurred glow in the app's colour behind the tiles
- The photo screensaver, as an app of its own

Both launchers have the same package name, so a TV has one or the other.

## Compatibility

| | |
|---|---|
| Used on | One TV with Google TV, Android 12: launcher 3.0.1, screensaver 1.2. 3.0.2 and 3.0.3 were tested on a computer only |
| Should work on | Android TV and Google TV from version 8 on |
| Version | Launcher 3.0.3, screensaver 1.2: [what is new](CHANGELOG.md), [upgrade](docs/upgrade.md) |

## The family

| Project | What it is |
|---|---|
| [batocera-forest](https://github.com/carsoreo/batocera-forest) | Add-ons for a Batocera TV box in the same look |
| [kodi-forest-theme](https://github.com/carsoreo/kodi-forest-theme) | The look for Kodi |
| [batocera-phone-remote](https://github.com/carsoreo/batocera-phone-remote) | A remote for the box on your phone |

None of them is needed. The home screen and the screensaver work on their own; only the tiles for the last film and game ask batocera-phone-remote.

## Credits and licence

The launcher and the lists are by **[Gathin23](https://github.com/Gathin23)** and the contributors of
[cleanyourtv](https://github.com/Gathin23/cleanyourtv), under the [MIT licence](LICENSE), as are the changes here. If you like
it, [buy Gathin23 a coffee](https://buymeacoffee.com/gathint); the Sponsor button leads there too. Typeface, icons and weather: [what is from others](THIRD-PARTY.md).
