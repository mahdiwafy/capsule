# Capsule — panduan AI (baca ini dulu)

Capsule adalah Dynamic Island custom milik Wafy (`com.mahdiwafy.capsule`,
repo `mahdiwafy/capsule`, branch `custom-poni`), fork dari
ajitpal/dynamic-island-android. App ini dikembangkan hampir sepenuhnya oleh
AI dengan intervensi manusia minimal; pemiliknya tidak banyak pengalaman
code. Jadi: **buat perubahan sekecil dan sejelas mungkin, satu fitur = satu
unit, dan selalu buktikan dengan compile + unit test + (kalau menyentuh
tampilan) screenshot HP asli.** Jangan bikin framework/abstraksi baru kalau
pola yang ada sudah cukup.

Sumber kebenaran perilaku: `docs/INSTRUCTIONS.md` (beku). Kalau instruksi
baru dari Wafy bertentangan dengan file itu, instruksi Wafy menang dan
INSTRUCTIONS.md diperbarui di commit yang sama.

## Peta: mau ubah X → file Y

Semua path relatif ke `app/src/main/java/com/mahdiwafy/capsule/`.

| Mau ubah | File |
|---|---|
| Klasifikasi notifikasi (call/message/timer/live/progress/payment/generic) | `core/NotificationParser.kt` (satu branch per Kind) |
| Action call/expanded (asli notifikasi, WhatsApp Reply saja) | `core/ActionLogic.kt` (murni, 1.4.58) |
| Musik now playing | `core/MediaTracker.kt` |
| Event sistem (charging, senter, bluetooth, hotspot, recording, privacy) | `core/SystemEventMonitor.kt` |
| Timer/stopwatch/senter/note bawaan | `core/IslandTools.kt`, `core/tools/Tools.kt` |
| Prioritas/antrean aktivitas | `core/Model.kt` (Kind + basePriority), `core/IslandStack.kt` |
| State pusat aktivitas | `core/IslandRepository.kt` |
| Toggle fitur per Kind | `core/Prefs.kt` (`fXxx` + `kindEnabled`) |
| Shake volume (detektor) | `core/ShakeVolume.kt` (detektor + `ShakeLifecycle`/`ShakeFiring` murni zero-gap 1.4.44: dua channel listener redundan dedupe timestamp, recovery sinkron dari channel yang hidup, registrasi persisten layar-nyala termasuk lockscreen firing di-gate, watchdog 1 dtk hanya safety net, tanpa batching) dimiliki `service/ShakeForegroundService.kt` (1.4.45 pola MacroDroid: FGS specialUse START_STICKY IMPORTANCE_MIN, lepas dari accessibility, bridge ke island + fallback panel sistem, boot/update receiver), logika murni `core/VolumeLogic.kt` |
| Rekam trace shake (kalibrasi) | `core/ShakeTrace.kt` (CSV murni + recorder), UI di `screens/SettingsPages.kt` Behaviour |
| Volume slider di island | `ui/OverlayVolume.kt`, `ui/VolumePill.kt`, strip kamera `ui/VolumeStrip.kt` |
| Privacy dot | `core/PrivacyDotLogic.kt` (murni) + `updateAnchoredDot` di `ui/IslandOverlay.kt` |
| Model orientasi pill (leading/trailing, dot, sidepill 2 arah) | `core/PillOrientationLogic.kt` (murni, 1.4.17) |
| Geometri kamera/notch/sidepill, orientasi | `ui/OverlayGeometry.kt` |
| Refresh/state machine, klasifikasi portrait vs landscape | `ui/OverlayRefresh.kt` |
| Render pill/notch compact+expanded | `ui/OverlayRender.kt`, isi konten `ui/ContentBinder.kt` |
| Sidepill landscape (ongoing di kamera samping) | `ui/OverlaySidePill.kt` |
| Circle antrean | `ui/OverlayQueue.kt`, `ui/OverlayBubble.kt` |
| Morph/animasi spring | `ui/OverlayMorph.kt`, logika murni `ui/MorphLogic.kt` |
| Window overlay + touch/gesture forwarding | `ui/OverlayTouch.kt` (listener gesture ada di `IslandOverlay.kt`) |
| Expand/collapse/peek timing, hold notifikasi | `ui/OverlayExpand.kt` |
| Preview kustomisasi di punch hole asli | `ui/OverlayPreview.kt`, `core/CustomizePreview.kt` |
| Corner 1.4.50 (kapsul = circular persis setengah lingkaran; kartu/tombol non-kapsul = blend continuous Apple extent 1,2r inset diagonal = circular; nested konsentris = luar - padding; strip 80x30 r15 setengah lingkaran (1.4.51)) | `core/CornerRadius.kt` (murni) + `ui/ContinuousCorner.kt` (path/drawable/Material treatment) |
| Warna/opacity/outline/idle pill | `ui/OverlayLook.kt`, `ui/Theme.kt` |
| Tabular numbers + reserve lebar format penuh (1.4.67/68) | `ui/TabularNums.kt` (tnum + `reserveWidth`) + template `core/Model.kt` (`chronoReserveTemplate`/`compactReserveTemplate`) |
| Tools panel, weather/agenda/inbox card, digest, inline input, launch | `ui/OverlayActions.kt` |
| Background pill/notch (drawable morph) | `ui/OverlayDrawables.kt` |
| State + view + lifecycle overlay (attach/detach) | `ui/IslandOverlay.kt` — **jangan tambah logika fitur di sini** |
| Settings UI | `screens/SettingsPages.kt`, `screens/SettingsTab.kt`, `screens/IslandTab.kt` |
| Slider settings | `ui/hig/Hig.kt` + `ui/hig/SliderLogic.kt` (snap step grid) |
| Plugin weather/calendar | `plugins/weather/`, `plugins/calendar/`, registrasi `core/plugins/InternalPlugins.kt` |
| Backup/restore semua setting | `core/Backup.kt` (enumerasi semua SharedPreferences) |
| Update checker | `core/UpdateChecker.kt` (GitHub Releases) |
| Demo/Try-it | `core/Demo.kt` |
| Service host overlay / listener notifikasi | `service/IslandAccessibilityService.kt`, `service/IslandNotificationListener.kt` |

File `ui/Overlay*.kt` adalah extension functions pada `IslandOverlay`
(same package); state-nya tetap field `internal` di `IslandOverlay.kt`.
Menambah fungsi overlay baru: taruh di file Overlay* yang sesuai topiknya,
bukan di IslandOverlay.kt.

## Modular per fitur: tambah / kurangi fitur

Pola yang sudah ada, ikuti ini — jangan bikin registry/framework baru.

**Fitur aktivitas baru** (jenis tampilan island baru, mis. "skor live"):
1. Tambah `Kind` baru + basePriority di `core/Model.kt` (atau pakai Kind
   yang ada kalau cocok).
2. Produsennya satu unit: branch baru di `core/NotificationParser.kt`
   (kalau dari notifikasi), atau file monitor sendiri di `core/`
   (kalau dari sistem, contoh `MediaTracker.kt`) yang publish
   `IslandActivity` ke `IslandRepository`.
3. Toggle: tambah `fXxx` di `core/Prefs.kt`, daftarkan di `kindEnabled`,
   tambah switch di `screens/SettingsPages.kt` (halaman Content).
4. Tampilan: sesuaikan `ui/ContentBinder.kt` (`bindCompact`/`buildExpanded`)
   hanya kalau bentuk kontennya beda dari yang sudah ada.
5. Klasifikasi landscape: tentukan masuk notch (hanya notifikasi aplikasi)
   atau side island (ongoing) di `ui/OverlayRefresh.kt` (`isNotification`).
6. Demo Try-it di `core/Demo.kt` + tombolnya, supaya bisa dites tanpa
   menunggu event asli.
7. Logika murni (keputusan tanpa Android) taruh di `*Logic.kt` + unit test
   di `app/src/test/...` mengikuti pola yang ada.

**Menghapus fitur:** kebalikan persis langkah di atas — hapus branch/monitor,
Kind (kalau tidak dipakai lagi), toggle + switch, demo. Compile akan
menunjuk sisa referensi; bersihkan sampai hijau. Jangan tinggalkan kode mati.

**Plugin internal baru** (weather/calendar style): satu package di
`plugins/<nama>/` implement `IslandPlugin` (`core/plugins/PluginApi.kt`),
lalu **satu baris** di `core/plugins/InternalPlugins.kt`. Host-nya
`core/modules/ModuleRegistry.kt` tidak perlu diubah. Hapus plugin = hapus
package + baris registrasinya.

## Invariants (tidak boleh dilanggar; ringkasan INSTRUCTIONS.md)

- Corner 1.4.50 (Wafy: 1.4.49 "dynamic island jadi kotak sudut membulat", "yang lain juga terkesan salah semua" — normalisasi extent=r mengecilkan radius efektif, inset diagonal 0,1907r vs circular 0,2929r): permukaan KAPSUL (radius >= setengah sisi pendek: island/sidepill/notch ujung pill, tab bar+indikator, pill button, chip, input row, badge, volume track/progress/equalizer, tombol strip r15/30dp) = CIRCULAR PERSIS setengah lingkaran seperti Dynamic Island Apple, jangan continuous. Permukaan kartu/tombol non-kapsul = blend koefisien Apple 3-Bézier 52,2% ke busur circular pada extent 1,2r: inset diagonal persis circular 0,2929r, area potong sudut 0,225r² > circular 0,215r², celah nested diagonal = padding persis (min sampel >=98,5% padding); Apple mentah 1,528665r ditolak (extent memakan tepi lurus/blob seperti 1.4.48 1,6r), blend 1,15r/1,3r kalah di audit semua permukaan lawan circular lama (docs/screenshots/app/qc-1410-audit-all-surfaces.png + qc-1410-corner-zoom-pill.png). capsuleFade smoothstep dari 70% radius/setengah-sisi supaya morph tidak pop. Nested konsentris dalam = luar - padding; strip 1.4.51: tombol 80x30dp margin ujung 15 inset 4 radius = setengah tinggi persis r15 ujung setengah lingkaran sejati, celah sudut sampel 3,74dp vs inset 4 (blend kartu lebih penuh dari circular, sub-pixel) — radius kapsul TIDAK BOLEH melebihi setengah sisi pendek (1.4.50 r25 konsentris extent 25x14 = sudut seperempat elips, tombol terbaca elips memanjang di HP Wafy; varian qc-1411-strip-variants/chosen, 76dp ditolak label Vibrate ~71,5dp hanya sisa ~2dp/sisi); queue circle/privacy dot/avatar lingkaran persis; notch atas + sheet bawah kotak. Jangan pakai GradientDrawable/drawRoundRect untuk permukaan membulat baru - pakai ContinuousDrawable/ContinuousPath/continuousShape (Material), aturan kapsul otomatis di dalamnya. Detail di INSTRUCTIONS.md.
- Portrait: ongoing + notifikasi di island kamera. Landscape: notch
  atas-tengah (flush tepi atas, bukan pill melayang) **hanya** notifikasi
  aplikasi compact, tap expand di notch; semua ongoing di side island
  kamera; expand item island terbuka di notch; volume tetap di island;
  ringing langsung expanded di notch dengan Answer.
- Notch compact bebas tengah (1.4.58, Wafy 2026-12-30): tidak ada
  punch hole di tengah atas, jadi compact notch bukan belah
  portrait — logo kiri, judul langsung di kanan logo mengalir
  melewati tengah ellipsize hanya di ujung kanan, trailing/Answer
  rata kanan, identik ROTATION_90/270 (mirror 1.4.17 dicabut).
  Lebar = pad 14 + logo + 8 + judul (+8 + trailing) kuantisasi
  4dp di dalam min/max notch user. Expanded notch + portrait
  compact tidak berubah. Expanded call = action asli notifikasi
  persis (Discord Hang Up/Unmute/Deafen), generik End/Open hanya
  fallback tanpa action; WhatsApp expanded Reply saja. Logika
  murni `core/ActionLogic.kt` + `MorphLogic.notchCompactNeedPx`.
- Prioritas hanya saat ringing. Panggilan aktif = ongoing biasa: bisa
  digeser, tidak hilang, di bawah pesan dan senter.
- Circle antrean dua kelompok tidak pernah menyeberang: notifikasi =
  notch + circle kiri/kanan notch (melayang, diameter notch length − 2dp,
  6dp dari tepi atas); ongoing = island + circle atas/bawah island.
  Expand portrait: circle ketumpuk di belakang pill, tidak kegeser.
- Privacy dot satu, di dalam island, sisi LEADING kamera di semua
  orientasi (portrait kiri lubang; landscape kamera-kiri di BAWAH
  lubang, kamera-kanan di atas), sejajar sumbu kamera, tidak blink;
  offset user-adjustable dan ikut berotasi dengan HP (1.4.17).
- Volume menyatu island, relative sliding (delta, bukan posisi jari),
  media + in-call hanya saat telepon. Varian System / Dynamic Island /
  Panel; label harus sesuai perilaku. Flick saat volume terbuka hanya
  memperpanjang timer.
- Volume tanpa persen (1.4.38, Wafy): persen dihapus portrait +
  landscape + panel, track memanjang berakhir 22dp dari trailing
  (= pusat ikon leading), track 202dp identik terotasi. Volume fill kontinu 1.4.55: fill ikut jari per frame (relativeFraction), level audio saja kuantisasi, settle glide saat lepas; fill diskret per level = patah-patah, jangan ulangi. Volume step swipe 1.4.54: mapping relatif mulus pra-1.4.52, step hanya kuantisasi level hasil, bukan jarak swipe (1.4.52/53 steppedDragLevel dihapus, Wafy: tambah susah). Volume step
  di Behaviour -> Shake: System (default, 1 stream step) / 1/2/5/10%
  (min 1 level asli; media max 15: 10% = 2 level), quantize delta
  drag dari start + accessibility step, media + in-call, key
  volume_step_percent (backup/restore enumerasi otomatis). Tap ikon
  speaker siklus sound mode itu perilaku 1.4.38 — sejak 1.4.40 tap
  ikon = mute/restore stream, sound mode di strip kamera (lihat
  invariant 1.4.40); penolakan tanpa notification policy access
  tetap toast + buka layar DND access, jangan gagal diam-diam
  (VolumeLogic.soundModeOutcome/dndOutcome).
- Volume 1.4.40 (Wafy 2026-12-26 + koreksi 10:13): tap ikon stream = mute ke 0/terendah, tap lagi restore persis, per stream (memory bersama portrait/landscape/panel), ikon slash di minimum, drag manual dari 0 membatalkan memory. Swipe up hilang, swipe down expand semua stream (Media, In-call hanya saat call di bawah Media, Notification, Ringtone, Alarm, AI assistant stream 11 @SystemApi/hide — row hanya bila range terbaca, set ditolak snap-back/toast jujur), tiap bar sendiri + step setting. Expanded swipe up hilang, swipe down lagi/tap luar collapse ke compact. Landscape bar gesture terotasi (ke tepi kamera hilang, menjauhi expand), expanded landscape di sidepill kamera samping (1.4.42), portrait expand ke bawah island. Strip kamera: sound mode kiri lubang (ikon+Sound/Vibrate/Mute, tap siklus, highlight hijau/kuning-oranye/merah gaya Answer), DND kanan lubang (bulan+"DND", merah aktif/abu nonaktif); tombol strip maks 80dp x tinggi 30dp (inset 4 dari strip 38) terpusat di separuhnya, margin 15dp dari ujung pill + 15dp sebelum celah lubang (1.4.41 jangan memanjang sampai ujung, lantai margin 12dp; 1.4.51 dipersempit+ditinggikan dikit dari 84x28 karena terbaca elips), ikon mute speaker+X tebal, vibrate outline HP+garis getar; strip landscape = strip portrait yang sama terotasi di sidepill kamera fisik (sound leading, DND trailing; koreksi Wafy 2026-12-26 10:36 — 1.4.40 salah menaruh strip di notch, JANGAN ulangi), gesture strip terotasi (ke tepi kamera hilang, menjauhi expand/collapse). DND/silent ditolak tanpa policy access = toast + layar policy access, dinilai dari mode/filter yang dilaporkan sistem.
- Regresi 1.4.40/41 diperbaiki 1.4.42 (Wafy 2026-12-26 10:36): strip landscape kembali ke sidepill kamera fisik terotasi identik portrait (bukan notch), expanded landscape juga di sidepill (kolom strip + kolom per stream). Expand crash: strip satu view cache bersama portrait/sidepill, 1.4.40 addView tanpa detachFromParent saat strip masih di box notch landscape -> IllegalStateException, accessibility service mati, shake ikut mati (monitor shake hidup di service itu; watchdog 1.4.39 tidak disentuh). Setiap pindah parent view cache WAJIB detach dulu. Bukti visual `docs/screenshots/app/qc-142-strip.png`.
- Volume estetis 1.4.43 (Wafy 2026-12-26 10:53, dari render in-call): strip kamera kurang ke bawah/terlalu mepet atas, slider digendutkan lagi, logo vibrate kurang cocok (mute sudah bagus, JANGAN ubah). Strip = compactH - 4dp + STRIP_EXTRA_DP 10 (render 28 -> 38dp), tumbuh menjauhi tepi kamera yang ter-anchor; row 40dp, track 13dp; kartu contoh strip 38dp = 84dp single / 124dp call. Ikon ringtone = handset + ringing arcs (bukan speaker media yang sama, Wafy 10:55). Logo vibrate = bell solid + arcs melengkung (dipilih dari 4 varian render qc-143-vibrate-variants), bukan phone+bars. Bukti visual qc-143-strip/incall.
- Shake masih ~50% gagal di 1.4.37 (Wafy 2026-12-26): JANGAN tebak
  threshold lagi. Mode rekam trace (1.4.38): Behaviour -> Shake ->
  Record shake trace (15 s), CSV t_ms/x/y/z/triggered + metadata di
  Android/data/com.mahdiwafy.capsule/files/shake-traces/, share dari
  settings; kalibrasi berikutnya dari replay trace asli Wafy.
- Posisi island/notch diam stabil: update berkala (progress/chrono) tidak
  boleh memicu morph/geser kalau target tidak berubah (jiggle).
- Sidepill jiggle + posisi (1.4.56+1.4.57, Wafy 2026-12-30): sig
  layout vs konten terpisah (sideLayoutSigOf — progress/text/
  isPlaying/accent/artwork update in-place, JANGAN masukkan lagi ke
  sig sidepill), alpha hanya appearance/swap/volume (same-activity
  retarget + volume resize + reappear-dari-retract alpha=1, swap
  lantai 0,45, suppressed-return fade dari alpha saat ini),
  box/window gambar ukuran TETAP maksimum geometri sejak awal
  (sideSessionBoxPx — jangan grow-only: morph terbesar pertama
  memindah window seframe sebelum relayout = jiggle kadang-kadang;
  touch saja resize), konten rata-ujung end-tracking saat swap/
  retarget pill tampil, queue circle per-frame float translation
  di window tetap full-height, hysteresis panjang 4dp, slot chrono
  template tetap tanpa bearing step, clip outline float (tanpa
  clipBounds Int). Posisi = portrait dirotasi persis: inset tepi
  kamera flush clamp max(0, hole-ketebalan/2) + offsetY, pusat
  pill = hole + offsetX terotasi (sideCompactXPx/sideCentreYPx);
  BUKAN clamp 6dp lama, BUKAN X negatif/axis-hole 1.4.56. Circle
  sumbu = sumbu pill itu (1.4.26).
- Sidepill saat ongoing expanded di notch (1.4.29): fade out di tempat, jangan promosikan ongoing berikutnya (video musik->hotspot memanjang + ghost); notifikasi di notch tidak men-suppress sidepill.
- Transisi sidepill (1.4.30): satu layer konten saja, JANGAN bitmap ghost crossfade / scale konten (itu duplikat teks vertikal yang dilaporkan Wafy); swap/volume fade-in konten masuk sendirian; box volume dikunci ukuran final di tengah slack box morph, jangan MATCH_PARENT (stretch target+slack lalu jump saat settle).
- Volume landscape = volume portrait dirotasi persis (1.4.31, Wafy konsistensi): ukuran pasangan portrait ditukar (264dp x camera-strip + 38/70dp, bukan desain landscape sendiri 54x196dp lama), camera strip di sisi tepi kamera, kolom slider 32dp ke dalam, leading icon/percent/fill/drag ikut ujung leading terotasi (kamera-kiri ikon bawah, kamera-kanan atas). Morph sumbu visual interpolasi sumbu compact -> sumbu target (MorphLogic.sideMorphAxisPx), JANGAN clip terpusat di slack box (window X ter-clamp tepi bikin pill lompat slack/2 ke dalam di frame pertama); volume tanpa pill tumbuh dari ketebalan compact di posisi idle.
- Volume identik terotasi itu elemen per elemen, bukan cuma ukuran luar (1.4.32, Wafy: ghost + looks belum identik di 1.4.31; portrait bagus, ekstensi ke bawah dikit, bar lebih gendut): satu set angka VolumeLogic (panjang 264dp, row/kolom 36dp, track 10dp — naik dari 6dp, radius 30dp, inset ikon 22/track 40-54/persen tepi 14, track 170dp dua arah), kartu camera-strip + 42/78dp. JANGAN inset vertikal sendiri (14/30/30 lama = track 204dp, ikon/persen mepet ujung) dan JANGAN radius pillRadius(tebal) untuk volume (33/49dp vs portrait 30dp). Morph: sumbu ekstrapolasi lewat overshoot (clamp t bikin tepi kamera lompat), outgoing host live fade-out di sumbu/ukuran sendiri (tanpa bitmap, tanpa vanish 1 frame), alpha/scale incoming diset sinkron sebelum frame pertama, progress proyeksi dua sumbu, volume timeout tanpa ongoing menyusut sebagai volume dua sumbu (jangan tampilkan konten aktivitas basi).
- Morph sidepill float-continuous (1.4.33, Wafy loncat-loncat volume landscape, portrait smooth): JANGAN geometri morph Int (axis trunc + w/2 floor + clip/dx int bikin tepi anchored osilasi +-1px 10-12 reversal/morph); spring size/axis/clip/background/dx/progress semua float, tepi anchored persis diam, settle eksak. Satu spring morph island+sidepill (MorphLogic.morphSpring 0.34/0.86 expand, 0.28/0.92 collapse, expanding by area) — jangan spring landscape sendiri (0.40/0.82 lama = 61 vs 40 frame @120Hz, ekor sub-pixel stepping). Pivot scale incoming dari layoutParams final, bukan host.height pra-layout. Reduced motion interpolasi dua sumbu.
- Posisi volume landscape persisten terhadap punch hole (1.4.34, Wafy posisi yang diatur tidak persisten, volume di luar sedikit selama tampil): tepi kamera compact adalah satu-satunya anchor semua ketebalan (MorphLogic.sideAnchoredXPx/sideAnchoredAxisPx) — sumbu morph, window slack box, dan window settle semua turun dari tepi compact, volume tumbuh ke dalam saja. JANGAN turunkan X/sumbu per lebar dengan re-centre ke lubang + clamp 6dp (compact tak ter-clamp -> volume clamp 6dp, tepi kamera keluar selisihnya selama tampil, balik saat tutup; interpolasi sumbu ikut menggeser keluar-masuk). Compact ter-clamp = identik rumus lama.
- Idle camera-only landscape ter-anchor (1.4.35, Wafy idle belum ter-anchor, terutama opening shake volume): seed/retract morph sidepill adalah pill idle hole-sized (geo.idleW x idleH), BUKAN compact thickness x hole+8dp (pop 89x60px di frame pertama, tepi kamera 25px di luar tepi idle, tutup berhenti di situ lalu hilang; landscape idle tidak render apa-apa). Sumbu satu anchor piecewise semua ketebalan (MorphLogic.sideAnchoredAxisForWidthPx/sideAnchoredLeftPx): <= compact sumbu = sumbu compact (idle = compact, di lubang), > compact tepi kamera = tepi compact (volume tumbuh ke dalam, 1.4.34), bertemu persis di compact. JANGAN interpolasi sumbu linear idle->volume (sumbu jalan ~10px ke dalam di ketebalan compact).
- Preview kustomisasi selalu di punch hole asli lewat overlay asli,
  mengikuti slider live; keluar halaman preview hilang dan island balik;
  ringing tetap menang.
- Halaman Landscape auto-rotate ke landscape; back kembali portrait.
- Hide in landscape default nonaktif. Rain alert cek 30 menit.
  Backup/restore semua setting. Update checker GitHub Releases.
- Ukuran dalam dp absolut, bukan persen. **Island = sidepill
  (1.4.21, Wafy "oke, eksekusi"): satu pill dirotasi, identik
  kecuali orientasi/posisi kamera** — island di punch hole
  portrait, sidepill di kamera samping landscape, notch terpisah
  (tepi atas, hanya notifikasi aplikasi), lubang fisik tidak
  berubah. Satu min/max bersama (lebar island = panjang sidepill,
  key pill_min/max_width diedit dari Size + Landscape, rentang
  gabungan min 70–240 / max 90–420, default 120/180, snap 5dp,
  min ≤ max; migrasi island jadi referensi, pasangan sidepill
  lama hanya kalau island belum pernah ditulis). Satu ketebalan:
  lebar sidepill = tinggi compact island (cutout + Height, slider
  Height sama di Landscape, tidak ada slider lebar sidepill).
  Satu camera margin bersama (key lama side_pill_camera_margin,
  0–80 default 8; alignment rata ujung 1.4.22 — logo rata ujung
  leading, label rata ujung trailing, bukan rata tengah;
  camera margin = jarak minimum dari tepi lubang, padding ujung
  menyusut duluan di slot pendek; margin ujung trailing =
  leading secara visual 1.4.23 — konten berotasi diukur dulu,
  jangan tebak ukuran layout WRAP_CONTENT; jarak lubang→konten
  identik dua orientasi 1.4.24 — satu rumus panjang dari extent
  asli terlebar, extent teks berotasi = lebar glyph, camD
  landscape dari cutout samping, sideGap = lubang persis),
  satu slider End margin bersama (1.4.25, key pill_end_margin,
  0–40 default 6, Size + Landscape; SATU slider kedua ujung
  selalu simetris, bukan leading/trailing terpisah; margin =
  jarak INK ke ujung — inset glyph ikon leading ~5dp dan
  bearing teks trailing dikompensasi per sisi via
  ui/InkBounds.kt + PillGeometryLogic.inkCompensatedInsetPx,
  menyusut simetris di slot pendek sebelum camera margin),
  diameter
  circle ongoing = ketebalan dua orientasi (notch length − 2dp
  tetap untuk notch), gap ujung pill→circle 6dp dua orientasi
  (QUEUE_CIRCLE_GAP_DP), sumbu circle = sumbu pill = sumbu
  pill portrait-parity (1.4.57 flush+offset terotasi; 1.4.26
  circle dari X pill yang sama tetap). Logika murni
  `core/PillGeometryLogic.kt`.
  Notch min 120–280, max 140–480 (fresh 180/260, lebar tetap lama
  migrasi min=max), notch length 20–72 (36), touch area 0–64
  (28). Rentang slider jangan pelit (Wafy 2026-12-25).
  Tidak ada setting Width % / Circle size (dihapus, jangan hidupkan lagi).
- Animasi Apple: cepat di awal, lambat di akhir, smooth bahkan di A51.
  Panel satu halaman tanpa scroll, info kiri slider kanan.
- Tabular numbers (1.4.67, Wafy dari reel mutazdotdev): semua TextView
  (termasuk MaterialButton/Chip/EditText) `fontFeatureSettings = "tnum"`
  via `ui/TabularNums.kt` di funnel konstruksinya, dan Paint yang
  mengukur/menggambar teks (compactPaint, volume strip, letter avatar)
  tnum yang sama — angka berubah (timer/countdown/charging %/progress/
  media/panel/slider/badge) tidak boleh berubah lebar digit 1 vs 8.
- Reserve digit-count (1.4.68, Wafy "kok masih sama aja? antisipasi
  sampai berapa digit?"): tnum saja NOL efek di HP Wafy (digit Roboto
  S22+/A51 sudah tabular 1151/2048em, bold 1175 — ukur font asli);
  jitter-nya jumlah digit. Angka berubah WAJIB reserve lebar format
  penuh end-aligned via `reserveWidth(template)` (diukur digit
  terlebar, tahan font yang abaikan tnum): count-up call/stopwatch/
  recording `8:88:88` sejak detik pertama, countdown timer magnitudo
  sisa min `88:88` + peak-hold per id (tidak menyusut lewati jam),
  persen charging/battery/progress `888%`, media elapsed/remaining
  magnitudo durasi track min `88:88`, idle jam/alarm `88:88` baterai
  `888%` unread `88+` tanggal hari 2 digit, slider value template
  nilai max range, catch-up `88 min 88 s`, badge `+88`, hujan `888%`.
  Ukuran pill/notch/sidepill dari template reserve, BUKAN teks saat
  ini. Teks bebas app lain (nama/amount/ETA) tidak di-reserve.
- Dieliminasi, jangan tambahkan lagi: OTP extraction, tools duplikat QS,
  plugin eksternal/APK terpisah, halo/blur, nama "Poni" di UI (notch),
  call mengunci island, slider pill besar.

## Jebakan yang pernah kejadian (jangan ulangi)

- **Slider step grid:** nilai slider Material harus tepat di grid
  `valueFrom + k*stepSize`, kalau tidak halaman settings crash saat layout
  (notch width hasil migrasi 208dp, step 5 → crash halaman Landscape
  1.4.7–1.4.10). Semua slider lewat `Hig.slider` yang men-snap via
  `SliderLogic.snap`. Nilai dari migrasi/restore selalu di-snap/di-clamp
  saat dibaca.
- **Geometri landscape nyangkut di portrait** setelah keluar halaman
  kustomisasi Landscape (intermittent, panggilan aktif). Ada
  orientation re-check tertunda + cleanup preview; jangan hapus.
- **Installer spoof SeaBank:** install APK selalu
  `adb install -r -i com.android.vending ...` supaya SeaBank tidak
  memblokir sideload+accessibility. Debug-signed, signer sama, install-over
  mempertahankan data. Jangan terima update upstream.
- **Update checker menghapus spoof itu:** install update dari dalam app
  lewat system installer (ACTION_VIEW) mengganti recorded installer,
  spoof `com.android.vending` hilang, SeaBank memblokir Capsule
  (kejadian 25 Dec 2026, Wafy mematikan accessibility sementara).
  UpdateUi sekarang memperingatkan sebelum install (1.4.14); jangan
  hapus peringatan itu. Perbaikan sesudah terblokir: install ulang via
  ADB `-i com.android.vending`, data utuh, nyalakan lagi accessibility.
- **QC gate sudah dihapus** (tidak reliable). Jangan klaim "QC lolos".
  Bukti = unit test hijau + verifikasi HP asli (screenshot/logcat).
- **Green chip panggilan** tidak bisa dimatikan di S22+ stock One UI 8;
  itu batas sistem, bukan bug Capsule.
- Per-frame morph tidak boleh layout/alokasi: pill dilayout sekali per
  morph, per frame hanya clip/translation/drawable rect.
- Sensor shake jangan di main thread (1.4.13: background thread + batching).
- Shake JANGAN numpang accessibility service (1.4.45): MacroDroid tidak
  pernah gap karena shake-nya di foreground service persisten (wiki:
  wajib FGS + notifikasi persisten; sembunyikan ikon = gampang dibunuh).
  Monitor dual-channel 1.4.44 dimiliki ShakeForegroundService
  (specialUse, START_STICKY, notifikasi IMPORTANCE_MIN senyap tanpa
  badge, secret lockscreen); accessibility hanya mendaftar handler
  island ke ShakeVolumeBridge, mati pun shake fallback panel sistem.
  Start: buka app/accessibility connect/toggle setting/boot/update;
  stop bila shake off. Jangan kembalikan shake ke accessibility demi
  menghilangkan notifikasi — itu akar gap process death-nya.
- Shake reliable (1.4.36 roll orientation-agnostic + dua sample qualifying
  tanpa hold stabil; 1.4.37 Wafy semua gerakan gagal di Normal, flick
  lembut harus cukup, kasian OIS): JANGAN gate gravity learning
  linear<2 (1.4.36: estimasi basi permanen sesudah reorientasi/flat saat
  register + baseline belajar offset basi = deteksi mati total sampai
  screen cycle), JANGAN lockout strong-motion (me-refresh dirinya di
  retry flick), bobbing cap longgar g(1-cos)+2.2, angle-rate di-seed
  dari onset pra-kandidat, hysteresis qualifying count, kandidat lemah
  basi restart di onset baru, expiry motion berkelanjutan menaikkan
  baseline. Normal roll 2.8/24/19deg/130deg/s. Jangan naikkan threshold
  Normal lagi tanpa trace test lemah/sedang/kuat + stale-gravity.
- Shake drop fix 1.4.64: restart kandidat di onset segar berlaku
  untuk kandidat KUAT juga (umur >350 ms, jerk+mag naik+sideways,
  baseline tidak tinggi) — jangan kembalikan syarat peak lemah,
  itu yang memakan retry di window 700 ms sesudah cap roll/reversal
  lewat. Cooldown 400 ms. Watchdog JANGAN di main looper (thread
  khusus; sensor+watchdog urgent display priority). Gate timestamp
  mundur >1 dtk = epoch baru, detektor reseed. FGS onTaskRemoved
  self-restart alarm ~1 dtk hanya bila shake on. Gap sample >400 ms
  logcat CapsuleShake throttle 5 dtk, tanpa wakelock.
- Drag resistance 1.4.66: followDrag slope awal 0,12 turun
  progresif, cap asimetris island 10/9/8dp (samping/bawah/atas),
  notch 8/8dp + atas pin 0, sidepill along/inward 10/9dp +
  outward pin 0 — jangan kembalikan ~1:1. Notch clamp
  translationY>=0 dan sidepill clamp outward wajib di follow DAN
  callback spring settle (overshoot). WA summary vs child:
  MessageLogic.groupDecision — summary kalah dari child grup
  sama, summary saja tetap tampil (1.4.60). Threshold
  gesture tetap travel mentah. Perf: followDrag wajib dedupe
  panggilan dobel raw-tracker+detector dan tanpa alokasi per
  MOVE (snap2); registerSync shake wajib reuse thread channel
  hidup (thread baru per register = bocor sepasang per siklus
  screen off/on, terbukti di HP 2026-12-31).
- Nilai setting lama dari backup versi lama harus aman dibaca (clamp/snap),
  key lama yang sudah tidak dipakai diabaikan saja.

## Build, test, rilis

```bash
./gradlew :app:assembleRelease :app:testDebugUnitTest
```

- Versi: `versionName` semver, `versionCode = MAJOR*10000 + MINOR*100 + PATCH`
  di `app/build.gradle.kts`. Refactor murni tanpa perubahan perilaku:
  **jangan bump versi, jangan rilis.**
- Rilis perubahan perilaku: bump versi, tambah section `## <versi>` di
  `CHANGELOG.md`, build, commit + push branch `custom-poni`, tag `v<versi>`
  + push, APK disalin ke `~/transit/Capsule-<versi>.apk` dan
  `~/1.wafy/academic/inbox/` (home server), lalu GitHub Release:
  `gh release create v<versi> ~/transit/Capsule-<versi>.apk --repo mahdiwafy/capsule --title "Capsule <versi>" --notes "..."`.
  Update checker membaca GitHub Releases, asset harus bernama
  `Capsule-<versi>.apk`.
- Jangan PR ke upstream. Jangan commit keystore/secret.

## Verifikasi di HP asli (ADB)

- HP Wafy Galaxy S22+; ADB via USB laptop atau wireless debugging.
  Screenshot: `adb exec-out screencap -p > shot.png`.
  UI dump: `adb shell uiautomator dump /sdcard/ui.xml` lalu `cat`.
  Crash: `adb logcat -d | grep -A 20 "FATAL EXCEPTION"`.
  Versi terinstall: `adb shell dumpsys package com.mahdiwafy.capsule | grep version`.
- Install hasil build: `adb install -r -i com.android.vending Capsule-<versi>.apk`.
- Bug tampilan/crash jangan ditebak dari kode saja kalau HP bisa diakses:
  reproduksi, tangkap log/screenshot, perbaiki dari bukti, install ulang,
  buktikan lagi di HP yang sama.
- Jangan ganggu panggilan aktif Wafy saat tes; pakai Try-it/notifikasi tes.

## Konvensi kode

- Keputusan murni (tanpa Android) → `*Logic.kt` + unit test. UI/overlay
  setipis mungkin di atasnya.
- Satu fitur satu unit file/folder dengan batas jelas; registrasi di satu
  tempat (`InternalPlugins`, `kindEnabled`, branch parser).
- Komentar menjelaskan *kenapa* (terutama bekas bug + versi), bukan apa.
- Bahasa UI Inggris, nama di UI "notch" bukan "poni" (key lama di
  SharedPreferences boleh tetap nama lama demi backup).
- Perubahan kecil per commit, pesan commit jelas, tanpa trailer atribusi.

- **Model orientasi pill (1.4.17, jangan cabang ad-hoc):** satu pill
  dirotasi. Portrait leading (logo) kiri, trailing (label) kanan;
  landscape kamera-kiri (ROTATION_90, HP berputar CCW) leading bawah,
  trailing atas; kamera-kanan (ROTATION_270, CW) leading atas,
  trailing bawah. Dot selalu sisi leading kamera. Notch: TIDAK
  ikut model rotasi (1.4.58) — logo selalu kiri, judul bebas
  tengah, identik dua rotasi, jangan mirror lagi. Sidepill simetris
  dua arah, rotasi adalah identitas geometri (bounds landscape
  kiri/kanan identik — tanpa cek rotasi geometri basi). Fallback
  ROTATION_270 = kamera-kiri itu TERBALIK, jangan ulangi.

- **Flip landscape kiri<->kanan harus instan (1.4.18):** bounds + Configuration.orientation identik untuk ROTATION_90/270, onConfigurationChanged bisa tidak pernah fire; DisplayListener di IslandOverlay recompute+render frame yang sama (OrientationResyncLogic.rotationFlipNeedsImmediateRecompute). Jangan kembalikan flip ke timer resync; timer hanya jaring pengaman bounds lag. onConfigurationChanged jalur ringan, bukan onSettingsChanged.

- End margin (1.4.27): only fixed content may shrink the effective end margin in a short slot; ellipsizable message/generic text truncates in its slot and never drives the margin to 0 (WhatsApp vanished at slider 6dp while Discord chrono was fine).
- Ellipsized trailing text (1.4.28): Android ellipsize slack + rata ujung puts all slack on the camera side, shifting the first word (long Telegram). Truncated text is ellipsized character-wise to fill the slot (ContentBinder.ellipsizeTrailingToSlot) anchored START at the camera margin, ellipsis at the end margin, island + sidepill; short text keeps end alignment.

- Pop-up view (1.4.59, Wafy 2026-12-30; diperbaiki 1.4.60): swipe down saat expanded (bukan tap) membuka app terkait Samsung pop-up view/freeform, bounds 60%x46% tengah (1.4.61; 94%x72% 1.4.60 terlalu besar), threshold 28dp + fling pendek; launch package sebagai task freeform baru dulu (MULTIPLE_TASK+LAUNCH_ADJACENT, task fullscreen lama menelan launch dan mengabaikan windowingMode) lalu contentIntent menyusul untuk deep link; HANYA notifikasi pesan/chat (Kind.MESSAGE, Wafy 14:49: panggilan buat apa) — panggilan/sistem/media/progress/live/navigation/timer/generic-sosial-non-pesan/ongoing/volume/panel/tools/input tidak memicu.
- Prioritas + pop-up + auto-expand (1.4.61, Wafy 2026-12-30 15:01/15:04/15:05): tangga persis ringing 100 > pesan 95 > sistem penting (payment/timer-done) 90 > navigation 80 > charging 75 > timer 70 > media 60 > live 55 > progress 50 > volume 48 > active call 45 > tool 25 > note 20 > generic 10 > persistent 5 (core/PriorityLogic.kt satu sumber). Charging dipisah dari SYSTEM 90 ke 75 di bawah navigation (Kind/permukaan/toggle sama), payment/timer-done tetap 90 di atas navigation. Volume transient punya rung eksplisit 48: boleh menutupi active call, tidak merebut ringing/pesan fresh (flick dikonsumsi, bukan fallback panel sistem; pesan fresh landscape di notch tidak memblokir volume sidepill), dan peek pesan/payment fresh menggantikan panel volume/tools yang terbuka. Pop-up bounds 60% lebar x 46% tinggi tengah (1.4.60 94%x72% terlalu besar, tinggi proporsional). Auto-expand tanpa tap hanya: ringing selalu, portrait pesan fresh/payment/timer-done/plugin alert-calendar peek; landscape notifikasi compact di notch; update konten ongoing (media/timer/nav/progress/live/charging/sistem, peek=false) tidak pernah auto-expand. GENERIC tidak lagi auto-expand (dulu menimpa nav/media, bertentangan setting "Pop open: new messages and calls") — compact/queue, tap expand. Dismiss expanded: hanya notifikasi antrean berikutnya yang naik expanded, ongoing naik compact.
- Island blank hitam (1.4.61, Wafy 15:11): host settled invisible/alpha<1/tanpa anak dari fade terinterupsi + sig render tidak berubah = refresh early-return selamanya, sembuh saat expand/update konten mengubah sig. Sig early-return (main/side/volume-side/in-place 1.4.56) wajib cek host settled benar-benar terpopulasi; artwork recycled fallback ikon/letter + rebind; gen animator reduced-motion terpisah dari morphGen fade (dulu end-callback selalu stale); watchdog aman core/BlankRenderLogic 700ms sesudah refresh, maks 2x per item, tidak saat spring jalan: finish fade macet, bersihkan sig, rebind.
- Expanded blank + call menguasai + volume mengganggu (1.4.62, Wafy 2026-12-30 15:24, screenshot 15:21): (1) Auto-expand blank hitam, teks "ppppp" vertikal, hanya tombol Open: root expanded ditambah ke host terkunci tanpa LayoutParams (WRAP_CONTENT) dan FLIP icon/title bisa macet di rect compact (sliver hijau di kamera, title hilang) tanpa watchdog menangkapnya karena alpha/anak normal. Root expanded/tools/inbox/stack sekarang MATCH_PARENT sendiri + addView eksplisit MATCH_PARENT, header/title/body/lines MATCH_PARENT; watchdog BlankRenderLogic juga repair konten settled lebih sempit dari 80% host atau transform FLIP/host non-identitas tanpa animasi; FLIP post basi (gen morph lama) tidak lagi mentransform konten baru. ExpandedLayoutTest (host tanpa LayoutParams seperti overlay) + BlankRenderLogicTest. (2) Active call selalu menguasai island, pesan tidak punya waktu: refresh memaksa preferredId=call setiap preferredId null — persis saat pesan fresh membersihkannya via keepPreferred — sehingga compact/queue/circle selalu call (45) mengalahkan pesan 95/sistem 90/navigation 80; dan onPeek hanya menggantikan expanded call/panel/notifikasi saat call aktif, jadi pesan di atas expanded media/navigation/timer dibuang. Sekarang active call tidak dipaksa: tanpa preferensi pemenang tangga yang tampil, call kembali sendiri sesudah peek berakhir/dismiss, tetap queue/circle selama pesan tampil; peek fresh menggantikan expanded apa pun di bawahnya di tangga (PriorityLogic.peekMayReplaceExpanded), kecuali ringing dan kartu yang sedang dipegang/dibuka user; takeover sticky juga untuk peek fresh di atas shown (sistem/payment same-id). (3) Volume bar mengganggu notifikasi expanded: showVolume hanya memblokir ringing/pesan fresh, expanded lain diganti volume. Sekarang island busy = expanded notifikasi/pesan/call/ongoing/inbox/stack (PriorityLogic.volumeBusy): flick ditelan tanpa panel sistem, kartu tetap; compact ongoing termasuk active call boleh ditimpa volume; landscape notifikasi expanded di notch tidak memblokir volume sidepill, ongoing expanded di notch memblokir. PriorityLogicTest busy/peek-replace.
- Silent ringing + global swipe-up clear + fluidity (1.4.63, Wafy 2026-12-31 07:30): swipe up while RINGING (compact or expanded, island/notch; sidepill outward = rotated up) SILENCES the call, never rejects — ringtone+vibration stop at once, call keeps ringing quietly in the system, island stays visible with red bell-off + "Silenced" (compact: dimmed caller + Silenced, Answer stays; expanded: "Silenced — still ringing", original Answer/Decline stay live; silencing from expanded shrinks to compact, second swipe-up on silenced compact does nothing). API research: TelecomManager.silenceRinger() is the exact stock volume-key behaviour but requires MODIFY_PHONE_STATE (signature/privileged) or the default-dialer role — Capsule has neither, so it is only a best-effort first layer (SecurityException expected on One UI). Working layer: notification-listener requestInterruptionFilter(INTERRUPTION_FILTER_ALARMS) (DND alarms-only: cellular ring+vibration off, alarms still sound) + HINT_HOST_DISABLE_CALL_EFFECTS + STREAM_RING mute for VoIP ringtones; ringer-mode silent only as no-listener fallback with policy access. Previous filter/ringer/stream state restored the moment the call stops ringing (answered/ended/missed, IslandRepository mutation hook + 30s watchdog re-check + listener-disconnect restore; user DND never forced back to ALL; own DND/ringer glimpses suppressed). Left silent: no wakelock/polling/extra rendering, speaker+vibrator power saved, call stays CALL_STATE_RINGING (caller hears ringback) until carrier/app timeout = missed call; side effect: other notifications quiet (alarms excepted) during that ringing window. Honest limit: a VoIP app vibrating via its own Vibrator call cannot be stopped by any public API — needs Wafy's real-call test (cellular + WhatsApp). Pure core/CallSilenceLogic + core/CallSilencer + IslandActivity.silenced preserved across re-posts. Clear global: swipe up clears compact AND expanded on island+notch (raw-tracked in forward() so action buttons cannot swallow it, 28dp portrait/14dp notch; poni 14dp), sidepill outward-to-camera-edge is the same rotated up; sideways/along-pill ONLY switches queue (expanded sideways with no queue now does nothing instead of collapsing); active call/panel swipe-up only collapses; swipe-down expanded message pop-up 60% and volume hide/expand unchanged. Pure core/GestureLogic (upAction matrix) + GestureLogicTest/CallSilenceLogicTest. Fluidity: pill follows the finger while swiping (rubber-band dragOffset, translation only on pillWrap/sideWrap, dragActive guard on bubble reset, reduced-motion off) and settles back on release with one soft spring overshoot (0.42/0.72, settle-simulation test: <=1 sign change, no jiggle); morph spring damping eased 0.86->0.78 expand / 0.92->0.84 collapse (one spring island+sidepill, settle thresholds unchanged — 1.4.56/57 jiggle and 1.4.61/62 blank paths untouched).
