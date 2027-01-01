<div align="center">

<img src="docs/assets/logo.svg" width="76" alt="">

# Turk Cinema

**Turkish series for Android TV, TV boxes and tablets**

[Русский](README.md) · English

[![Android TV APK](https://github.com/IvanShift/TurkCinema/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/IvanShift/TurkCinema/actions/workflows/android.yml)
[![Documentation](https://github.com/IvanShift/TurkCinema/actions/workflows/pages.yml/badge.svg?branch=main)](https://ivanshift.github.io/TurkCinema/en/)
[![Release](https://img.shields.io/github/v/release/IvanShift/TurkCinema?color=087962)](https://github.com/IvanShift/TurkCinema/releases/latest)
![Android 9+](https://img.shields.io/badge/Android-9%2B-087962)

**[Download APK](https://github.com/IvanShift/TurkCinema/releases/latest)** · **[User guide](https://ivanshift.github.io/TurkCinema/en/)** · [Controls](https://ivanshift.github.io/TurkCinema/en/controls/) · [Troubleshooting](https://ivanshift.github.io/TurkCinema/en/troubleshooting/)

</div>

Turk Cinema brings **TurokTV, RuTurkSerial, TurSerial and TurkishTV** into one catalogue. Search across four sites, select an available audio version and quality, and resume the last episode from your remote. The interface supports Russian and English. Sites supply titles, descriptions and audio.

![Turk Cinema home screen on an Android tablet](docs/assets/en-home.png)

## Install

1. Open the [latest release](https://github.com/IvanShift/TurkCinema/releases/latest). Download `TurkCinema-<version>.apk` under **Assets**.
2. Open the APK on Android 9 or later and confirm installation. If Android asks, allow installs from the app you used to open the file.
3. Open Turk Cinema. Choose **Настройки → Вид и управление → Язык → English** to switch from Russian. Use the arrows to move, **OK** to select and **Back** to return. On touch devices, tap the on-screen controls.

Install [updates](https://ivanshift.github.io/TurkCinema/en/updates/) from the app. Keep the old installation in place to preserve your history and favorites.

## Features

| Feature | How it works |
| --- | --- |
| [Catalogue and search](https://ivanshift.github.io/TurkCinema/en/search/) | Filter by site, genre and year. Matching shows share a poster with a site count. |
| [Favorites](https://ivanshift.github.io/TurkCinema/en/favorites/) | Save all known matches with the heart. New matches join automatically. Exclude sites under **More → Sites in favorites**. |
| [Continue watching](https://ivanshift.github.io/TurkCinema/en/history/) | Large cards with the time left resume a bookmark or start the next confirmed episode. Hold OK for more actions. |
| [Players](https://ivanshift.github.io/TurkCinema/en/players/) | Media3, embedded WebView and compatible installed apps. Quality, seeking and autoplay depend on the stream and player. |
| [Skip intro](https://ivanshift.github.io/TurkCinema/en/intro/) | Mark the end of the intro in Media3. Skip it on demand or automatically in later episodes. |
| [Simple mode](https://ivanshift.github.io/TurkCinema/en/home/) | Larger text, stronger focus contrast and the main settings in the first section. |
| [Performance](https://ivanshift.github.io/TurkCinema/en/home/) | Let Auto choose based on memory or select Standard or Lightweight. Video quality stays the same. |
| [New episodes](https://ivanshift.github.io/TurkCinema/en/alerts/) | The app counts the new episodes of your favorites. Turn on notifications to see them on the Android TV home screen too, in the Play Next row. |

| Show details | Sites in favorites |
| --- | --- |
| ![Episodes](docs/assets/en-episodes.jpg) | ![Site selection](docs/assets/en-favorites.jpg) |

## Data and support

History, favorites and preferences stay on the device. Use [backup and restore](https://ivanshift.github.io/TurkCinema/en/backup/) to move them. The app contacts third-party providers, does not host videos and is independent of the listed sites. Only watch content you are authorized to access.

If an episode fails, try **Settings → Sites and network → Diagnostics**. When [reporting an issue](https://github.com/IvanShift/TurkCinema/issues/new), include the app version, device, Android version, provider, title, season, episode and steps to reproduce. Keep personal information and backups private.

## Development

Use JDK 17 and Android SDK 37. Run `./gradlew assembleDebug` or `.\gradlew.bat assembleDebug` in PowerShell from the repository root.

[Build and architecture](https://ivanshift.github.io/TurkCinema/en/development/) · [Add a provider](https://ivanshift.github.io/TurkCinema/en/sources/) · [Release history](https://github.com/IvanShift/TurkCinema/releases) · [In-repo guide](docs/GUIDE.md)
