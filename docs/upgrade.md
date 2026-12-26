# Upgrade

Get the new version (`git pull`) and do the install steps of the [README](../README.md#install-the-home-screen) again. Both apps install over the old
version and keep their settings and your theme.

- **Build them on the same computer.** They carry its debug key. With another key Android refuses, and the old app has to be uninstalled first
- **Say your options again:** `CONTINUE_CARDS=1`, `INPUT_KEY_SERVICE=1` and `HOME_KEY_SERVICE=1` before `build-and-install.sh`; `-ContinueCards`,
  `-InputKeyService` and `-HomeKeyService` after `build-and-install.ps1`
- **From the original project's launcher:** it has the same package name and a higher version number, so Android does not install this one over it. Give
  Home back first, then take it off, then install: `adb shell pm enable com.google.android.apps.tv.launcherx` (on Android TV:
  `com.google.android.tvlauncher`), `adb uninstall com.gathin.tvhome`. Your dock, hidden apps and names go into a theme's
  [`config.json`](../themes/README.md#keys)
- **After uninstalling the launcher** the last film and game need a new code: on the box `phone_remote forget "TV home screen"`, then
  [all three steps](continue.md#setting-it-up)

What is new: [CHANGELOG](../CHANGELOG.md)
