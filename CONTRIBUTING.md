# Contributing

Thanks for taking an interest in Kzo IPTV. Issues and pull requests are welcome.

## Ground rules

- **Never post credentials, provider addresses, playlists or channel lists** in issues, pull requests, screenshots or logs.
  Replace them with placeholders (`http://example.com`, `user`, `pass`). Screenshots should not show a provider's catalogue.
- Kzo IPTV stays a **neutral player**: no bundled providers, playlists or content, and no features whose purpose is to bypass a provider's access controls.
- Keep it **dependency-free**: the plain Android framework, Java 11, no Gradle, no third-party libraries. If you think a library is needed, open an issue first.

## Building and testing

See the *Build* section of the [README](README.md). There is no automated test suite yet; test on a real device or an emulator:

- both layouts: a TV (or an Android TV emulator) with a D-pad, and a phone in portrait and landscape;
- the empty state (no account) and a failing account (the **Diagnostic** screen is useful here).

The account allows a single simultaneous stream on many providers: do not start two streams at once while testing.

## Code style

- Short methods, early returns, comments that explain *why*.
- UI text is in French; code, identifiers and comments are in English.
- Match the existing look: the design tokens live in `Ui.java`.

## Pull requests

1. Open an issue first for anything bigger than a small fix.
2. Keep a change focused; describe what you tested and on which device.
3. Do not commit `*.apk`, `*.keystore`, `config.json` or anything under `build/` (they are git-ignored).
