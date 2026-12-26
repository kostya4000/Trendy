# AGENTS.md

Unofficial PromoDJ Trendy client: a single-module Android app in plain Java, with no
AndroidX, no third-party dependencies, and Russian UI text.

## Build and verify

- Primary signed build: `./build.sh` → `build/Trendy-<version>.apk`. It runs aapt2 →
  javac → d8 → zipalign → apksigner without Gradle.
- `build.sh` needs `aapt2 javac jar d8 zipalign apksigner zip keytool` and `android.jar`
  via `ANDROID_JAR`, `.sdk/android.jar`, or a standard Android SDK path. These tools are not
  in the repo; install the Termux packages listed in `README.md` or use Android Studio.
- The Gradle wrapper is committed; `./gradlew :app:assembleDebug` builds the debug APK
  (Gradle 9.6.0, AGP 9.5.0). The manual script and Gradle build are separate paths; keep both working.
- No tests, lint, formatter, or codegen. Verification = successful APK build,
  `apksigner verify`, and a manual device smoke test (feed load, playback, notification).
  CI is `.github/workflows/build.yml`: on push/PR it builds both Gradle debug and
  `./build.sh`, and on `v*` tags it fails if the tag does not match `versionName`.
- Version source of truth is `version.properties`, read by both `build.sh` and Gradle.
  Bump it with `./tools/bump-version.sh patch|minor|major` (always increments `versionCode`);
  do not hardcode versions in `build.sh` or `app/build.gradle.kts`.
- `dist/Trendy-1.0.apk` is the old released artifact. `dist/SHA256SUMS` has a stale nested
  path, so `sha256sum -c` fails; compare the hash manually and update both on release.
- `keystore.jks` is intentionally in the project and is the update-signing key. It is
  gitignored: never commit, publish, or share it; do not regenerate it for updates.
- Remote is `https://github.com/kostya4000/Trendy` (private, `main`). Release flow:
  `./tools/bump-version.sh`, `./build.sh`, commit, `git tag -a v<version>`, push tags,
  then publish a GitHub Release with `build/Trendy-<version>.apk` and `SHA256SUMS.txt`.
  Never attach `keystore.jks` or `local.properties` to a release.

## Build quirks

- `app/src/main/AndroidManifest.xml` deliberately has **no** `package` attribute. For the
  manual build, `build.sh` injects `package="com.promodj.trendy"` with `sed` into a temp
  copy. Keep the `<manifest ...>` opening intact; Gradle gets the package from `namespace`.
- `build.sh` compiles with `-source 8 -target 8`; do not use Java 9+ language or stdlib
  features (`var`, newer collection/stream APIs, etc.). Gradle uses Java 17, but the manual
  build must remain Java 8 compatible.
- Do not add AndroidX/Material or external dependencies (`android.useAndroidX=false` in
  `gradle.properties`). Use framework classes: `android.app.Activity`,
  `Theme.Material.NoActionBar`, `org.json`, `HttpURLConnection`, `MediaPlayer`.
- `minSdk 23`, `targetSdk 34`; use the existing `Build.VERSION.SDK_INT` guards rather than
  raising minimums.

## Architecture and data flow

- `MainActivity` loads the feed and owns genre/filter chips plus the mini-player.
  `PlayerActivity` is the full-screen player. Both bind `PlayerService`, which is the sole
  playback owner (MediaPlayer, `android.media.session.MediaSession`, foreground notification).
- Activities control playback through `PlayerService.ACTION_*` intents/public helpers, not
  by touching `MediaPlayer` directly.
- Voice/external control: `VoiceCommandReceiver` (exported, manifest-registered) handles
  `com.promodj.trendy.action.PLAY_GENRE` (extras `genre`, optional `filter`, default 2 =
  tracks_and_remixes) and forwards `PlayerService.ACTION_NEXT/PREV/PAUSE/RESUME/TOGGLE/STOP/
  SEEK` when the service is already running. `VoiceGenres.normalize()` maps Russian/English
  genre aliases to `MainActivity.GENRE_KEYS` (keep them in sync). `PLAY_GENRE` fetches via
  `PromoDjApi.fetch` on a background executor using `goAsync()`, saves prefs `trendy`
  (`genre`, `filter`) + `TrackCache`, then calls `PlayerService.play(ctx, queue, 0)`.
  `PlayerService.play()` uses `startForegroundService` on API 26+; `playAt()` must call
  `updateNotification()` (which calls `startForeground`) even when audio focus is denied.
  Quasar Bridge sends these broadcasts from its `Trendy` app integration.
- `AudioCache` downloads the current track to `cacheDir/audio/<id>.mp3`; `PlayerService`
  prefers that file and falls back to the network (deleting the bad cache entry) on failure.
  The player's cache button drives it; `TrackAdapter` marks cached rows.
- TV/head-unit support is framework-only: `LEANBACK_LAUNCHER` + `tv_banner`, optional
  touchscreen/leanback/automotive features, no portrait lock, and `layout-land/` player.
  Keep interactive views `focusable` with the `bg_focus_*` foregrounds and the ListView
  `bg_row_focus` selector so D-pad/remote focus stays visible. Don't re-add
  `android:screenOrientation="portrait"`.
- `activity_player.xml` and `layout-land/activity_player.xml` are separate layouts: any new
  control must be added to both, or `PlayerActivity` will crash with an NPE on rotation
  when `findViewById` returns null in the other orientation. The favorite heart is in both.
- `activity_settings.xml` also has a `layout-land` variant with the same ids: in landscape
  the donate button (`settingsDonate`, CloudTips link) joins the cache/delete row to keep the
  saved-music list from shrinking. Update both files when adding a control there.
- Gesture navigation draws a transparent bar over the window, so every full-height screen
  calls `Ui.applyBottomInset(rootView)` after `setContentView`; it adds the navigation-bar
  inset to the bottom padding. Without it the last row of buttons is cut off. The landscape
  main panel and player are compacted to fit a 360dp-high screen (hiding the cover is
  expected there); keep their fixed heights small when editing.
- Head units (Teyes and similar) report a huge dp canvas — 1280x720 px at 160 dpi — so the
  360-420dp layouts look tiny. Every activity overrides `attachBaseContext` with
  `Ui.scaleForLargeScreen`, which raises `densityDpi` by `screenHeightDp / 420` (capped at
  1.8x) when the window is at least 720dp wide and 600dp tall. Phones (narrow or short) and
  540dp-tall TVs are untouched. Test big-screen changes with `wm size 720x1280 && wm density
  160` + landscape rotation.
- In `layout-land/activity_player.xml` the action row (`cache`/`download`/`openSite`) is a
  sibling of the cover row pinned to the bottom of the screen, not part of the info column;
  keep it there — on head units the buttons must sit at the bottom edge.
- `layout-land/activity_main.xml` is a two-pane screen: `@id/playerPanel` on the left with the
  mini-player ids (`miniCover`, `miniTitle`, `miniArtist`, `miniProgress` as SeekBar,
  `miniPrev`, `miniPlay`, `miniNext`) plus `panelCache`/`panelDownload`, list and filters on
  the right. `MainActivity` detects it via `findViewById(R.id.playerPanel) != null`
  (`panelMode`) and keeps the panel visible without a track. Portrait keeps
  `view_mini_player.xml`; never assume `miniPlayer` exists.
- D-pad reachability is explicit: genre chips set `nextFocusDown` to `@id/filterAll` (and
  `filterAll` up to the selected chip), filters set `nextFocusDown` to `@id/list`, the list
  sets `nextFocusLeft` to `@id/miniPlay` and `miniNext` sets `nextFocusRight` to `@id/list`.
  Do **not** put `nextFocusLeft` on every filter tab: it made LEFT jump straight to the
  player instead of moving between tabs. Genre chips and landscape filters use the
  `bg_genre_chip` / `bg_filter_tab` state-lists (selected/focused) plus
  `color/genre_chip_text` / `color/filter_tab_text`; `setForeground` rings do not work for
  programmatically created chips.
- `ListView` swallows the D-pad and a focusable child blocks item clicks, so the button
  inside a row cannot simply take focus. `Ui.bindRowAction(list, adapter)` draws the
  "button focus" itself: RIGHT rings the row's button, LEFT clears it, OK presses it,
  otherwise OK plays the row. The ring is `bg_focus_ring_solid` set as the button's
  foreground by `FavoritesAdapter`/`SavedAdapter` (`actionPosition`). After removing an
  item the activity keeps the list focused (or the back button when the list becomes
  empty) so the remote still has a target. Do not make the row button `focusable` — that
  breaks `OnItemClickListener` for touch and ENTER.
- Remote seeking is handled explicitly in `MainActivity` (`miniProgress` `OnKeyListener`,
  ±5 s per LEFT/RIGHT) because TV boxes may not move a `SeekBar` with the D-pad. UP/DOWN
  leave the seek bar for `miniInfo`/`miniPlay`.
- The panel cover is hidden when the panel is too short for it (phone landscape); on TV
  there is room.
- `PromoDjApi` scrapes `https://promodj.com/trendy/<genre>[/<filter>]` HTML with the
  `TRACK_LINK` regex, then enriches tracks in batches of 20 via `POST /api/multi.json`
  (`players/config`). There is no API key. If the feed breaks, inspect the current PromoDJ
  markup/response before editing parsing code — the regex is the fragile boundary.
- `Http` intentionally sends a browser User-Agent, Russian `Accept-Language`, and
  `Referer: https://promodj.com/trendy`; preserve these when changing networking, since the
  feed scraping and `players/config` calls rely on looking like a browser session.
- The playback queue is passed as `ArrayList<Track>` in an Intent extra, so `Track` must stay
  `Serializable`. Adding fields also requires updating both `save()` and `load()` in
  `TrackCache`.
- Feed cache: `cacheDir/trendy/<genre>_<filter>.json`; cover cache: `cacheDir/images`;
  user-saved audio: `filesDir/audio/<trackId>.mp3` plus `<trackId>.json` metadata;
  `cacheDir/audio` is only a legacy/temporary copy and is safe for the system to evict.
  Selected genre/filter is persisted in `SharedPreferences` named `trendy`.
- Favorites live in `filesDir/favorites.json` (`Favorites`): newest first, in-memory
  indexes for `isFavorite`, asynchronous atomic writes. The heart on the full-screen
  player, a long-press on a feed row, and “Убрать” in `FavoritesActivity` toggle the
  same list; favorited feed rows show a heart next to the cached marker, and the header
  heart on `MainActivity` is filled when the current track is a favorite (it still opens
  the list). Any new toggle entry point should go through `Favorites.toggle()`/`remove()`
  so the file stays the single source of truth.
- Last playback session (queue, index, position) lives in `filesDir/playback.json`
  (`PlaybackCache`). `PlayerService` restores it in `onCreate` as `STATE_PAUSED` with
  `pendingSeekMs`, so the mini-player shows the last track and play continues from the
  saved position; it never auto-plays on launch. Position is written every 5 s while
  playing, on pause/seek/track change, and synchronously in `onDestroy`;
  `stopPlayback()` clears the session.
- Because restored playback starts from a bound-only service, `playAt()`/`startPlayback()`
  call `ensureStarted()` to promote it to a started service. Otherwise unbinding during an
  orientation change would destroy the service and pause the music. Keep this when
  changing how activities bind.
- `AudioCache` separates permanent saves from temporary files: `isSaved` means filesDir,
  `isCached` means either location (playback prefers the saved file). `SettingsActivity`
  lists saved music, shows saved/temp/free space, and deletes individual tracks or all of it.
  Do not delete a user's saved file automatically on a playback error; drop only the temp copy.
- Audio focus is an explicit state machine in `PlayerService`: playback never starts when
  `requestAudioFocus()` is denied (`audio_focus_denied`), transient loss pauses and resumes on
  gain, ducking stores a flag and restores volume via `applyVolume()`. Focus is released when
  the queue ends and on terminal playback errors.
- Playback errors go through `handleSourceError()`/`handlePlaybackError()`: cache → network,
  download URL → stream URL, then a bounded number of delayed network retries. `releasePlayer()`
  runs on every terminal path and outside MediaPlayer callbacks.
- While playing, `PlayerService` refreshes the MediaSession `PlaybackState` once per second
  (`sessionTicker`) so system controls show the current position; the ticker stops on pause.
- `ImageLoader` coalesces concurrent requests for the same URL, ignores stale view results,
  rejects images over 8 MB before decoding, validates bounds, and caps the disk cache at
  about 300 files (LRU by `lastModified`).
- `MainActivity.GENRE_KEYS` must match PromoDJ's URL slugs; display names are separate.
- Update check: `UpdateChecker.fetchLatest()` reads
  `https://api.github.com/repos/kostya4000/Trendy/releases/latest` via `Http.getJson` on a
  dedicated executor in `MainActivity.onCreate` (not the feed `io` executor, so a slow
  GitHub never delays the feed). The repo must stay public for unauthenticated API
  access; network/parse errors are silent. `compareVersions` compares numeric parts
  (`1.10` > `1.9.3`, `-rc` suffixes ignored). The dialog downloads the `.apk` asset via
  `DownloadManager` (`Trendy-<version>.apk` into Downloads, install from the
  notification) and falls back to the release page. "Позже" and cancelling store the
  version in SharedPreferences `trendy`/`update_skipped`, so that version is not offered
  again; a newer release prompts again. Release notes are trimmed to 800 chars in the
  dialog, so keep release bodies readable as plain text.

## Icons and branding

- Launcher icons live in `mipmap-xxxhdpi` only, as WebP: `ic_launcher.webp` (rounded
  square), `ic_launcher_round.webp` (circle) and `ic_launcher_foreground.webp` (108dp
  adaptive layer with a blurred background baked in). The system scales them to the
  device density, and WebP keeps the APK small; minSdk 23 supports it.
- `mipmap-anydpi-v26/ic_launcher{,_round}.xml` combine `@color/ic_launcher_background`
  with `@mipmap/ic_launcher_foreground`. Do not add a separate adaptive background
  bitmap: the foreground already covers the whole 108dp canvas.
- Icons and the TV banner are regenerated with `tools/make-icons.py <logo.png>` (needs
  Pillow). The source logo is not in the repo; without it the script cannot reproduce
  the artwork, so keep the generated files rather than deleting them.

## Conventions

- All UI copy is Russian. Put new text in `app/src/main/res/values/strings.xml` (some legacy
  strings are inline); do not introduce English UI text.
- Keep the existing file/class-per-concern layout and framework-only style; see `README.md`
  for the file map.
