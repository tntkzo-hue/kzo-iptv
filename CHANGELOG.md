# Changelog

## 0.2.1 (2026-12-31)

- Fix "cannot load" errors with providers that refuse IPv6: catalogue, guide, posters and diagnostic requests now
  use IPv4 (plain http). Video streams are still resolved by the player.
- Error messages no longer show the account login and password.

## 0.2.0 (2026-11-29)

- **M3U playlists**: an account can be an M3U address instead of an Xtream server. Categories come from `group-title`;
  entries are sorted into movies, series (grouped by `SxxExx` or a `/series/` URL) and live channels. No TV guide.
- Movies and series grid on TV shows **2 rows** of larger posters, with no sliver of a third row.

## 0.1.0 (2026-11-29)

First public version.

- Movies, series and live tabs with categories, search, sorting and a poster grid.
- TV guide (EPG): time grid on TV, now/next list on phones; overlapping provider data is merged.
- Live zapping (Up/Down, swipe), error handling that keeps the player open.
- Favourites, resume list, watched episodes.
- Details with optional TMDB synopsis, cast and release dates.
- Preferences: several accounts with a connection diagnostic, language and per-category filters, 4-digit parental code.
- Adaptive layout: Android TV (remote) and phones (touch, portrait and landscape).
- Logo drawn with React, rendered to SVG and PNG.
