# Candy UI v1 — Phase 2-D2

Source-owned Android UI library, inspired by shadcn/ui's ownership model, not a port of web React components.

## Boundaries
- `:designsystem`: tokens, typography, layout policy, icons, interaction primitives, button/row/overlay/playhead/top-bar/status/snackbar components. No queue, catalog, network, account, or playback business dependencies.
- `:app`: screens and domain-bound adapters (Track identity, artwork, actual queue actions, navigation).
- `:ui-catalog`: standalone debug APK using the same library; not a duplicate implementation or a production feature.
- The compact form input and search field are distinct tokenized variants; feature state is passed in. Bottom and rail navigation reuse AppNavigationItem. Existing Kotlin package names are retained for source compatibility. Font resources are owned by the library; existing licenses remain at third_party/pretendard.

## Usage
Use AppButton / AppOutlineButton / AppTextButton / AppIconButton / AppFilledIconButton / AppTransportPlayButton, AppChip, AppSwitch, AppListRow, AppSheetActionRow, AppSheetSwitchRow, AppSheetChoiceRow, AppActionSheet, AppDialog, AppMenu, AppSnackbarHost, Playhead, AppLoadingList, AppStatusView, AppTextField, AppSearchField and AppNavigationItem instead of rebuilding these in screens. Use AppColors, AppType, Space, Radius, Size, SheetMetrics and Motion. Supply callbacks and data from the app; never perform playback or network work inside the library. Layout, text, icons, artwork and domain-specific feature compositions remain available to screens. Native low-level Compose foundation is not banned.

## Figma


## Verification
```sh
python3 scripts/check-candy-ui.py
./gradlew :app:testDebugUnitTest :ui-catalog:testDebugUnitTest
./gradlew :app:assembleDebug :ui-catalog:assembleDebug
```
CI uploads catalog APK and rendered component screenshots along with app artifacts. Compare app screenshots against the Phase 2-5 baseline, including collapsed/expanded dimensions and actual destination. No claim of automated pixel-diff or real-device testing from Robolectric.

## Follow-up
Phase 2-6 / 2-7 remain after this migration. Real Fold8 cover/inner device QA, playback/gapless/video and long-list gesture QA are not replaced by library tests. Future broader feature patterns (lyrics, library/save) should reuse this foundation; do not migrate business logic into it. Extend the catalog and ownership guard when a new primitive is approved.

## Template coverage (v2)

The library owns reusable behavior and UI. App adapters select the right state; no domain error is invented or swallowed.

| Family | Code | Variants and slots |
|---|---|---|
| Dialog | AppMessageDialog / AppInputDialog / AppDialog / AppFullScreenDialog | notice, confirm, destructive, error, input; custom body/actions; full-screen chrome |
| Sheet | AppSheetSurface / AppActionSheet / AppSheetStack / AppSheetSelection / AppSheetForm | content/expanded 86%, actions, staged Back/motion, selection, form; caller owns submit |
| Status | AppStatus / AppStatusView / AppInlineStatus / AppRetryRow | empty, error, offline, sign-in, restricted, not-found; leading/center/sheet inline; retry |
| Alert / badge | AppAlert / AppBadge / AppIconBadge | information, success (mono), warning, error; optional actual action, loading/icon |
| Snackbar | showAppSnackbar / AppSnackbarHost | normal, success, error, undo, retry, inverse on-sheet |
| Progress | AppProgress / AppLinearProgress / AppLoadingList | spinner, determinate, skeleton/slow response, inline pagination |
| Input | AppTextField / AppSearchField | empty, filled, focused, disabled, validation error/supporting text |
| Card / Tooltip | AppCard / AppTooltip | idle, selected, disabled; content and real action slots; native help anchor |

App adapters use these for playback/write failure, sign-out, login chrome, catalog failure, queue load/retry/empty, lyrics load/failure/AI status, sheet status notes, retry footer and artwork badges. The WebView's actual auth behavior, queue edits, and lyrics policy remain app-owned. A feature with no actual retry or permission action must not offer one. System permission prompts and browser-native UI are not Candy templates. Phase 4's half-height save sheet and Phase 3's specialized lyrics content remain feature work; use the shared foundation when implementing them.

The ownership checker rejects known raw component calls and duplicate library API declarations. It is a narrow static guard, not a proof of every possible UI layout or Figma match. Review new patterns, update reusable masters and catalog states, and inspect real screenshots/gestures. Native device and live service QA remain required.

## Ambient backdrop (Phase 2-D3)

`AmbientBackdrop`, `AmbientTexture`, `AmbientShader`, `AmbientReference` and `AmbientMetrics` in components/ form the shared texture-based UI. The MIT Kawarp port retains actual spatial colors, eight Kawase passes, simplex UV warping, crossfade, vignette, saturation and dithering. The app owns real frame/artwork acquisition/lifetime; the catalog uses explicitly synthetic images. Reuse the backdrop rather than adding screen-local gradients. Use normalized media bounds, enabled/video flags, and lifecycle-controlled album motion. Contrast and source generation are covered in unit tests; live video and Fold8 performance require device QA. Existing user-approved layout remains unchanged pending separate player design changes.

### 2-D3 measured Fold8 update
Use AppColors.bgRaisedTranslucent (bgRaised, alpha .60) for raised content on ambient, not as a replacement for opaque surfaces. AmbientBackdrop accepts videoHaloBounds for the media-only perimeter highlight; callers must never place the strong halo beneath text or controls. AdaptivePlayer owns feature slot geometry; common Motion.mediumMs / Motion.easing govern position/size continuity. Figma board 37:1534 is the source for left/right inner placement.

### D3 real-device visual correction

Remove quadrant/eight-point lights. Real video uses continuous edge extension of its blurred texture registered to actual media bounds, with a soft mask confined to the media area; the same texture also drives the room warp. Reuse AppColors.ambientTrack (accent @ 50%), ambientMuted, ambientTextSecondary, ambientLyricInactive and ambientSelection on the moving player backdrop. Preserve bgRaisedTranslucent and opaque action surfaces. The MIT license is in third_party/kawarp/LICENSE and the packaged license asset. Native GPU verification and real-video performance require a device. Figma variables/instances must be reconciled with these semantic tokens during visual review.

Album loading retains the previous album texture only until the new one is resolved, then performs the Kawarp crossfade; new video entries may only use the current artwork or current video frame. Native compile/recording regression uses the real AmbientShader directly, rather than accepting the software fallback as proof that AGSL compiles.


### Phase 2-D3 tuning and audio-reactive revision (2026-12-06)

Supersedes the earlier clamped-edge/rectangular-mask halo. The actual sampled frame is
placed in a transparent padded RGBA texture, then convolved in premultiplied space
using three separable box filters approximating a Gaussian. Sigma is defined as a
percentage of the displayed video's shorter side. Zero padding produces natural
tails; the measured safe area changes the luminance ceiling, never the opacity
boundary. Video shader and external diffusion are independently enabled. No duplicate
video decoding, WebView, recording permission or output audio processing.

Settings > Ambient · Shader: shared AmbientOption/AmbientTuning registry (39 controls
plus the legacy master display.artColor switch); independent album/video opacity,
Kawase passes (0–40), warp, speed, saturation, dither, scale, tint, brightness,
crossfade/color response; separate halo opacity, Gaussian sigma, scale, brightness;
per-mode audio response, threshold, speed/zoom multipliers, attack/release; aspect-ratio
preserving video sample long edge, sample and render FPS. Values are persisted on
device and used by the native and software paths. Preview explicitly uses synthetic
image data, not live music. AppValueSlider is the shared native accessible settings
control. Existing Candy color, type, spacing, button and chip tokens remain.

JSON export uses Android CreateDocument(application/json), a user-selected destination,
and a snapshot captured when export begins. The versioned candy.ambient.settings v1
object contains enabled, album, video, halo, audio and performance only; no track,
device, account, cookie, raw audio, URL or credential. Unknown/bad local values fall
back or are bounded. There is no public import flow yet.

Audio analysis behavior is inspired by Better Lyrics Shaders' audioGraph.ts,
bassOnset.ts and videoSettings.ts at 37e47773f529a40cc3cecf5dfec23563ebdb79c8:
40–150Hz spectral energy, amplitude threshold, adaptive bass onset, visual
speed/zoom. That extension is GPL-3.0; this is an independently written DSP
implementation of the publicly described method, not a source-code translation or
license change. The earlier MIT Kawarp shader attribution remains. A read-only
ForwardingAudioSink wraps Media3's unchanged default sink, observes each PCM buffer
once, copies bounded samples to a bounded worker, aligns results with the sink's
playback timestamp and clears generations on media changes/seeks/flush. Encoded
output is left unchanged and unsupported PCM is neutral. Detection does not estimate
BPM; no management-site/Server change. Reduced motion, disabled/hidden full player,
and paused playback have no live response. Real Fold8 audio/visual timing, power,
thermal and on-device gapless PCM comparison remain gates, even after CI passes.


### D3 brightness control correction (2026-12-06)

The previous roomLuminance=.038 and videoHaloLuminance=.23 were unconditional
limits; a 100% opacity/brightness setting therefore could not display a bright
texture. These ceilings are now used ONLY by opt-in text protection. Album and
video each expose maxLuminancePercent (1–100, default 100 = unrestricted),
vignettePercent (0–100, default 0 = none, 15 = previous Kawarp corner falloff),
and protectText (default false). Halo exposes its independent maxLuminancePercent
(default 100). With protection off it does not inherit the room cap. With
protection on, the halo cap is at most 23% near media and the lower room/halo
limit outside. Relative luminance ceilings are NOT opacity. Cap the source
before mixing with bg.base, so opacity 0 returns base without halo, and opacity
100 uses the full processed texture when ceiling/brightness are 100. Natural
blur alpha, source colors, saturation, tint and other selected effects remain.
No added foreground scrim or automatic theme changes. With protection off,
bright art can reduce existing white-alpha foreground contrast. Enable protection
if needed. All seven settings are persisted/exported in the same v1 JSON groups
(46 detailed options plus master); missing keys in older presets use new defaults
without discarding existing values. Draw-time uniforms only, not texture rebuilds.
Native and software paths share effective limits. No playback, BPM, server or site changes.

### D3 final-review corrections (2026-12-07)

- Changing the color-response duration during a fade now restarts from the actually displayed texture; interrupted texture synthesis runs off the UI thread. Texture endpoints and alpha are committed as one state.
- Missing halo data uses a shared transparent native input and no per-video-frame halo allocation. Media/video/glow bounds survive changes of shutter, lifecycle and session without depending on a new layout callback. Readback/analysis stop on full-player exit, and reduced motion retains the existing still. System motion preference is live-observed once per theme.
- The user-exported preferred preset is preserved in `app/src/test/resources/ambient/preferred-2026-12-07.json` as a compatibility fixture, not a replacement for default or existing settings. Unit tests check the exact round trip and enabled PCM observer; CI checks test-result counts and compiles device instrumentation. A compile is not proof of physical Fold8 playback, gapless output, or thermal behavior. No implicit brightness/foreground changes.
- Lyrics copy feedback no longer dismisses an actionable queue Undo. Prior lyrics and navigation-rail issues remain separately tracked; do not confuse them with D3 verification.


## Phase 2-6 — sleep timer (2026-12-10, initial implementation for review)

- Reference: BitChord SleepTimer.kt and PlaybackService.kt at 06b658585891248bb7dafa117000b22540a96673. Behavior independently implemented against Candy PlayerModel/Media3, no GPL code import. Use native shared AppActionSheet, AppSheetHeading, AppChip, AppValueSlider, AppSheetSwitchRow, AppButton, AppIconButton and existing mono/alpha tokens. Timer icon is Lucide timer.svg (0.544.0). No Figma edits.
- Initial policy choices pending user review: presets 15/30/45/60 min; custom 5–720 minutes in 5-minute steps; explicit start/change/cancel. Optional final 30-second linear fade for timed mode, default OFF, save preference only. Time-based timer counts elapsedRealtime even if manually paused; current-track mode uses Media3 pauseAtEndOfMediaItems before auto-advance, including repeat-one, and cancels on manual change of entry/new queue. Seeking/variant switch does not cancel. Resume from a completed track boundary restarts that track. Timed timer survives skips, UI closure and background while process is alive; sign-out/reset and process recreation clear active request. No exact alarm permission or persistence of timers across process death.
- Only app/player volume is multiplied during fade; device volume unchanged, base volume restored after pause/cancel/replace. No change to ordinary gapless preparation, lyrics, network, server/site or ambient settings.
- Tests: monotonic deadlines, invalid/replaced/cancelled requests, fade and restoration, repeat-one/skip/reset, engine boundary event, cover/inner modal and shared active state. Actual Fold 8 service/lockscreen, PCM/gapless boundary, fade, thermal and UI verification remains in #51. Implementation and CI success are not physical-device approval.
