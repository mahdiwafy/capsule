# Changelog

## Capsule 1.4.6 (24 Dec 2026): Pill width ranges, notch shape + landscape classification
- Wafy after testing 1.4.5: the Pill size "Width" % setting was redundant with minimum/maximum width — removed (UI and effect; old width_scale keys in a restored backup are ignored). Circle size setting also removed — queue circles now follow the pill height (portrait), notch length (landscape notch), and side-pill width (landscape island) automatically; old circle_size_scale keys are ignored.
- Pill width ranges replaced: Minimum width 100-160dp (default 120), Maximum width 130-200dp (default 180); the old 0-260 / 180-420 ranges started and ended too large. Stored values clamp into the new ranges on read (Auto 0 -> 100, old 340 maximum -> 200); the two sliders are coupled so minimum never exceeds maximum (a conflicting restored pair resolves by raising the effective maximum to the minimum). Punch-hole preview still shows the exact minimum/maximum live. The notch keeps its own width/length settings and design floor/cap — pill min/max no longer squeeze it, so notification text and a ringing call's Answer pill keep their room.
- Landscape "poni" renamed to "notch" in Settings (Notch width / Notch length) and docs; stored keys unchanged so settings carry over.
- Notch shape regression fixed: the clip outline was a plain round-rect, rounding the top corners and clipping the notch back into a floating pill, and expanded landscape floated as a card below the top edge. Now compact, expanded, and preview notch are flush with the top edge — square top corners merging into the edge, rounded bottom corners, no hairline across the top.
- Landscape classification finalised: the notch shows ONLY app notifications compact (tap expands in the notch); everything ongoing (now playing, timer, active call, flashlight, live/progress, navigation, persistent) rests on the side island at the camera, and tapping it opens its expanded form in the notch, returning to the island on collapse. Volume slider stays in the island. Ringing call expands in the notch with Answer, then shrinks to compact call in the notch. Queue circles: notifications beside the notch, ongoing beside the island, never mixed — an active call now stays on the island while a notification shows in the notch instead of becoming a circle beside it. Portrait behaviour unchanged.
- docs/INSTRUCTIONS.md updated. Unit tests + assembleRelease only; not yet proven on a real phone. No QC-pass claim.

## Capsule 1.4.5 (23 Dec 2026): Customization preview in the real overlay at the punch hole
- Wafy: the 1.4.4 in-page decoy preview differed from the real phone, so customization pages (Look hub/Theme/When Idle/Size/Landscape/Pop-ups/Fit + Behaviour) now preview in the real island overlay at the actual punch hole, with real geometry, always visible while the page is open and live following the slider being dragged: Minimum width preview is exactly that minimum (Auto = automatic floor), Maximum width exactly that maximum, Width % the base width, landscape poni flush top-centre with aligned circles and the side pill at the edge even while the phone is portrait (forced landscape geometry), privacy dot always shown at its real anchored position/size, hole-size/calibrate show the exact resting island, pop-ups show the real expanded card, idle shows the real idle form, Behaviour shows the real volume form per style (System shows the real system volume panel once, volume unchanged).
- The in-page decoy drawing is removed; homepage live preview and onboarding demo remain.
- Preview disappears on leaving the page / app background and the previous island state (expanded card, queue choice) is restored. A ringing call always wins; a real notification peek takes the island and the preview returns after it collapses; messages arriving during preview are held so they cannot expire unseen, released with a fresh preview+pill grace on exit. Real activities are never written to the repository by the preview.
- Defaults unchanged (= 1.4.4). Landscape queue circles now align to the user poni length (top margin followed the old 0.82x height); side-bubble circle follows the circle-size setting.
- docs/INSTRUCTIONS.md updated. Unit tests + assembleRelease only; not yet proven on a real phone. No QC-pass claim.

## Capsule 1.4.4 (23 Dec 2026): Decoy preview on every customization page, poni/circle/dot sizes opened
- Look is now a hub (Theme / When Idle / Size / Landscape / Pop-ups / Fit); every customization page — and Behaviour — pins a decoy island preview above the scrolling settings, always visible while dragging. The decoy follows the control being customized live: Minimum width slider makes it exactly that minimum (Auto = automatic floor), Maximum width exactly that maximum, poni width/length resize the landscape poni, dot sliders move/resize the privacy dot, circle/offset/hole/roundness/opacity/theme/pop-up/volume-style likewise. Not a static preview.
- New size settings (defaults = 1.4.3 exactly): poni width 60-160% and poni length (hanging height) 60-160% (Settings -> Look -> Landscape; pill min/max stay hard bounds, queue circles follow poni length), circle size 60-140%, side pill 70-140%, privacy dot size 4-14dp (default 7). Existing pill min/max, dot position, pill width/height, offset, hole, roundness, opacity and pop-up settings stay, regrouped into the sub-pages.
- New settings live in the main prefs store, so backup/restore includes them automatically (enumerates every SharedPreferences key; round-trip asserted in BackupTest). Reset in Look clears them too. Poni/circle scaling is pure MorphLogic, unit-tested at default = 1.4.3 geometry.
- docs/INSTRUCTIONS.md updated. Unit tests + assembleRelease only; not yet proven on a real phone. No QC-pass claim.

## Capsule 1.4.3 (23 Dec 2026): User pill min/max width, user privacy dot position
- Pill minimum/maximum width are user settings (Settings -> Look -> Size): Minimum width slider (0 = Auto, the 1.4.2 geo.compactW floor; up to 260dp) and Maximum width slider (180-420dp, default 340dp, the 1.4.2 cap). Defaults keep 1.4.2 behaviour exactly. Content ellipsizes inside the bound instead of the pill widening past it; the screen-minus-queue-circles cap still wins, and a minimum above the maximum clamps to the maximum. The bounds also apply to the landscape poni and the idle info pill (their design floor/cap still apply inside the user bounds, so defaults are unchanged there too).
- Privacy dot position is a user setting (Settings -> Look -> Fit): sideways/down offset sliders (-40..40dp, default 0 = automatic camera-axis position snug left of the hole). Still one anchored dot, no blink.
- New settings live in the main prefs store, so backup/restore includes them automatically (backup enumerates every SharedPreferences key; round-trip covered by BackupTest). Reset in Look clears them too.
- docs/INSTRUCTIONS.md updated: pill min/max and dot position are user settings; "offset manual privacy dot" removed from the eliminated list (now requested by Wafy).
- Unit tests + assembleRelease only; not yet proven on a real phone. No QC-pass claim.

## Capsule 1.4.2 (23 Dec 2026): Frozen instructions, dot axis, rain 30m, pill min/max, circles behind expanded
- docs/INSTRUCTIONS.md is the single frozen instruction list; old QC gate deprecated (unreliable), replaced by unit tests + real-phone test by Wafy. No QC-pass claims.
- Privacy dot centre Y = island row centre automatically (was glued top-left when OEM cutout rect centre sat above the hole).
- Rain/weather check every 30 minutes (was 45), as informative as possible.
- Compact pill min width floor restored (Discord too short in 1.4.1), max 340dp (Telegram filled screen).
- Expanded: queue circles stack behind the pill, invisible, never shifted sideways to the corner.
- Landscape poni circles = poni height, aligned with the poni (were capped 34dp, smaller/misaligned).

## Capsule 1.4.1 (23 Dec 2026): Answered call is ordinary ongoing, measured pill width
- Ringing priority one; answered call priority 45 below message/system/flashlight(88)/timer/media/live/progress, not forced side/preferred, swipeable queue, never disappears while answered.
- Compact pill width measured from content, length floor removed; landscape poni content-sized.
- QC automatic measurement + frame-sequence qc-141-frames.png + Redroid video.

## Capsule 1.4.0 (23 Dec 2026): Camera-centred geometry, automatic measurement QC
- **Island always centred on the camera.** Root cause of the expanded card shifting right (and compact text sliding behind the punch-hole): queue circles lived in a horizontal LinearLayout group with the pill, both hosts reserved symmetrically, and a compensation translation double-counted — whenever only one side had a circle (expanded portrait shows only the left/call circle) the pill stayed shifted ~bubbleW/2 right, and a near-full-width card plus circles overflowed the screen. Now the root is a FrameLayout with the pill centred by gravity (window centred on the camera), circles are translation-placed beside the pill's current width and clamp on screen over a wide card's top corner. One circle, two circles, or none: the island centre never moves.
- **Compact text stops before the camera.** Pill width is measured from the real trailing text and grows symmetrically around the camera (equal left/right slots, camera gap centred); past the screen-minus-circles cap the label ellipsizes inside its slot at the camera-gap edge. The trailing label is hard-bounded to its slot (was WRAP_CONTENT measuring past it on long titles like "GDGOC UNESA...").
- **Privacy dot derived from cutout bounds.** Centre computed automatically from the cutout rect centre + effective diameter (snug left of the hole in portrait, centre Y exactly on the camera axis; snug above in landscape) — the manual +4dp/+3dp nudges from 1.3.9 are gone. Still one anchored dot window, no blink.
- **Automatic measurement QC (permanent, docs/QC.md §11):** everything measurable is measured automatically — geometry unit tests plus pixel analysis of the QC render (island centre vs camera centre, dot centroid, text pixels in the camera-gap zone) with printed px values and tolerances, and pixel measurement of the Redroid screenshot. Render `qc-140-frames.png`.

## Capsule 1.3.9 (23 Dec 2026): Privacy dot position, relaxed call circle, Pill time slider
- **Privacy dot nudged right and down** (4dp right, 3dp down in portrait; closer/right in landscape): still one anchored dot snug left of the camera at camera-row centre, no blink — Wafy's screenshot showed it glued to the pill's top-left edge.
- **Call circle placement relaxed:** the persistent active call no longer slides rigidly to the far left over the green chip; it stays as the adjacent queue circle beside the notification. The fresh message keeps the main spot for its full duration and is never displaced by the call.
- **Preview time clarified + new Pill time slider** (Settings -> Behaviour): Preview time is auto-expand -> auto-shrink only. The compact pill afterwards previously stayed a fixed 6s (message) / 3s (generic); Pill time (0-15s, default 6s) now controls how long the notification stays in pill shape before leaving.
- **QC:** frame-sequence render `qc-139-frames.png`, unit tests, Redroid real notification (see docs/QC.md section 10).

## Capsule 1.3.8 (23 Dec 2026): Anchored privacy dot, landscape volume in side pill
- **One privacy dot, anchored to the camera in its own tiny overlay window.** The 1.3.7 in-pill dots swapped between the main pill and the landscape side pill on every morph, so in Wafy's landscape video the dot blinked, vanished and jumped to the right in expanded. Now a single 7dp dot window sits snug left of the punch-hole in portrait and above the camera in landscape, independent of morph/state — it cannot blink, duplicate or move while the island morphs underneath it. In-pill dot views never show.
- **Landscape Dynamic Island volume lives in the side pill.** Vertical media (+ in-call during a call) sliders morph inside the side pill at the camera; the poni yields instead of growing a 320dp card over the side pill. Relative sliding unchanged.
- **Expanded no longer repeats itself:** a re-post of the already-expanded activity no longer restarts the morph/collapse timer.
- **QC frame-sequence gate** (`docs/QC.md` §8): morphs are checked as a sequence of frames, not static screenshots — static QC passed 1.3.7 while the dot blinked between states. Render `qc-138-frames.png`.

## Capsule 1.3.7 (23 Dec 2026): Active call slides left over the green chip, one privacy dot everywhere
- **An active call no longer displaces notifications.** Diagnosis: only MESSAGE/SYSTEM could peek over a call (generic notifications never surfaced), the call queue circle sat on the **right**, it vanished entirely while a notification was expanded in portrait, and 460ms after a peek shrank (landscape: after the poni preview) a timer handed the island back to the call, pushing aside a notification that was still alive. Now **every** notification (message, system, generic) takes the main spot — portrait island / landscape poni, compact and expanded — and the active call slides to a small 34dp circle at the **far left of the status bar, covering Samsung's green ongoing-call chip**, for exactly as long as the notification is shown. It stays there until the notification expires or is dismissed, then morphs back with the normal front-loaded spring; tap/swipe-left on the circle swaps back (landscape: opens the call card). A peek may also replace a transient volume/tools panel over a call instead of being dropped behind it.
- **Landscape:** the notification stays in the poni (generic included), the call is the far-left circle and the side pill yields instead of duplicating the call; when the notification finishes the call returns to the side pill at the camera. Ringing is unchanged everywhere: highest priority, expanded first, then compact with the green Answer pill and swipe-up decline.
- **Privacy dot audit — one dot, same everywhere.** Found and fixed: 7dp compact vs 8dp expanded, pure green at attach vs the render green, dot glued to the top edge in landscape expanded/volume but centred in the poni, **no dot at all on the landscape side pill** (the surface that hugs the camera), and alpha riding the morph crossfade (blink on transitions). Now: always 7dp, camera green `0xFF30D158` / mic orange `0xFFFF9F0A`, snug **left of the camera** at camera-row centre in portrait compact/expanded/volume/panel/ringing/active, on the side pill above the camera in landscape (poni dot only when no side pill shows, so never two dots), alpha never animated, above content/ghost, and the compact ringing caller name reserves room so the dot never sits on text. The far-left call circle is clear of the dot (dot stays inside the island).
- **Compact ringing Answer label actually renders** (found in QC render: `ellipsize=null` + single-line produced an empty text layout — green pill with no word; now ellipsizes like the expanded button, no ripple foreground over the label).
- **QC:** `docs/QC.md` §5/§7 updated (call-left + privacy-dot checklist per state); renders `docs/screenshots/app/qc-137-portrait.png` and `qc-137-landscape.png`.

## Capsule 1.3.6 (23 Dec 2026): Island-integrated volume + privacy dot, poni back, polite call queue, shake stays alive
- **Volume morphs from the island itself, one shape.** Portrait: the island grows downward around the punch-hole — camera strip on top, thin slider row(s) below it (264x70dp single, 264x102dp dual in a call) — instead of the 1.3.4/1.3.5 card dropped below the camera as a separate shape. Landscape: the top poni grows into a flush-top 320x44dp volume island (76dp dual) instead of the tall 48x176dp vertical card floating top-centre. Relative sliding and the media + in-call dual sliders are unchanged; shake variants are still exactly System / Dynamic Island / Panel.
- **Privacy dot snug on the LEFT of the camera** (right side is mostly text), compact and expanded, inside the island — never a corner sticker over the header icon and never beside Android's system dot. Landscape offsets it toward the camera side.
- **Landscape poni is back.** Diagnosis: hide-in-landscape was the default, the peek toggle swallowed the poni's compact resting state, and a transient panel (volume/tools) blocked it. Now hiding is opt-in, a landscape notification always lands as the compact top-centre poni (tap to expand, ringing expands first), ongoing activities stay on the shorter side pill at the camera, and the poni width is content-sized instead of mostly empty black.
- **Expanded cards are proportional again:** landscape 340/380/420dp (was 470/560/640, mostly empty right side), short system events like DND 300dp, tighter padding/icon/action rows in both orientations.
- **Morphs no longer cut text or flash empty black:** incoming content fades in late in the spring (its final-size text was clipped by the still-small pill), the outgoing layer holds until then, and the privacy dot no longer blinks mid-morph.
- **Call priority, Wafy's order:** ringing is still highest and exclusive; once answered, an active call drops **below MESSAGE** — a message peek takes the main spot and the call becomes the queue circle/dot, then returns with a polite two-stage transition (peek shrinks to compact first, call morphs back after) instead of snatching the island in one step. Same shrink-first rule when dismissing to the next queued notification.
- **Shake for volume stays alive without opening the app.** Diagnosis: `SCREEN_ON` fires while the keyguard is still locked, so the single refresh there unregistered the sensor and — with swipe/no lock, where `USER_PRESENT` may never come — nothing re-registered it; a rebind also leaked duplicate monitors. Now screen-on retries, `USER_UNLOCKED` is handled, a 30s watchdog re-registers a silently dropped listener (and unregisters if locked/off), and service reconnect cleans up first. Sensor still runs only screen-on + unlocked, no wakelock.
- **Refactor (dead trial-and-error removed, no behaviour change):** landscape vertical volume controllers/box, volume-drop geometry and flag, unused cycleSide/leftSpacer/globalAction wiring.
- **QC gate now carries Wafy's instruction ledger** (`docs/QC.md` §5): every still-valid instruction and every eliminated/replaced one, checked per release — the poni vanishing in 1.3.5 is exactly what that list prevents. 1.3.6 renders: `docs/screenshots/app/qc-136-portrait.png` and `qc-136-landscape.png`, looked at and iterated (dot position, poni width, DND width, side-pill length all fixed from the renders).

## Capsule 1.3.5 (23 Dec 2026): Dual volume slider redesign — thin rows, slim card, QC gate
- **The dual volume slider no longer looks like two fat pills in an oval.** In 1.3.4 each slider was a full 48dp capsule (fill slab with icon and percent inside), and media + in-call stacked into a 260x104dp oval (corner radius = half the height) that covered the UI. Now each slider is a thin Apple-style row — small 18dp icon on the left, a slim 6dp track with a muted fill, percent on the right — inside a slim rounded-rect card below the punch-hole camera: **264x44dp** for media alone, **264x76dp** for media + in-call during a call (radius 20/24dp, never an oval).
- **Panel and landscape match.** The shake panel's vertical sliders and the landscape Dynamic Island sliders use the same thin track (icon on top, percent at the bottom) in 48dp columns instead of 64dp capsule pills; the landscape card is 48/102dp wide and 176dp tall (was 64/136 x 196dp).
- **Relative sliding unchanged** (drag follows the finger's delta from drag start, a tap never jumps the level), now mapped over the drawn track length. Shake variants are still exactly System / Dynamic Island / Panel, the morph still drops below the camera so the punch hole never cuts the card, and the privacy dot sits inside the volume card's top corner, clear of the slider icon and far from the system dot.
- **QC gate (docs/QC.md), permanent from this release:** every changed state (single slider, dual slider, shake panel, landscape, notification peek, call ringing, call active) must be rendered, actually looked at, and pass an explicit proportion/camera/text/icon/privacy-dot checklist before a release is called done — plus a real-notification test on Redroid when available. The 1.3.5 renders are `docs/screenshots/app/qc-135-volume.png` and `qc-135-states.png`.

## Capsule 1.3.4 (23 Dec 2026): Volume pill clears the camera, notifications peek during calls
- **Horizontal volume pill no longer sliced by the punch-hole camera.** The island used to expand around the hole, so the camera cut through the pill's near-white fill. It now morphs **down** into a slimmer **~260x48dp** pill below the camera/status bar (still one morph from the island, relative sliding unchanged), and the fill is a muted grey on island-black instead of a glaring white slab. The panel's vertical pill was checked too: panel content already starts below the camera, so it was never cut.
- **Rain alerts actually fire.** The old rule only alerted for rain starting in 1-45 minutes while it was not yet raining, but the update job runs every 45 minutes: rain starting just after a check was already falling (and suppressed) by the next check, so no alert ever appeared — neither potential rain nor rain itself. Now the window is 60 minutes, already-raining alerts too, and a >=70% hourly rain probability in the next hour counts as potential rain; still at most once per 2 hours.
- **Shake-for-volume variants are exactly System / Dynamic Island / Panel**, and the Dynamic Island slider follows the island's orientation: horizontal below the camera in portrait, vertical in landscape (matching the vertical side island) instead of a horizontal pill floating over it.
- **Landscape side pill is proportional again.** It was a fixed 140-180dp stretch with a small icon and timer stranded at the ends and empty black between. Length is now just camera gap + one content slot each side of the hole (icon above the camera, timer/text below), per kind — roughly 104-144dp depending on the activity and camera size.
- **Privacy dot moved inside the island.** Expanded, it sat at the card's top-right corner directly under Android's own green system dot — an ugly double dot. It now sits at the expanded card's top-left inside the black island (compact keeps it at the pill's right end), far from the system dot.
- **Two volume sliders during a call.** Media and in-call volume are separate: the media slider (speaker icon) is always there, and a second in-call slider (phone icon) joins it only while a call is active — side by side in the panel, stacked under the horizontal pill. Both relative-sliding; previously one slider silently switched stream, so the other volume was unreachable.
- **Notifications surface during an active call.** Before, any call locked the main spot and filtered notifications out of the island entirely — during a long call, Discord/WhatsApp messages never appeared. Now a **ringing** call still owns the island completely, but during an **active** call important notifications (messages, short system events) peek briefly — expanded in portrait, compact poni in landscape while the call stays on the side pill — then the island returns to the call. A fresh peek can replace the previous one, generic notifications join the **queue circle beside the call**, and tapping the circle swaps to the waiting notification and back.

## Capsule 1.3.3 (23 Dec 2026): Hotfix — island dead on Galaxy A51 after 1.3.2
- **Fixed: accessibility service crashed on start, island never appeared.** The 1.3.2 cached/prewarmed tools panel reuses one volume-pill view; when the panel cache rebuilt (weather/agenda info landing after attach), the pill was still a child of the previous panel, so addView threw "The specified child already has a parent" inside the prewarm, the process died, and Android marked the service crashed — Capsule stayed listed as enabled but was never bound again. The pill (and the cached panel / horizontal pill) is now detached from its old parent before reuse, prewarming can no longer crash the service, and overlay attach failures fail soft instead of killing the service.
- **Setup status is honest now.** Capsule distinguishes Accessibility **off**, **on but stopped** (listed in Settings, service not running — e.g. after a crash or force-stop), and **running**. The Island tab shows "Accessibility stopped" with a tap straight to Accessibility settings ("switch Capsule off and on again") instead of claiming setup was done or sending you to background/battery settings; onboarding shows the same state as "Restart". Previously the enabled-services list alone was trusted, so a dead service still read as "on".

## Capsule 1.3.2 (23 Dec 2026): Lag audit — faster flick, smoother morph, compact panel, relative sliding, new logo
- **New logo:** Wafy's chosen blue glass pill with a wave on white replaces the plain black pill as the adaptive launcher icon (all densities, circle/squircle safe, with a monochrome silhouette) and in the README.
- **Flick responds ~3x sooner:** the accelerometer now samples at **50 Hz** (was 25 Hz) and the tilted-hold confirmation is **~40 ms** (was 3 samples ≈ 120 ms), so flick-to-panel latency drops from ~120–160 ms to ~40–60 ms. Walking/pocket guards are unchanged or stronger: the movement baseline now rises fast and decays slowly (walking sway can't dip under the quiet gate between steps) and the roll hold must begin within 260 ms of the flick starting (sway takes ~300 ms). Cooldown unchanged; sensor still only listens screen-on and unlocked.
- **Morph without per-frame layout:** the island's window and view layout are now set **once per morph** (target size + overshoot slack) and shrink to the exact target at settle; each spring frame only moves the pill's clip, outline and translation. Before, every frame mutated three layout params, called requestLayout three times and resized both windows (with a string-key dedupe allocating per frame). Queue circles likewise reserve their width once and recentre the pill by translation; the landscape side pill morphs by clip too. No string/array allocation in the morph or slider draw paths. This is aimed at entry-level phones (Galaxy A51), not just flagships.
- **Compact shake panel:** the info+slider row shrinks **252dp → 196dp**, the vertical slider layout **92dp → 64dp** wide, panel padding 16dp → 12dp and tool icons **48dp → 42dp**. Weather/agenda info stays on the left, the vertical slider on the right.
- **Horizontal pill is part of the island:** the separate floating window (340x92dp under the island) is gone — the island itself morphs into a slim **~280x56dp** horizontal pill containing the slider, and shrinks back after 4 untouched seconds or on another flick. The three-way setting is unchanged: **Panel** (default) / **Horizontal pill** / **System slider**.
- **Relative sliding:** both sliders now follow the finger's **movement from where the drag started**, not the finger's absolute position. At 70% volume, touching at the 100% spot and sliding to the 60% spot lands at **30%** (70 − 40), and a plain tap never jumps the volume. Unit-tested mapping with clamping to 0–100%.
- **Panel opens on the first frame:** the tools panel view is cached and prewarmed (after attach, settings change and weather/agenda load) instead of being rebuilt synchronously (removeAllViews + full rebuild) on every open; a refresh no longer forces a panel rebuild either.

## Capsule 1.3.1 (23 Dec 2026): Shake opens the panel, faster motion, new logo
- **Shake opens the tools panel (new default):** the sideways flick now morphs the island open into the one-page panel instead of springing a standalone pill at the screen edge (which read as the system slider). **Weather and agenda info stack on the left** — nothing there needs a tap — and the **vertical volume pill sits on the panel's right**, with the tool grid shifted right below it: everything you slide or tap is on the right side. Drag or tap the pill (speaker + percent inside, haptic tick per step, media stream or call stream in a call); the panel shrinks back after 6 untouched seconds, or flick again to close it. Long-press opens the same panel.
- **Volume slider style** (**Settings → Behaviour → Shake**) is now **Panel** (default) / **Horizontal pill** / **System slider**. A 1.3.0 "Vertical pill" choice becomes Panel; horizontal and system choices carry over.
- **Faster, front-loaded motion:** the settings motion language goes from 380 ms to **240 ms** on a front-loaded Apple-style ease-out curve — **cubic-bezier(0.22, 1, 0.36, 1)**, most of the travel up front, gentle landing, no overshoot — for tab switches, the navbar pill, segmented thumbs, sheets and page transitions. Island/panel morph spring is quicker too (response 0.42 s → 0.34 s, damping 0.80 → 0.86). Responsiveness audit fixes: tab taps now animate on the first frame instead of rebuilding the page synchronously first (and the page no longer rebuilds twice on open), the navbar pill no longer snaps mid-glide on layout passes, segmented pickers only cross-fade the two labels that change, and interpolators/typefaces are cached instead of allocated per animation.
- **New logo:** a black horizontal pill with the camera dot inside it, centred on white — adaptive launcher icon (circle/squircle safe) and README.

## Capsule 1.3.0 (23 Dec 2026): Volume pill, your way — vertical, horizontal, or system
- **Volume slider style (new setting):** **Settings → Behaviour → Shake → Volume slider style** now offers three choices — **Vertical pill** (new default), **Horizontal pill**, and **System slider**. Your choice is saved and included in backup/restore; if you had picked System slider in 1.2.0, that choice carries over.
- **Vertical pill:** the flick springs a slim full-capsule pill in at the **right edge** of the screen, clear of the middle. The fill rises from the bottom as volume grows, the speaker sits inside the pill, a small percent sits at the top, and the whole right-edge column is touchable — drag up/down or tap a spot, with a haptic tick per step. It shrinks away after 4 untouched seconds (tap elsewhere to dismiss it sooner).
- **Horizontal pill:** the same capsule, lying flat under the island, fill growing from the left — a cleaner take on the 1.2.0 island slider, which is gone.
- **System slider** keeps Android's own volume panel, exactly as before.
- Both pills control the media stream, or the call stream while you are in a call, follow hardware-button changes while open, and spring in/out with the same soft morph as the island. If a ringing call owns the island (or the island is off), the flick falls back to the system panel.

## Capsule 1.2.0 (23 Dec 2026): Island volume slider, one-sided flick, smoother settings
- **Island volume slider (new, default):** the sideways flick now morphs the island open with its own volume slider — speaker icon, drag or tap to set the level, percent readout, a haptic tick per step, and it shrinks back after a few untouched seconds. It controls the media stream, or the call stream while you are in a call. Prefer the system panel? **Settings → Behaviour -> Shake → Volume style -> System slider** keeps the old behaviour. If a ringing call owns the island (or the island is off), the flick falls back to the system panel.
- **Flick sideways, one hentakan:** detection now matches the MacroDroid gesture — phone upright, one fast tilt to ONE side (usually left, right-hand grip) and hold briefly. No wiggle back and forth: a quick roll past ~22 degrees on Light (28 Normal, 36 Hard) with a sharp lateral jerk fires it, and Light is truly light. Walking sway, bumps, slow tilts and pocket use still do not trigger; cooldown unchanged. The old flick-out-and-back still works too.
- **Outline setting:** **Settings → Look and fit → Outline** turns the hairline edge highlight on or off (on by default, as before) across the portrait pill, landscape poni, queue circles and side pill.
- **Fixed: selected picker text was invisible.** In Haptics, Sensitivity and every other segmented picker the raised thumb drew over the selected label (its elevation outranked child order), hiding the text; the dark thumb was also darker than its track. Labels now sit above the thumb, the dark thumb is a proper mid-grey, and selected text is readable in light and dark (screenshot-tested). Inbox filter chips got explicit selected colours too.
- **Smoother settings animation:** one motion language everywhere — 380 ms on a soft iOS-style ease-out curve, no overshoot bounce — for tab switches, the navbar pill, segmented thumbs (which now actually glide in place instead of the page rebuilding), page transitions and bottom sheets (which no longer run two competing animations). Nothing feels slower; it just lands gently.
- New settings (volume style, outline) are included in backup/restore; old backups restore as before.

## Capsule 1.1.0 (23 Dec 2026): Floating pill, quieter settings, updates, gentler flick
- **Floating pill navbar:** Island · Plugins · Settings now float in a detached capsule above the bottom edge, with a springing selection pill, soft shadow and hairline edge. Content scrolls underneath with clearance so nothing hides behind it.
- **Slide-up sheets:** every picker, confirmation and prompt (including backup/restore and update prompts) is now a bottom sheet card with drag handle and swipe-to-dismiss, not a centre popup.
- **Settings overhaul:** one design system everywhere — inset grouped lists, consistent spacing/radius/typography, system colours with dark/light following the system, one switch/slider/segmented-picker/row shape across Settings, Behaviour, Look, Tools editor, Calendar/Weather plugins, Backup and About. Explanatory text cut drastically: short labels, at most one short line where truly needed.
- **Built-in update checker:** checks GitHub Releases (`mahdiwafy/capsule`) at most once a day when the app opens, plus **Check for Updates** in Settings → About. A newer version shows an in-app notice, a Settings badge and a notification. Download starts only when you tap; the APK (`Capsule-<version>.apk`) is verified for package, version and signing certificate before Android's installer opens — never a silent install. **Automatic Updates** toggle in About; no release yet (404) is handled quietly.
- **Flick for volume, recalibrated:** one light sideways flick now shows the volume panel — the old two-peak shake (2.3 g even on Light, hard enough to rattle camera OIS) is gone. Detection uses linear acceleration + jerk + direction reversal, rejects walking (vertical bobbing, continuous motion) and single bumps, and still listens only while the screen is on and unlocked. Light is truly light, Normal is an easy flick, Hard stays deliberate.
- All settings, backup/restore and plugin behaviour are unchanged underneath; backups from 1.0.0 restore as before (the Automatic Updates toggle is included, update-check cache is not).

## Capsule 1.0.0 (23 Dec 2026): Capsule begins
Capsule is now its own app, grown from a heavily modified fork.
- **New package name:** `com.mahdiwafy.capsule` (was `com.ajit.dynamicisland`). Install fresh, grant permissions again, then restore your settings backup from the old app — backups made before 1.0.0 restore fine.
- **Versioning reset:** Capsule versions start at 1.0.0 with semantic versioning (see README). The old build numbers (poni2–poni34) are retired.
- Everything from the poni series is included: landscape notch for notifications with the ongoing pill at the camera, call priority with Answer pill, spring morphing, sticky activities with queue circles, internal Calendar and Weather plugins, Indonesian payment detection, per-gesture haptics, one-page tools panel with weather and agenda, shake for the system volume slider, full settings backup/restore, and battery work throughout.

---

## Upstream history (Dynamic Island by Ajit Kumar Pal)

## 2.4.2 (12 Dec 2026): The island stays put, and a slimmer pill
Fixes from [issue #5](https://github.com/ajitpal/dynamic-island-android/issues/5) (Redmi Note 14, Android 15) and [issue #3](https://github.com/ajitpal/dynamic-island-android/issues/3) (Galaxy S24 Ultra, Android 17).
- **Fixed: the island jumped sideways and back when you tapped, expanded or closed it** (and when something new came in). The island's window was moved and resized on every change, and Android showed the old picture in the new place for a frame before it redrew: a shiver or flicker. The island is now drawn in a window that never moves sideways (only its height changes, from the top), and an invisible window the size of the island takes the touches and hands them on, so the status bar around the island still works as before.
- **Fixed: the island redrew itself every time an app re-posted its notification with a picture.** Apps send a new copy of the same picture with each update (recorders, downloads, navigation), and the island treated each copy as new. It now compares the picture itself.
- **The island only asks Android to move or resize its window when something actually changed**, instead of on every update.
- **Thinner pill:** Settings → Look and fit → **Height** now goes down to **40%** (was 60%), and the pill can get as thin as the camera hole plus 1 dp on each side (was 2 dp). It can't be thinner than the camera hole, because it's drawn around it.

## 2.4.1 (2 Nov 2026): No more flicker, and recording timers that stop
Fixes from [issue #2](https://github.com/ajitpal/dynamic-island-android/issues/2) (Galaxy S24 Ultra, One UI 9).
- **Fixed: the island flickered when several things were running.** Apps that update their notification every second (screen recorders, downloads) moved to the front with every update, so with two or three activities the island and the circle beside it kept swapping. Activities now keep their place; only something new that pops the island (a new message, an incoming call) comes to the front.
- **Fixed: the card redrew itself on every update.** The island and its expanded card now redraw only when something you can see changes (text, progress, buttons, artwork), not every time an app re-posts the same notification.
- **Fixed: a screen-recording timer could keep running after the recording stopped.** The REC timer now counts only while the recorder's notification shows a running clock (a "saved" notification no longer restarts it), and every 15 seconds the island checks its items against the notifications that still exist and clears any left behind.

## 2.4.0 (2 Nov 2026): Info pill and pop-up size
- **Info pill when idle** (requested in [issue #1](https://github.com/ajitpal/dynamic-island-android/issues/1)). Settings → Look and fit → **When idle** now has three choices: **Info Pill**, **Camera Only** (the invisible island, still the default) and **Hidden**.
  - The info pill stays as a small pill when nothing is running, with one item on each side of the camera. Choose each side: **Time**, **Battery** (bolt and green while charging, red at 15% or less), **Date**, **Next Alarm** (within 24 hours), **Unread Notifications**, **Network** or Nothing. Time and battery by default.
  - It keeps itself up to date, works with your theme, width, height and roundness, and steps aside as soon as something runs. Long-press it for your tools and swipe down for the Inbox, as before. TalkBack reads it ("9:41, Battery 84 percent").
  - No new permission; the app is still offline.
- **Pop-up size:** Settings → Look and fit → **Pop-ups**: width (**Narrow**, **Standard** or **Wide**) and **Larger text in pop-ups**. How long a pop-up stays open is still under Behaviour → Preview time.
- The "Show the idle pill around the camera" switch in Behaviour moved into **When idle** (Hidden is the same as turning it off).

## 2.3.0 (31 Oct 2026): Scanner
- **New Scanner module 1.0.0.** Scan codes and documents from the island, without Google ML Kit and without internet.
  - **Scan Code** (island tool, tile or app): point the camera at a QR code or barcode (QR, Data Matrix, Aztec, PDF417, EAN/UPC, Code 128/39, ITF), or choose a photo. As soon as it's read, the camera closes and the island shows what it is, with the right buttons:
    - **Links:** the address is shown first, then **Open**, Copy, Share.
    - **Wi-Fi:** **Join** through Android's own "Save network" sheet, or Copy Password (copied as sensitive, so it doesn't show in the clipboard preview).
    - **UPI payments:** shows who you're paying (name and UPI ID) and the amount, then **Pay** opens your UPI app, where you confirm.
    - Phone numbers, email, SMS, map locations, contact cards (vCard, MECARD) and product barcodes (Search).
  - **Scan Document:** take photos (or choose them), check the page corners it finds (drag them if they're off), choose **Color**, **Grayscale** or **Black & White**, add more pages, then **Save** one PDF to **Documents › Dynamic Island**. The island shows **Document Saved** with Open and Share.
  - **Scanner screen:** your recent codes (tap to act on one again, Clear to forget them) and saved PDFs (touch and hold to share or delete).
  - Codes are read on the phone (ZXing) and pictures aren't kept. Camera permission only; **no internet permission**.
- The island lists Scanner under **Modules → Get more**; nothing else in the island changed.

## 2.2.1 (31 Oct 2026): Uninstalling and updating modules work properly
- **Fixed: Uninstall in a module's ⋯ menu did nothing.** Since Android 9, an app needs the "request uninstall" permission before Android shows its uninstall confirmation, and the island didn't have it, so Android ignored the tap. The island now has it (you still confirm every uninstall in Android's own dialog), and if the confirmation can't open, App info opens with its Uninstall button.
- **Fixed: a module stopped working in the island after it was updated.** When a module is updated, Android cuts the island's connection to it. The island kept the dead connection and never connected to the new version, so the module showed "Connecting…" and its tile, cards and shortcuts were missing until the island restarted. The island now drops that connection and connects to the updated module straight away (and the same after an uninstall).
- **Module updates show in Modules.** When the Updater finds updates, the Modules tab shows "N Updates Available" at the top with **Update All**, and "Update available" on each module's card. Both open the Updater, which downloads, checks and installs them as before.
- **Updater 1.2.0** shares the updates it found with the island (read-only, only the island can read it).

## 2.2.0 (31 Oct 2026): Weather & AQI
- **New Weather & AQI module 1.0.0.** The weather and India's air quality index in your island.
  - **Tile** on the Island tab: temperature, sky, AQI and rain coming. The **Weather** island tool pops the weather open for a few seconds. **Keep in the Island** (off by default) shows the temperature and AQI beside the camera all the time.
  - **Alerts** in the island: **rain due within 45 minutes** (at most once every two hours), and when the air turns **Poor (AQI 201+)** or gets worse (once per level per day). Each can be turned off.
  - **India's AQI on the CPCB scale** (Good, Satisfactory, Moderate, Poor, Very Poor, Severe), with what each level means and the main pollutant. It's calculated the way CPCB does it, from PM2.5, PM10, NO₂, SO₂, O₃ and CO, using 24-hour averages (8-hour for O₃ and CO). The inputs are **model estimates** for your area (Copernicus CAMS, about 45 km), not a monitoring station's readings, and the app says so.
  - **The Weather screen** (laid out like the iPhone Weather app): big temperature, today's high and low, feels-like, rain coming, air quality and the next 12 hours, with °C or °F.
  - **Place:** **Current Location** (approximate, checked only while the Weather screen is open, never in the background) or **Choose City**. Only the place, rounded to about 1 km, is sent to Open-Meteo, with no account or ID. Updates every 30 minutes while the module is on; turning it off in Modules stops all downloads.
  - Weather and air-quality data from **Open-Meteo.com** (CC BY 4.0) and the **Copernicus Atmosphere Monitoring Service**.
- The island lists Weather & AQI under **Modules → Get more**; nothing else in the island changed.

## 2.1.0 (31 Oct 2026): Screen Recorder
- **New Screen Recorder module 1.0.0.** Record your screen from the island, like Control Center's screen recording on an iPhone.
  - **Start** with the **Record screen** island tool, the tile on the Island tab or the app. Android asks each time what to record (the whole screen, or a single app where Android offers it).
  - A **3-2-1 countdown** in the island (can be turned off), then a **red REC timer** with **Pause** and **Stop**, in the island and in the notification. Tap Record screen again to stop.
  - **Sound:** none, the **microphone**, the **phone's own sound** (from apps that allow it; calls and protected videos can't be recorded), or **both mixed**. Any sound option asks for microphone access once; if you say no, it records without sound and tells you.
  - **Quality:** 720p, 1080p or full resolution at 30 or 60 fps. If the phone's video encoder can't handle full resolution, it records at the largest size it can.
  - **Saved** as MP4 to **Movies › Dynamic Island**, so it shows in your gallery. A **Saved** card in the island has **Play** and **Share**, and the module's screen lists your recordings (touch and hold to share or delete).
  - Stopping from Android's own controls (where your phone shows them) saves the video too. Pausing leaves no gap: the video plays straight through.
  - **No internet permission.** Videos never leave the phone unless you share them.
  - Note: the island's REC timer is on screen, so it's in the video too.
- **Fixed: a module's recording could show twice.** A connected module's ongoing notification (for example Meeting Notes while recording) also appeared as a second timer next to the module's own card. The island now leaves those to the module's card.
- The island lists Screen Recorder under **Modules → Get more**; nothing else in the island changed.

## 2.0.0 (31 Oct 2026): Three at once, and an open module ecosystem
- **Three activities at once.** When several things run together (a recording, a delivery and a live score, say), the island shows one and the small circle beside it shows the next, with a **+1** badge for each one behind it. This keeps Apple's two-shape look while showing that more is running.
  - **Tap the circle** to switch: what's in the circle moves into the island, and the next one moves into the circle. Taps go through every activity and wrap around.
  - **Touch and hold the circle** to see them all in a list ("3 Activities"), with the one in the island marked. Tap a row to switch to it and open its card.
  - **A new call always takes the island back**, even if you switched to something else; you can still switch away from it.
  - TalkBack reads the circle as "Switch to Delivery. 1 more activity. Touch and hold to see all".
  - Try it: **Island → Try it → Three at once**.
- **Modules from other developers appear without an island update.** The module list (**Modules → Get more**) is now also published on the website, signed with the Dynamic Island release key. The **Updater 1.1.0** fetches it with its daily check, and the island checks the signature against its own key before using it, so a newly approved module shows up, and is trusted as an approved developer, within a day. The island still has no internet permission, and without the Updater the list that comes with the app is used. **Get more** says when the list was last updated.
- **Developer site:** [ajitpal.github.io/dynamic-island-android/sdk](https://ajitpal.github.io/dynamic-island-android/sdk/) with an SDK overview and quick start, API version history, the module guide, the AI-agent guide, an **API reference generated from the SDK source** on every push, and a **module catalogue** page with search, permissions, privacy notes and certificate fingerprints. New issue forms to ask about a module or report a listed one.
- **Obtainium:** an **Add to Obtainium** link on the website installs the island and keeps it updated straight from GitHub Releases.
- **SDK 2.3:** `SignedCatalog` (the signed catalogue format the island and the Updater share). No changes for existing modules; keep `compact` text short, since a module's card may now sit in the circle or behind the badge.
- **Not doing: IzzyOnDroid.** Its inclusion policy rejects apps written with AI tools and apps that integrate LLMs, so the planned listing is dropped.
- Modules: **Updater 1.1.0** (catalogue download and a read-only provider only the island can read). The other modules are unchanged.

## 1.11.0 (28 Oct 2026): Meeting Notes in Hindi and Hinglish, and importing audio files
- **Meeting Notes 1.4.0 understands Hindi and Hinglish.** Pick **English**, **हिन्दी (Hindi)** or **Hindi + English (Hinglish)** under **Language**. Hindi is written in Devanagari and English words stay in Latin letters, the way people actually mix them ("कल तक presentation ready करनी है"). Notes and action items are written in English, and action items are found in Hindi too ("भेज दूंगा", "करना है").
  - **Live, when your phone can:** if Android's own on-device speech recognition has Hindi (Android 13 or later, often a one-time language download that Meeting Notes offers to start), you get live captions in the island, like English.
  - **Otherwise with the new Speech Pack**, after the recording: the island shows "Transcribing…" with progress and a Stop button, and the transcript appears line by line. You can also choose **Use Speech Pack for Hindi** if it's more accurate on your phone.
  - If neither is set up, Meeting Notes says so and shows what to do instead of recording audio it can't transcribe.
- **Import Audio File…** in Meeting Notes: transcribe a recording you already have (voice note, call recording, meeting audio: MP3, M4A, WAV, OGG, FLAC, AAC) in the chosen language. Imported meetings get playback, AI notes and Ask, like recorded ones.
- **New Speech Pack module 1.0.0:** Hindi and Hinglish speech-to-text on your phone with Meta's **Omnilingual ASR** (two models: **Standard**, 365 MB, and **Best**, 1.0 GB). It downloads one model once from Hugging Face, checked against a fixed checksum, and then works offline. Its screen has **Try It** (pick an audio file and watch the transcript appear) and shows which apps used it. Only apps signed with the Dynamic Island key can use it.
  - **How it was chosen:** on 40 Hindi test recordings (Google's FLEURS set), measured on a computer with the same model files: Standard got about 18% of words wrong, Best about 10%, while Whisper Small (the first plan) got about 78% wrong and often repeated itself. So Whisper was dropped. These numbers are from clean read speech; real meetings will be harder.
  - **Safer output:** the Speech Pack only writes Devanagari, Latin letters, digits and punctuation (the model otherwise sometimes switched to Urdu or Gujarati script), splits audio at pauses using Silero voice detection, and retries a quiet or mixed-volume stretch that came out empty.
- **Meeting Notes screen redesigned** like the rest of the app: status, Record, Language, Import, English speech model, AI notes and saved meetings (which now show the language).
- **SDK 2.2:** `SpeechClient` / `SpeechContract` for first-party apps to transcribe a file with the Speech Pack (lines stream back with timestamps; one job at a time; busy and cancel like the AI Engine).
- The island app is unchanged apart from listing the Speech Pack under **Modules → Get more**; it still has no internet permission.

## 1.10.1 (28 Oct 2026): AI that answers, or tells you why
- **AI Engine 1.3.0 fixes "Loading the model…" forever.** The engine runs one request at a time, and in earlier versions it waited for the model with no time limit. If one load or answer never finished on a phone, every later request, and even switching models, queued behind it for good. Now:
  - **Every wait has a limit:** loading (longer the first time, while the model is prepared), the first word, gaps between words and the whole answer. You get a clear message instead of an endless wait.
  - **It recovers by itself:** if the AI runtime doesn't respond, AI Engine tells every app that's waiting, then restarts so the next try starts clean.
  - **Prepared models are handled safely:** the first load of a model writes a "prepared" copy about the size of the model. AI Engine now checks there's room first, keeps it in app storage (Android no longer deletes it to free space), and removes a copy left half-written by a load that timed out or closed the app.
  - **Diagnostics** on the AI Engine screen: **Test AI Engine** (shows each stage with seconds), **Copy Report** (phone, chip, memory, storage, models, recent runs and the engine's own log lines, which stay on your phone unless you share them), **Clear Prepared Models** and **Restart AI Engine**. Recent runs show how long loading and answering took.
- **AI Engine screen redesigned** like the rest of the app: model list with checkmarks, download progress, Try It with live stages, Diagnostics, Gemini Nano and Used By.
- **Catch Me Up reads small models' answers better:** headings written inside bullets or in bold, and doubled bullets (seen with Qwen3 0.6B), no longer end up in the summary.
- Verified on a computer with the same LiteRT-LM 0.18.1 runtime and the exact model files: Qwen3 0.6B and 1.7B load and answer, and every time limit, cancel and recovery path behaves as intended.

## 1.10.0 (28 Oct 2026): Software Update
- **New Updater module** keeps Dynamic Island and every module up to date from GitHub Releases. It's the recommended first module (listed first in **Modules → Get more**) and switches itself on when installed, like the other first-party modules.
  - **Software Update** screen, like on an iPhone: what's installed, what's new, **Update All**, and a download bar for each app. Also in **Settings → Software Update**, as a tile on the Island tab and as an island tool.
  - Checks **once a day** (you can turn **Check Automatically** off). When a new version is out you get one notification and one island card per release.
  - **Nothing installs on its own:** you tap Update, then Android asks you to confirm each app. Modules update first, then the island, then Updater itself.
  - **Safe:** an update is installed only if its SHA-256 matches the release, it's signed with the same key as the app on your phone and with the Dynamic Island release key, and its package and version are the expected ones. If the installed copy was signed with another key (for example a test build), it tells you instead of failing silently.
  - **Your choice:** turning Updater off in **Modules** stops every check (the island now tells modules when they're turned on or off). Uninstall it any time.
  - **The Dynamic Island app still has no internet permission;** only the Updater talks to GitHub, and only to read which versions exist and to download what you choose.
- **Releases** now include `update.json` (versions, file names, checksums) generated by CI.
- **SDK 2.1:** `IslandContract.ACTION_MODULE_STATE` tells a module when it's turned on or off; AI API 2 (progress, busy) is documented.

## 1.9.2 (28 Oct 2026): Catch Me Up that shows its work, one AI request at a time, and an on/off switch
- **Fixed: Catch Me Up could sit on "Summarising…" forever.** If the AI Engine didn't answer the connection, or its process stopped before replying, nothing ever told the app. Now a connection that doesn't answer within 15 seconds ends with a clear message ("AI Engine didn't respond. Open the AI Engine app once, then try again").
- **Catch Me Up shows what it's doing**, step by step with checkmarks and a timer: Gathered 23 notifications → Load Qwen3 1.7B → Read them → Write summary. The summary streams in as it's written, in two sections (Needs Attention, Everything Else), with **Mark All as Read**. It's a proper sheet now: **Cancel** while it works, **Done** when it's finished. In the island the card shows the current step and seconds, with **Cancel**.
- **One AI request at a time.** Tapping Catch Me Up while it's running shows the running one instead of starting another. If Suggest replies or another app (for example Meeting Notes writing notes) is using the AI Engine, you get "AI Engine is busy with Meeting Notes. Try again when it's finished." with **Try Again**, instead of a silent wait.
- **Faster:** notifications are grouped by app (at most four per app, plus "and N more", repeats removed), so the model has about half as much to read. If nothing changed since the last catch-up, the last summary appears instantly.
- **On/off switch:** turn Dynamic Island off and on at the top of the Island tab and Settings, or with the new **Dynamic Island** Quick Settings tile. Off hides the island immediately; your Inbox keeps collecting notifications.
- **AI Engine 1.2.1:** reports progress (waiting, loading the model, reading, writing), names the app it's busy with, and supports "don't queue" requests. Older apps keep working. Install it together with the island update.

## 1.9.1 (28 Oct 2026): fix for the Modules tab freezing
- **Fixed:** opening the **Modules** tab with a module installed made the app stop responding ("Dynamic Island isn't responding"). Showing the tab rescanned the installed modules, and every rescan looked like a change because each module's icon was loaded again as a new object, so the tab refreshed and rescanned over and over. Icons are now kept per installed version, the tab never rescans while drawing, and back-to-back refreshes are merged. A unit test reproduces the loop.
- Modules are unchanged; keep Meeting Notes 1.3.0, AI Engine 1.2.0, Calendar 1.1.0 and Automation Bridge 1.1.0.

## 1.9.0 (28 Oct 2026): A new home for the island, module shortcuts, and modules from other developers
- **Redesigned app, following Apple's Human Interface Guidelines:** three tabs, **Island** (status, your Inbox, module tiles, your tools, the pinned note, "Try it"), **Modules** and **Settings**, with inset grouped lists, larger touch targets, text that follows your font size, and full light and dark themes. A 3-step **welcome** walks new users through permissions and keeping the island running.
- **Module shortcuts:** every module card on the Modules tab shows that module's direct links. For example, Meeting Notes has **Record**, **Recordings** and **Ask last meeting**, and AI Engine has **AI Engine** and **Try AI**. A ⋯ menu offers Settings, Permissions, Hide/Show app-drawer icon, Add/Remove tools, Turn off and Uninstall.
- **Module tiles on the Island tab:** modules can show one line of status with up to two buttons ("Weekly sync · notes ready · Record · Recordings", "Qwen3 1.7B ready").
- **Long-press a module tool in the island** for a card with that module's shortcuts and **Open · Manage · Remove**.
- **Hide a module's icon from the app drawer** (it stays reachable from the island). Icons stay in the drawer by default.
- **Get more modules:** a catalog of listed modules in the Modules tab and on the website (bundled with the app; the island still has no internet permission).
- **Accessibility:** TalkBack labels throughout, heading navigation, pop-ups stay up longer when Android's "Time to take action" asks for it, and "Remove animations" turns off the island's bounce.
- **Modules from other developers, built with AI coding agents:** the module SDK is on JitPack (`com.github.ajitpal.dynamic-island-android:module-sdk`), a standalone [module template](templates/module-template) with signed-release CI, an [agent guide](docs/modules/AGENT_GUIDE.md) plus `AGENTS.md` / `CLAUDE.md` for Claude, Codex and others, and listing through a catalog pull request that a review workflow checks automatically (signature, permissions, package, without running submitted code).
- **SDK API 2:** `IslandTile`, `mainActivity`, launcher-icon toggle (`.Launcher` activity-alias), module-level commands. API 1 modules keep working.
- **Modules updated:** Meeting Notes 1.3.0, AI Engine 1.2.0, Calendar 1.1.0, Automation Bridge 1.1.0 (shortcuts, tiles, drawer-icon toggle).
- **Docs that stay current:** README and website sections are generated from `docs/features.json`, app screenshots are rendered from code in CI, and the website now deploys from GitHub Actions with a changelog page. Tagged releases build signed APKs in CI ([docs/RELEASING.md](docs/RELEASING.md)).

## 1.8.0 (28 Oct 2026): Gemini Nano, ask your meetings, catch up from the island
- **Gemini Nano (optional, on supported phones):** Meeting Notes can use the Gemini Nano model built into some recent phones (Android AICore), with nothing to download. Android only lets the app on screen use it, so it's used while Meeting Notes is open and the AI Engine takes over in the background or if Nano refuses. Off by default; the switch only appears on phones that have Nano. AI Engine shows whether your phone has it, can ask Android to download it, and can test it.
- **Ask about this meeting:** type a question on a meeting's page ("What did we decide about the budget?"). The answer comes from the notes and the most relevant parts of the transcript, cites timestamps you can tap to jump the player there, and is saved with the meeting (and included when you share).
- **Catch me up in the island:** a new island tool summarises your unread notifications right in the island (needs Smart Inbox and AI Engine; hidden on the lock screen), with Open Inbox and Mark read.
- New `:modules:nano` library; the island app itself still has no internet permission.

## 1.7.1 (27 Oct 2026)
- **New modules are ready to use straight away:** a module from the same developer as the island (signed with the same key) is switched on when you install it, its tools (e.g. **Record meeting**) are put on the first page of your island tools, and the island tells you. Modules from other developers still wait for your approval and get a "Review" glimpse.
- **Modules screen:** an on/off switch for each module tool ("Show Record meeting in island tools"), and "Add new modules automatically" to turn this behaviour off. Removing a tool is remembered; it won't be added back.

## 1.7.0 (27 Oct 2026): On-device AI
- **AI Engine module** (new add-on app): a small language model that runs on your phone with Google's LiteRT-LM. Pick **Qwen3 0.6B** (fastest), **Qwen3 1.7B** (recommended) or **Gemma 4 E2B** (best, large). Models download once from Hugging Face (pinned versions, SHA-256 checked, resumable), then everything works offline. Optional GPU. A "Try it" box shows the speed on your phone.
- **Meeting Notes 1.1: AI notes.** After a recording, notes are written automatically: **summary, decisions, action items, open questions**, plus a title. Templates: Meeting, Stand-up, 1:1, Call / interview, Lecture. Long meetings are summarised in parts and merged. Progress shows in the island with Cancel; "Notes ready" opens them. Rewrite with another template anytime; notes are included when you share.
- **Smart Inbox (opt-in, off by default):** "✨ Catch me up" in the Inbox summarises unread notifications; **✨ Suggest replies** in the island's reply field offers three short replies. Text goes only to the AI Engine on your phone; OTP codes are masked first.
- **SDK:** `AiClient` / `AiContract` for first-party apps to use the AI Engine (certificate-pinned both ways).
- Build: Kotlin 2.4. CI: works even when `gradlew` loses its executable bit (commits from Windows); builds, tests and lints every module.

## 1.6.0 (27 Oct 2026): Meeting Notes (English)
- **Meeting Notes module** (new add-on app): tap **Record meeting** in your island tools; the island shows a red REC timer, live captions and Pause / Stop. The English transcript is made **on the phone** by [Moonshine](https://github.com/moonshine-ai/moonshine) (MIT). Choose the **Small** (more accurate) or **Tiny** (lighter) model; it downloads once, then everything works offline.
- Saved meetings: playback, tap any line to jump there, **possible action items** (simple rules, clearly labelled), rename, share, copy, delete. Audio is kept as small AAC files (about 14 MB per hour) in the module's private storage.
- **SDK:** a tool, a card tap or a card button can now open one of the module's screens (`ModuleTool(activity = …)`, `tapActivity`, `activityAction`). Android only lets the microphone start from a visible screen, so this is how a module starts recording from the island.
- **SDK:** new `com.ajit.dynamicisland.permission.HOST` signature permission, held only by the genuine island app. Modules protect the screens the island opens with it, so no other app can, for example, switch the microphone on.
- Island app 1.6.0 (needed for the above).

## 1.5.0 (27 Oct 2026): Modules
- **Module platform:** add-on apps extend the island through a small SDK (`:module-sdk`, AIDL + Bundle contract). Modules send cards (title, text, icon, countdown, progress, up to 3 buttons, reply field) and add tools; the island draws everything in your theme.
- **Modules screen:** see each module's developer, verification status, permissions and certificate; approve, disable, open settings, uninstall.
- **Trust model:** modules pin the island's certificate; the island checks each module's certificate and caller UID; approved third-party developers via `signature|knownSigner` allow-list; Developer mode for unverified modules.
- **Automation Bridge module:** Tasker / MacroDroid / adb → island cards (secret-key protected); two island tools that trigger automations; reply and button events back.
- **Calendar module:** next-meeting countdown, pop-up at T-5 min with one-tap Join (Meet, Zoom, Teams, Webex), progress during the meeting. Calendar access stays in the module.
- Developer guide: [docs/MODULES.md](docs/MODULES.md)

## 1.4.0 (27 Oct 2026)
- **Customisable Island tools**: 25+ built-in tools (flashlight, timers incl. custom & 25-min focus, stopwatch, screenshot, pin note, Inbox, copy latest OTP, play/pause/next/previous, volume / Wi-Fi / Bluetooth / NFC panels, ring-vibrate, Do Not Disturb, lock screen, power menu, recent apps, split screen, notification shade, quick settings) plus **any app** as a shortcut; reorder, remove, multiple pages, 3–8 per page
- **Notification Inbox**: every notification kept on the device, **encrypted** (Android Keystore AES-GCM), until you clear it; search, filters (Unread, Messages, Payments, OTPs), swipe to clear, tap to open, long-press to copy; retention 1–30 days; mini Inbox in the island (swipe down on the empty island); launcher shortcut
- **Duplicate pop-up controls**: per-app link to turn off system pop-ups, ADB command, opt-in "move notifications into the island"; the island never pops twice for the same message
- First unit tests (OTP detection, tool layout, de-duplication)
- Roadmap: modular add-on apps with approved third-party developers (see ROADMAP.md)

## 1.3.1 (26 Oct 2026)
- Brand-aware "keep it running" setup (Xiaomi, Samsung, OnePlus, OPPO/realme, vivo/iQOO, Huawei, Motorola, Pixel) with links to dontkillmyapp.com
- Open-source release: docs, website, CI

## 1.3.0
- **Invisible at rest:** the island shrinks to exactly the camera hole and grows out of it; calibrate mode
- Shows **every notification** (silent ones don't pop open)
- 7 themes, per-app control, animation speed

## 1.2.0
- **Tap to preview** with an Open button, inline quick reply
- Unlock animation, earbuds + battery, payments (Wallet / UPI), DND, offline/online, hotspot, NFC, screen/voice recording, live scores & deliveries, Android 16 Live Updates
- Swipe sideways shrinks back to the pill

## 1.1.0
- Sizes derived from the status bar and camera cutout; width/height/roundness/opacity/outline controls

## 1.0.2
- Fixed: island hidden on skins that misreport the status bar to overlays; Diagnostics card

## 1.0.1
- Own release signing, removed QUERY_ALL_PACKAGES and battery-optimisation request, prominent disclosure, R8

## 1.0.0
- First version: compact/expanded island, music, calls, timers, navigation, progress, messages with quick reply, system glimpses, island tools, pinned note
