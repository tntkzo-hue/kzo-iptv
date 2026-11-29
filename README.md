<p align="center">
  <img src="logo/out/kzo-banner-1280x720.png" alt="Kzo IPTV" width="640">
</p>

# Kzo IPTV

A small, dependency-free IPTV player for **Android TV** (built and tested on an NVIDIA SHIELD) and **Android phones**.
It talks to an [Xtream Codes](https://xtream-ui.org/) compatible API (or reads an **M3U playlist**) and shows movies, series, live channels and a TV guide
with a layout that adapts to the device: a remote-friendly grid on TV, a touch list on phones.

> Français : [README.fr.md](README.fr.md)

## Important: this is a player, not a service

Kzo IPTV **does not provide, host, sell or link to any channel, playlist, film or subscription.** It is an empty player:
you enter the address and credentials of a service **you are legally entitled to use**. The author is not affiliated with
any IPTV provider and does not endorse the use of unlicensed streams. You are responsible for what you watch.

## Features

- **Movies, Series, Live** tabs, with categories, search, sorting (default, A to Z, recently added, release date) and a poster grid.
- **TV guide (EPG)** as a 4th tab: a time grid on TV (arrows to move, OK to watch, long OK for a favourite channel),
  a now/next list with progress bars on phones. Overlapping provider data (ad segments, split shows) is merged into a clean timeline.
- **Live zapping**: Up/Down changes channel in the built-in player (swipe up/down on phones); errors and silent channels stay on screen instead of crashing out.
- **Favourites**, **Resume** list, and **watched episodes** (long press toggles; the episode list opens after the last one you saw).
- **Details**: poster, synopsis, rating, duration; optional French synopsis, cast and release dates from [TMDB](https://www.themoviedb.org/) when you provide a token.
- **Preferences**
  - several **accounts**, one active at a time, with a **diagnostic** that tells a network, server or account problem apart;
  - **filters**: show every category the provider offers, filter by language and per category;
  - **parental control**: a 4-digit code that locks the Preferences screen.
- **Playback**: films and series open in [VLC](https://www.videolan.org/vlc/) (buffering, seek, subtitles, audio tracks); live uses the built-in player with a fallback to VLC.
- **Adaptive UI**: one APK chooses the TV layout (leanback devices) or the phone layout (small touch screens), portrait and landscape.
- No ads, no analytics, no third-party libraries, no Gradle.

## Screenshots

The guide design mockup (sample data only, open [`docs/epg-guide-mockup.html`](docs/epg-guide-mockup.html) in a browser to try it):

<p align="center">
  <img src="docs/images/epg-guide-tv-mockup.png" alt="TV guide mockup" width="720"><br>
  <img src="docs/images/epg-guide-phone-mockup.png" alt="Phone guide mockup" width="260">
</p>

## Requirements

- Android 11 (API 30) or newer.
- [VLC for Android](https://play.google.com/store/apps/details?id=org.videolan.vlc) for movies and series.
- Your own Xtream Codes account (server address, username, password) **or** the address of an M3U playlist.

## Download

A clean, ready-to-install APK (no account, no settings) is attached to each
[release](https://github.com/tntkzo-hue/kzo-iptv/releases/latest). It is signed with a debug key, so a build signed with another key cannot update it in place.

## Build

No Gradle: the app is built with the Android SDK command-line tools.

1. Install a **JDK 11+** (`javac`, `jar` and `keytool` on your `PATH`) and the **Android SDK** (build-tools and one platform).
2. On Windows PowerShell:

   ```powershell
   ./build.ps1
   ```

   It picks the newest build-tools and platform it finds (set `ANDROID_HOME` if the SDK is not in the default location),
   creates a local `debug.keystore` on first run (ignored by git) and writes `iptv.apk`.
3. Install it: `adb install -r iptv.apk`

Keep the same `debug.keystore` between builds, or Android will refuse to update an installed copy.

## First start

Open the app: it asks for a server address, a username and a password, or an **M3U address** instead (and, optionally, a TMDB token).
With an M3U playlist, categories come from `group-title`; entries are sorted into movies, series (grouped by `SxxExx` or a `/series/` URL) and live channels; there is no TV guide.
Use **Test** to check the account before saving. Credentials are kept on the device only (see [Privacy](#privacy)).

## TMDB token (optional)

Kzo IPTV can fetch French synopses, cast, directors and exact release dates from [TMDB](https://www.themoviedb.org/).
No key is bundled with the app: each user brings their own, which is free for personal, non-commercial use.

1. Create a free account on [themoviedb.org](https://www.themoviedb.org/) and request an API key (**Settings, API**).
2. Copy the **API Read Access Token**: the long one, not the short *API Key*.
3. Paste it into the *TMDB token* field of the account screen (**Preferences, Accounts**). It is shared by all your accounts.

Without a token everything still works: the app falls back to the year in the title and the provider's own summary.
The token is stored on your device only and sent to TMDB only. Never publish it.

## Controls

| | Remote (TV) | Touch (phone) |
|---|---|---|
| Move | D-pad | Scroll |
| Open / play | OK | Tap |
| Favourite | Hold OK on a poster | Long press |
| Zap live channel | Up / Down in the player | Swipe up / down |
| Live player to VLC | Menu | Long press |
| Guide | Left / Right: programme, Up / Down: channel, OK: watch, hold OK: favourite channel | Tap a channel for its day |

## Project layout

```
src/local/shieldbox/iptv/   the whole app (plain Android framework, Java 11)
  MainActivity, DetailActivity, PlayerActivity   browsing, details, live player
  GuideActivity, GuideGrid, Epg                  TV guide (canvas grid on TV, list on phones)
  PrefsActivity, Accounts, Filters, Parental     preferences
  Api, M3u, Dates, Info                          Xtream, M3U and TMDB clients
res/                        launcher icon and TV banner
logo/                       the logo, drawn with React and rendered to SVG/PNG
docs/                       design mockups
build.ps1                   Gradle-free build script
```

The Java package is still `local.shieldbox.iptv`, a historical name kept so existing installations keep their data.

## Privacy

- Credentials, favourites, history and settings are stored **on your device**. Nothing is sent anywhere except to the provider
  you configure and, if you add a token, to TMDB.
- The account is saved in clear text in `config.json` inside the app's external files folder
  (`Android/data/local.shieldbox.iptv/files/`), readable by anyone with USB access to the unlocked device. Do not use a shared device.
- The parental code only protects the Preferences screen; it is not a security boundary.

## Not done yet

- Replay (catch-up) of past programmes: the data is there (`has_archive`), the playback URL still needs testing.
- XMLTV guides from outside the Xtream API (so no TV guide with an M3U playlist).
- A Play Store listing: the app targets API 30 and is signed with a debug key, which the Store does not accept.

## Credits

This product uses the TMDB API but is not endorsed or certified by TMDB.
Playback relies on VLC for Android. Fonts in the design mockup come from Google Fonts (Roboto).

## License

[MIT](LICENSE). See [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md).
