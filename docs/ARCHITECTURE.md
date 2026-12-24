# How it works

Panduan kerja AI ada di `AGENTS.md` (root repo) — baca itu dulu.
Perilaku yang tidak boleh berubah ada di `docs/INSTRUCTIONS.md`.

```
NotificationListenerService ──► NotificationParser ─┐
MediaSessionManager ─────────► MediaTracker ────────┤
Broadcasts / Camera / Audio ─► SystemEventMonitor ──┼─► IslandRepository (StateFlow)
IslandTools / Demo / plugins ───────────────────────┘            │
                                                                 ▼
                                          IslandOverlay (state + views + lifecycle)
                                          + ui/Overlay*.kt extension files per topik
                                            (accessibility overlay windows)
```

## Produsen aktivitas (satu fitur = satu unit)

| File | Role |
|---|---|
| `core/Model.kt` | `IslandActivity` (what to show), `Kind` (priority), `IslandAction` |
| `core/NotificationParser.kt` | Classifies notifications per Kind: call, payment, timer, live, navigation, progress, message, generic, persistent |
| `core/MediaTracker.kt` | Follows every active `MediaSession`, publishes the one playing |
| `core/SystemEventMonitor.kt` | Battery, ringer, DND, Bluetooth/earbuds, hotspot, torch, camera/mic privacy, recording |
| `core/IslandTools.kt` + `core/tools/Tools.kt` | Built-in timer, stopwatch, flashlight, pinned note, tools panel catalog |
| `core/ShakeVolume.kt` + `core/VolumeLogic.kt` | Shake-to-volume detector (background thread) + pure decisions |
| `plugins/weather/`, `plugins/calendar/` | Internal plugins; registered in `core/plugins/InternalPlugins.kt`, hosted by `core/modules/ModuleRegistry.kt` |
| `core/IslandRepository.kt` | Single in-process source of truth: activities, peeks, flags, auto-expiry |
| `core/IslandStack.kt` | Which activity is in the island, which in the circle, queue order (pure, unit-tested) |
| `core/Prefs.kt` | All settings incl. per-Kind feature toggles (`kindEnabled`) |
| `core/Demo.kt` | Try-it demos so features can be tested without real events |

Menambah/menghapus fitur: lihat pola langkah-per-langkah di `AGENTS.md`
("Modular per fitur"). Plugin baru = satu package di `plugins/` + satu
baris di `InternalPlugins.all`.

## Overlay (tampilan)

`ui/IslandOverlay.kt` memegang state, view, window params, gesture
listener, dan lifecycle (attach/detach/settings/foreground) — bukan logika
fitur. Logikanya di extension files same-package:

| File | Role |
|---|---|
| `ui/OverlayRefresh.kt` | Core refresh state machine, portrait/landscape classification |
| `ui/OverlayRender.kt` | Compact/expanded pill & notch sizing/render decisions |
| `ui/ContentBinder.kt` | Builds compact, expanded and tools content |
| `ui/OverlaySidePill.kt` | Landscape side pill (ongoing at side camera) |
| `ui/OverlayQueue.kt` + `ui/OverlayBubble.kt` | Queue circles: bind, position, swap, cycle |
| `ui/OverlayMorph.kt` + `ui/MorphLogic.kt` | Spring morph, content crossfade, ghost capture (per-frame hot path) |
| `ui/OverlayTouch.kt` | Overlay windows, touch forwarding, fade, tickers |
| `ui/OverlayExpand.kt` | Expand/collapse/peek timing, notification holds |
| `ui/OverlayGeometry.kt` | Geometry from real camera cutout, visibility, orientation sync |
| `ui/OverlayPreview.kt` | Customization preview on the real punch hole |
| `ui/OverlayVolume.kt` + `ui/VolumePill.kt` | Volume controllers/boxes (panel, horizontal, side) |
| `ui/OverlayLook.kt` + `ui/Theme.kt` | Color/opacity/outline, idle info pill |
| `ui/OverlayActions.kt` | Tools, panel info cards, digest, inline input, launching |
| `ui/OverlayDrawables.kt` | Morphing pill/notch background drawable |
| `service/IslandAccessibilityService.kt` | Hosts the overlay; tracks foreground app |
| `service/IslandNotificationListener.kt` | Feeds notifications and media sessions |

## Design decisions

- **Accessibility overlay** (`TYPE_ACCESSIBILITY_OVERLAY`) draws over the
  status bar and lock screen without "draw over other apps".
- **Geometry from the system:** camera hole from `Display.getCutout()`,
  sanity-checked; island centred on the camera by construction (1.4.0).
  Landscape splits in two surfaces: notch (app notifications only) +
  side island (ongoing). See INSTRUCTIONS.md for the frozen rules.
- **Pure logic separated:** decisions live in `*Logic.kt` with unit tests;
  overlay files stay thin. Per-frame morph does no layout/allocation.
- **No external plugins:** internal plugins only, statically registered.
- **Diagnostics built in:** settings shows service state, last notification
  classification, why the island is hidden, computed geometry.
