# Capsule — Instruksi Final (beku, satu halaman)

Sumber kebenaran tunggal mulai 1.4.2, diperbarui 1.4.8.
1.4.10 = rollback persis ke perilaku 1.4.8 atas permintaan Wafy
(1.4.9 ditarik, bug bertambah di HP asli). Aturan lama yang bertentangan kalah.
QC lama tidak reliable: diganti unit test + test HP asli oleh Wafy.
Jangan klaim QC lolos.

## Berlaku
- Portrait: ongoing + notifikasi di island kamera. Ringing expand
  dulu, prioritas hanya ringing.
- Landscape klasifikasi final (1.4.6):
  - NOTCH (atas-tengah, flush menempel tepi atas, sudut atas
    menyatu tepi, sudut bawah membulat — bukan pill melayang):
    HANYA notifikasi aplikasi compact, tap expand di notch.
  - SIDEPILL (island di kamera samping): semua ongoing — now playing,
    timer, panggilan aktif, senter, live/progress, navigasi,
    status persisten.
  - Item island yang perlu interaksi/expand: expanded-nya terbuka
    di NOTCH saat landscape (contoh: pencet island now playing →
    terbuka di notch), bukan di island. Tutup/menyusut → kembali
    ke island, tidak hilang.
  - Pengecualian: volume slider tetap di island.
  - Ringing: prioritas, langsung expanded di notch dengan tombol
    Answer; menyusut jadi compact call di notch.
  - Circle antrean dua kelompok terpisah, tidak pernah menyeberang
    (1.4.8): kelompok notifikasi = notch + circle kiri/kanan notch
    (hanya notifikasi aplikasi); kelompok island = island + circle
    atas/bawah island (ongoing: panggilan aktif, musik, timer,
    senter, live). Panggilan aktif tidak boleh jadi circle di
    samping notch saat notifikasi muncul. Circle notch melayang:
    diameter notch length - 2dp, jarak 6dp dari tepi atas, tidak
    menempel tepi layar.
- Active call ongoing biasa: bisa digeser, tidak hilang, di bawah
  pesan dan senter.
- Privacy dot satu, di dalam island, mepet kiri kamera, otomatis
  sejajar sumbu kamera, tidak blink. Posisi bisa digeser user
  (offset X/Y di Settings, default 0 = posisi otomatis).
- Volume menyatu island, relative sliding, dua slider media +
  in-call hanya saat telepon. Varian: System / Dynamic Island / Panel
  (label harus sesuai perilaku di setting, shake, dan preview;
  preview Panel hanya tampil sesaat 4 detik, bisa ditutup, tidak
  boleh mengunci/menutupi kontrol settings). Flick saat volume
  sudah terbuka hanya memperpanjang timer, tidak men-toggle tutup
  (ekor shake memicu ulang = jiggle landscape 1.4.7); pill diam,
  hanya fill yang berubah. Shake reliable (1.4.36; 1.4.37 Wafy semua
  gerakan gagal di Normal): flick sideways LEMBUT saja harus terdeteksi
  konsisten di Normal portrait + dua landscape, tidak perlu shake keras
  (kasian OIS) — roll orientation-agnostic (lateral = sumbu bidang
  layar tegak lurus gravity), dua sample qualifying di sudut tilt
  memicu (snap back, bukan hold stabil), gravity selalu dipelajari
  ulang dari sample ~1 g (estimasi basi sesudah reorientasi/flat tidak
  boleh mematikan deteksi), tanpa lockout strong-motion yang memakan
  retry; guard jalan/bump/tilt lambat/gerak game biasa tetap sebisa
  mungkin tanpa mengorbankan flick lembut (angle-rate, bobbing longgar,
  baseline motion berkelanjutan). Sensor 50 Hz background thread +
  batching FIFO, screen-on + unlocked saja, hemat baterai.
- Hide in landscape default NONAKTIF (opt-in saja).
- Panel satu halaman, info kiri, slider kanan, tanpa scroll.
- Animasi Apple cepat di awal lambat di akhir, smooth di A51.
- Rain alert cek otomatis tiap 30 menit, seinformatif mungkin.
- Backup/restore semua, outline opsi, logo biru, update checker.
- Island = sidepill (1.4.21, Wafy "oke, eksekusi"): island di
  punch hole portrait dan sidepill di kamera samping landscape
  adalah pill yang sama dirotasi — identik kecuali orientasi dan
  posisi kamera; lubang kamera fisik tidak berubah. Notch tetap
  permukaan terpisah di tepi atas landscape, hanya notifikasi
  aplikasi. Satu minimum/maksimum bersama: lebar island = panjang
  sidepill, key yang sama diedit dari Size ("Island
  minimum/maximum width") dan Landscape ("Sidepill
  minimum/maximum length"), rentang gabungan minimum 70–240dp,
  maksimum 90–420dp, default 120/180, snap grid 5dp, minimum
  tidak pernah melebihi maksimum. Migrasi: pasangan island jadi
  referensi; pasangan sidepill lama (1.4.16–1.4.20) hanya dipakai
  kalau key island belum pernah ditulis. Satu ketebalan: lebar
  sidepill = tinggi compact island (cutout + setting Height);
  slider lebar sidepill terpisah dihapus, halaman Landscape punya
  slider Height yang sama. Diameter circle antrean ongoing =
  ketebalan di kedua orientasi (circle notch tetap notch length
  − 2dp). Satu camera margin bersama ("Island/Sidepill camera
  margin", key lama side_pill_camera_margin, 0–80dp default 8):
  alignment konten rata ujung (1.4.22, analogi Word Wafy: rata
  kiri/kanan, bukan rata tengah) — logo rata ujung leading,
  label rata ujung trailing, di island dan sidepill identik;
  camera margin adalah jarak MINIMUM konten dari tepi lubang,
  bukan titik mulai: pill memanjang dalam min/max supaya margin
  minimum tetap dihormati, dan di slot pendek margin ujung
  menyusut duluan (simetris kedua ujung) sebelum margin
  dilanggar, konten tidak overlap lubang dan tidak overflow
  ujung membulat. Satu slider "End margin" bersama (1.4.25,
  key pill_end_margin, 0–40dp default 6 = 0,18× ketebalan
  ~34dp lama, diedit dari Size + Landscape): SATU slider untuk
  kedua ujung, selalu simetris — bukan slider leading/trailing
  terpisah — dan yang diukur adalah jarak INK konten ke ujung
  pill: inset ink di dalam kotak konten (glyph ikon leading
  ~5dp, bearing kanan teks trailing ~0,5dp) dikompensasi per
  sisi supaya margin visual leading = trailing persis sama
  dengan nilai slider, di island dan sidepill dua arah;
  bearing digit chrono dikompensasi ulang tiap detik.
  Margin ujung trailing = margin ujung leading secara visual
  (1.4.23): konten trailing berotasi diukur dulu (bukan tebakan
  ukuran layout), sel idle trailing rata ujung seperti konten
  compact. Jarak visual tepi lubang ke konten identik island
  dan sidepill pada nilai slider sama (1.4.24): satu rumus
  panjang pill dari extent konten asli terlebar (bukan estimasi
  per-kind sidepill), extent teks trailing berotasi = lebar
  glyph-nya (bukan MATCH_PARENT = ketebalan), dan diameter
  lubang/ketebalan landscape dari cutout samping (bukan
  fallback status bar); sideGap selalu persis lubang.
  Tidak ada setting Width % / Circle size.
- Circle antrean menyesuaikan ukuran pill/notch/sidepill
  otomatis. Tidak ada setting Circle size (dihapus 1.4.6).
  Circle ongoing sejajar sumbu pill-nya (1.4.26, Wafy: yang
  salah circle-nya, bukan sidepill-nya): diameter = ketebalan,
  gap dari ujung pill 6dp di island dan sidepill, dan sumbu
  circle diturunkan dari sumbu pill (sidepill ter-clamp 6dp dari
  tepi layar sehingga sumbunya bergeser ke dalam dari pusat
  lubang; circle lama mengikuti pusat lubang dengan clamp 0,
  meleset sampai 6dp dari sumbu sidepill di dua arah landscape).
  Sidepill tidak digeser; circle yang diselaraskan ke sidepill.
- Expand portrait: circle ketumpuk di belakang pill sampai tidak
  kelihatan, bukan kegeser ke samping.
- Kustomisasi landscape: notch pakai minimum/maximum width
  (minimum 120–280dp, maksimum 140–480dp; fresh default 180/260),
  konten notch menyesuaikan di dalam rentang itu, cap
  layar/circle menang, ringing boleh melewati maksimum sampai
  cap. Lebar tetap lama dimigrasi jadi min = max (snap 5dp).
  Notch length 20–72dp (default 36), notch touch area 0–64dp
  (default 28). Sidepill mengikuti aturan island = sidepill di
  atas (min/max length + Height + camera margin + End margin
  = key bersama
  Size; logo tegak tidak dirotasi, label berotasi searah pill;
  cap layar/circle menang), lalu Roundness, Animation speed,
  Privacy Dot (key bersama). Semua dp absolut, bukan persen.
  Rentang slider jangan pelit (Wafy 2026-12-25).
- Posisi island/notch harus diam stabil: update berkala (progress
  musik, chrono timer) tidak boleh memicu morph/geser ulang kalau
  ukuran/posisi target tidak berubah (jiggle fix 1.4.7).
- Halaman kustomisasi Landscape otomatis memutar HP ke landscape
  (sensorLandscape); keluar halaman orientasi kembali normal,
  tidak nyangkut landscape di halaman lain. Rotasi ditangani
  configChanges tanpa recreation activity (loop recreation =
  crash 1.4.7, diperbaiki 1.4.8); onPause karena rotasi tidak
  boleh me-reset orientasi.
- Setiap halaman kustomisasi (Look: Theme/When Idle/Size/Landscape/
  Pop-ups/Fit, dan Behaviour) preview-nya langsung di punch hole HP
  lewat overlay island asli (geometri asli), bukan gambar di layar
  settings. Preview selalu tampak selama halaman terbuka dan
  mengikuti yang di-custom live saat slider digeser: slider min
  width preview selebar min persis, max width selebar max persis,
  notch landscape asli flush atas tengah walau HP portrait, dot
  asli di posisi/ukuran aslinya, begitu juga offset/hole/pop-up/
  volume. Keluar halaman/app background: preview hilang, island
  asli balik. Ringing call tetap menang; peek notifikasi asli
  mengambil alih lalu preview kembali; pesan yang masuk ditahan
  expiry-nya supaya tidak hilang permanen di belakang preview.

## Dieliminasi
OTP extraction, tools duplikat QS, plugin eksternal, halo/blur,
nama Poni (diganti notch), package lama, call mengunci island,
call circle kaku, slider pill besar, QC gate lama, setting
Width %, setting Circle size.

- Standar orientasi pill (1.4.17, Wafy): satu model pill dirotasi,
  bukan layout per orientasi. Portrait logo kiri label kanan;
  landscape kamera-kiri logo bawah label atas; kamera-kanan logo
  atas label bawah. Privacy dot persistent di sisi leading kamera
  di ketiga orientasi (portrait kiri lubang, kamera-kiri bawah
  lubang, kamera-kanan atas lubang), offset ikut berotasi. Side
  pill menempel kamera simetris di kedua arah landscape. Notch:
  logo selalu kiri, tidak mirror (1.4.58 di bawah; kalimat lama
  "logo di ujung sisi kamera" dicabut).

- Transisi landscape kiri <-> kanan instan (1.4.18): DisplayListener memicu recompute geometri + render di frame yang sama; timer resync 120-2000ms hanya jaring pengaman bounds lag, bukan jalur utama flip.

- End margin (1.4.27): only fixed content may shrink the effective end margin in a short slot; ellipsizable message/generic text truncates in its slot and never drives the margin to 0 (WhatsApp vanished at slider 6dp while Discord chrono was fine).
- Sidepill tap-expand (1.4.29): ongoing expanded in the notch -> sidepill fades out in place, never promotes the next ongoing, never stretches/ghosts; collapse returns it compact. Notification in notch: sidepill coexists.
- Sidepill transitions (1.4.30): exactly one content layer, never a bitmap ghost crossfade and never content scale; same-size swap / volume in-out fades incoming content in alone; volume box locked to final pill size centred in the morph slack box (never MATCH_PARENT slack), revealed by clip like activity content.
- Volume landscape = portrait rotated (1.4.31, Wafy consistency): same length/thickness pair swapped (264dp x camera-strip + 38/70dp), camera strip on the camera-edge side, slider column(s) inward, leading icon/percent/fill/drag at the rotated leading end; morph axis interpolates compact axis to target axis so volume grows out of the sidepill (or idle pill position) and shrinks back into it — never a separate landscape volume design, never box-centred clip (edge clamp made it jump inward).
- Volume identical rotated is element by element (1.4.32, Wafy: ghost + looks still not identical on 1.4.31; portrait looks good, extend downward a little, bar fatter): one VolumeLogic geometry set both orientations — length 264dp, slider row/column 36dp, track 10dp (was 6dp), radius 30dp, insets icon-centre 22 / track 40 from leading and 54 from trailing / percent edge 14, 170dp track and relative-drag span both ways; card camera-strip + 42dp single, +78dp in a call (landscape grows inward by the same 4/8dp portrait grows downward). Never vertical-only insets or pillRadius(thickness) for volume. Morph axis extrapolates through spring overshoot (anchored edge stays anchored), outgoing content fades live at its own size/axis with no bitmap and no one-frame vanish, incoming alpha/scale are set before the first frame, progress projects over both axes, and volume timing out with nothing ongoing shrinks as volume — never stale activity content inside the pill.
- Landscape volume morph smoothness (1.4.33, Wafy: open/close loncat-loncat, portrait smooth, 1.4.32 looks preserved): side morph geometry is float-continuous end to end (spring size, axis, clip/background edges, content translation, progress) — never Int axis/w/2/clip quantization, which oscillated the anchored camera edge +-1px with 10-12 reversals per morph; island and sidepill share ONE morph spring (MorphLogic.morphSpring: expand 0.34/0.86, collapse 0.28/0.92, expanding by area), never a landscape-only spring; incoming scale pivot from final layoutParams, not pre-layout host.height; reduced motion interpolates both axes. Final geometry/design unchanged.
- Landscape volume position persists against the punch hole (1.4.34, Wafy: arranged position did not persist, volume sat a little further out while shown and came back after closing; 1.4.33 closing/portrait/design kept): the compact pill's camera edge anchors every thickness (MorphLogic.sideAnchoredXPx/sideAnchoredAxisPx) — morph axis endpoints, slack-box window and settle window all derive from that edge, volume grows inward only, single + call, both directions, open/close/timeout. Never re-derive X/axis per width by re-centring on the hole with the 6dp clamp: an unclamped compact pill then leaves volume clamped 6dp off the edge, displaced outward by the difference for the whole display. Clamped compact is identical to before.
- Landscape idle camera-only anchored (1.4.35, Wafy: idle still not anchored, worst on opening at first shake volume): the sidepill morph seeds and retracts at the hole-sized idle pill itself (geo.idleW x idleH on the compact axis), never compact thickness x hole+8dp popping in on frame one (89x60px vs idle 39x39, camera edge 25px outside the idle edge, closing stopping there and vanishing; landscape idle rendered nothing). One piecewise axis anchor for every thickness (MorphLogic.sideAnchoredAxisForWidthPx/sideAnchoredLeftPx): compact axis at/below compact thickness (idle = compact, centred on the hole), compact camera edge above it (volume inward only, 1.4.34), meeting exactly at compact — idle -> volume grows out of the hole pill, close/timeout shrinks back into it, both directions, no pop, no axis/edge walk. Never linear axis interpolation idle -> volume.
- Ellipsized trailing text (1.4.28): truncated text fills its slot character-wise anchored at the camera side — first letter exactly at the camera margin, ellipsis at the end margin, island and sidepill; ellipsize slack must never shift the first word (long Telegram). Short text keeps rata-ujung end alignment.
- Volume fill kontinu (1.4.55, Wafy: tidak smooth patah-patah): fill mengikuti jari kontinu per frame (relativeFraction/setFraction, unbuffered dispatch), level audio saja yang kuantisasi step, lepas jari fill glide settle ke level itu; setStreamVolume/haptic hanya saat level benar berubah. Fill dari level diskret (16 posisi di media max 15, lompat ~13dp/level) jangan dihidupkan lagi.
- Volume step swipe (1.4.54, Wafy: tambah susah setelah 1.4.53): mapping relatif mulus pra-1.4.52 — drag kontinu, panjang pill penuh = sweep penuh, step hanya kuantisasi level hasil (quantizeFromStart), bukan jarak swipe. steppedDragLevel/early-tick 1.4.52-53 dihapus.
- Volume tanpa persen + step + sound mode (1.4.38, Wafy setuju 2026-12-26): persen dihapus dari volume bar portrait, landscape, dan panel; track memanjang ke slot persen, berakhir 22dp dari ujung trailing (= jarak pusat ikon leading), track 202dp identik terotasi, ruang trailing bersih, looks 1.4.32 lain tetap (264dp, row 36dp, bar 10dp, radius 30dp). Volume step bisa diatur di Behaviour -> Shake -> Volume step: System (default, satu stream step = rasa lama) / 1% / 2% / 5% / 10% dari range stream, minimum satu level asli (stream kasar media max 15 / call ~5 membuat persen kecil collapse ke 1 level, 10% media = 2 level); berlaku drag relative (quantize delta dari start, tap nol tidak bergerak) + accessibility step, media + in-call, backup/restore ikut (enumerasi SharedPreferences), preview Behaviour mengikuti. Tap ikon speaker (zona leading sebelum track, tap = lepas dalam slop; drag dari ikon tetap sliding) mengganti sound mode Ring -> Vibrate -> Silent -> Ring tanpa panel, ikon berubah (speaker / vibrate / speaker-slash) tegak di semua orientasi + haptic; hasil dinilai dari ringer mode asli sesudahnya — bila Android/One UI menolak Silent (atau keluar Silent) tanpa Do Not Disturb (notification policy) access, tampilkan toast kebutuhan izin dan buka layar policy access, jangan gagal diam-diam.
- Shake trace recorder (1.4.38, Wafy: 1.4.37 masih ~50% gagal, jangan tebak threshold lagi): Behaviour -> Shake -> Record shake trace (15 s) merekam akselerometer mentah 50 Hz (sama dengan detektor) + verdict detektor per sample pada sensitivity aktif, countdown + jumlah terdeteksi live di settings, CSV (t_ms,x,y,z,triggered + metadata versi/device/sensitivity) tersimpan di Android/data/com.mahdiwafy.capsule/files/shake-traces/ (pull via ADB tanpa izin), 3 trace terakhir terdaftar di settings dan bisa di-share. Kalibrasi detektor berikutnya wajib dari trace asli ini (replay offline), bukan tebakan threshold.
- Shake tidak ada periode mati (1.4.39, Wafy 2026-12-26: kadang benar-benar tidak merespon selama beberapa saat, bukan cuma miss threshold): watchdog listener tick 1 detik (dulu 30 detik — broadcast unlock terlewat / register gagal diam-diam / listener dicabut sistem = mati sampai 30 detik), staleness 1,2 detik dinilai dari sample terakhir ATAU waktu register bila belum pernah ada sample, diam >400 ms di-flush sekali lalu re-register di thread sensor BARU (thread mati dulu di-cache selamanya, re-register ke handler mati tidak pernah sembuh), exception di sample tidak membunuh thread, FIFO batching 50 ms dihapus (delivery langsung 50 Hz di background thread), gap sample >1 detik me-reseed detektor (bukan baseline membeku/naik). Sensor tetap hanya screen-on + unlocked, tanpa wakelock; recovery terikat ~2,2 detik. Threshold detektor tidak berubah — kalibrasi tetap menunggu trace asli 1.4.38.
- Volume mute/expand/strip (1.4.40, Wafy 2026-12-26 + koreksi 10:13): tap ikon stream (zona leading, lepas dalam slop; drag dari ikon tetap sliding) menurunkan stream itu ke 0/level terendah, tap lagi mengembalikan level semula persis, per stream, ikon speaker-slash di minimum; drag/step manual naik dari 0 membatalkan restore memory. Swipe up volume bar hilang, swipe down expand semua stream — urutan Media, In-call hanya saat call tepat di bawah Media, Notification, Ringtone, Alarm, AI assistant — tiap stream bar sendiri, tap ikon mute/restore stream itu, volume step setting berlaku semua. Expanded: swipe up hilang, swipe down lagi atau tap luar collapse ke compact. Landscape gesture bar diputar setara (swipe ke tepi kamera hilang, menjauhi kamera expand), expanded landscape terbuka di notch, portrait expand ke bawah island. Strip kamera volume: kiri punch hole ikon + tulisan mode sekarang (Sound/Vibrate/Mute), tap berganti siklus, highlight background gaya tombol Answer (Sound hijau, Vibrate kuning-oranye, Mute merah); kanan punch hole ikon bulan + tulisan "DND", tap toggle, highlight merah aktif abu-abu nonaktif. Tombol strip TIDAK memanjang sampai ujung pill (1.4.41, Wafy: terlalu panjang, harus ada margin): lebar maks 80dp x tinggi 30dp (inset 4dp dari strip 38dp) proporsional ikon+tulisan, terpusat di separuhnya, margin 15dp dari ujung pill dan 15dp sebelum celah punch hole pada kartu 264dp (1.4.51, Wafy screenshot HP: 84x28 terbaca elips memanjang — usulnya lebar dikecilkan atau vertikal ditambah dikit, dua-duanya diambil; sebelumnya 104dp margin 6dp lalu 84x28 margin 13dp), lantai margin 12dp. Label terlebar Vibrate ikon+gap+teks ~71,5dp masih muat sisa ~4dp/sisi; 76dp ditolak sisa ~2dp. Ikon mute = speaker + X tebal gaya Material volume_mute, vibrate = outline HP + garis getar dua sisi gaya Material vibration (1.4.41, Wafy kurang suka logo lama), konsisten dengan ikon Sound/DND. Strip kamera landscape TIDAK menyesuaikan rotasi (koreksi Wafy, pengecualian khusus dari identik-terotasi): tetap 100% seperti portrait — sound kiri, DND kanan, ikon+tulisan horizontal terbaca normal, bukan strip vertikal leading/trailing; di landscape strip tampil di notch sementara bar tetap di kamera samping, expanded stream bergabung di notch. DND/silent: izin Do Not Disturb access jujur — hasil dinilai dari mode/filter yang dilaporkan sistem, penolakan termasuk diam-diam = toast + buka layar policy-access settings. AI assistant: STREAM_ASSISTANT @SystemApi/@hide (nilai 11), bukan API publik; row dicoba lewat get/setStreamVolume publik dengan read-back, range tidak terbaca = row tidak tampil, set ditolak = bar snap-back/toast, jangan pura-pura bisa — perlu konfirmasi di HP One UI. Dipertahankan: anchor punch hole persisten, morph float-continuous satu spring, tanpa persen, bar gendut 10dp, relative sliding, volume step, shake detector/watchdog 1.4.39 tidak disentuh.
- Koreksi strip landscape (1.4.42, Wafy 2026-12-26 10:36, menggantikan kalimat strip-di-notch 1.4.40): "strip kamera landscape tetap 100% seperti portrait" artinya tampilan strip di sidepill kamera samping sama seperti portrait terotasi (sound leading lubang, DND trailing, tombol/margin/highlight sama), BUKAN strip pindah ke notch atas. Expanded landscape juga terbuka di sidepill (kolom strip di tepi kamera + kolom tiap stream ke dalam), gesture terotasi dua-duanya. Expand tidak boleh crash: view cache bersama (strip/pill) wajib detach dari parent lama sebelum addView ke box lain — crash expand 1.4.40 membunuh accessibility service dan shake-to-volume ikut mati.
- Volume estetis (1.4.43, Wafy 2026-12-26 10:53): strip kamera tidak mepet atas — memanjang 10dp ke bawah (landscape ke dalam, menjauhi tepi kamera ter-anchor), tombol sound/DND proporsional di strip lebih lega; bar slider lebih gendut (track 13dp, row 40dp); portrait = landscape identik terotasi, anchor punch hole persisten. Logo vibrate bell solid + arcs melengkung; logo mute speaker+X tetap, jangan diubah.
- Shake zero downtime (1.4.44, Wafy 2026-12-27: watchdog = tidak persisten, gap ~2 detik masih crucial, butuh zero downtime): dua channel listener akselerometer independen (thread sendiri-sendiri) memberi satu detektor, dedupe per timestamp sensor; channel drop/thread mati tidak menghentikan deteksi, channel yang hidup me-re-register saudaranya sinkron di sample berikutnya (<=20 ms), registerListener gagal retry seketika di thread baru dalam panggilan yang sama. Registrasi persisten selama layar nyala termasuk lockscreen, hanya firing di-gate unlocked — unlock tanpa gap registrasi, broadcast USER_PRESENT terlewat sembuh di sample berikutnya via re-query keyguard live. Layar mati unregister dua channel (baterai), SCREEN_ON register sinkron di receiver. Watchdog 1 detik hanya safety net terakhir bila dua channel mati bersamaan, bukan jalur pemulihan. Tanpa foreground service di 1.4.44 — dibatalkan 1.4.45 (lihat bawah). Baterai: akselerometer 50 Hz selama layar nyala termasuk lockscreen, channel kedua callback tambahan di sensor yang sudah bangun, tanpa wakelock.
- Shake foreground service pola MacroDroid (1.4.45, Wafy 2026-12-27: gap tidak pernah kejadian di MacroDroid): terverifikasi publik MacroDroid wajib jalan sebagai foreground service persisten + notifikasi persisten (wiki/forum resminya; sembunyikan ikon = bukan FGS lagi = gampang dibunuh background), shake trigger-nya tidak numpang accessibility service. Capsule 1.4.44 kebalikannya (shake di accessibility service), jadi process death/One UI membunuh service itu = shake mati sampai rebind. Sekarang ShakeForegroundService khusus (specialUse, START_STICKY) memiliki monitor dual-channel zero-gap 1.4.44 apa adanya, lepas dari accessibility: prioritas foreground membuat process death jauh lebih jarang, bila proses dibunuh sistem me-restart service shake-nya sendiri, dan shake tetap firing (panel volume sistem via fallback ShakeVolumeBridge) walau accessibility/island mati. Start dari buka app, accessibility connect, toggle setting, boot, update app; berhenti bila shake dimatikan; penolakan background FGS start Android 12+ ditangkap+log, dicoba lagi di entry point foreground berikutnya. Notifikasi seminimal mungkin: channel IMPORTANCE_MIN senyap, tanpa badge/suara/getar, secret di lockscreen (One UI: section minimized/silent, praktis tanpa ikon status bar); notifikasi FGS benar-benar tak terlihat tidak bisa dari sisi app — user bisa menonaktifkan channel ini di setting sistem dan service tetap jalan (sama seperti channel persisten MacroDroid). Baterai: FGS sendiri negligible, sensor sama seperti 1.4.44 (50 Hz layar nyala saja, unregister layar mati, tanpa wakelock), biaya asli proses tetap resident. Batas jujur: force-stop dan jendela singkat restart proses yang dibunuh tetap menghentikan shake.
- Corner (1.4.50, Wafy 2026-12-28: 1.4.49 "dynamic island jadi kotak sudut membulat" + "yang lain juga terkesan salah semua"; menggantikan 1.4.49 extent=r dan 1.4.48 extent 1,6r): penyebab 1.4.49 kotak = normalisasi koefisien Apple ke extent=r mengecilkan radius efektif (inset diagonal 0,1907r vs circular 0,2929r, area potong 0,096r² vs 0,215r²). Audit SEMUA permukaan berdampingan lawan circular lama dalam render yang sama (qc-1410-audit-all-surfaces.png: island/sidepill/notch/expanded+info/volume+strip/tab+indikator/section/segmented+thumb/primary/pill button/chip/input/action/info/tile/artwork/sheet/badge/volume track; qc-1410-corner-zoom-pill.png: overlay sudut r34 + ujung pill zoom) dengan kandidat circular vs 1.4.48 ~1,6r vs 1.4.49 extent=r vs Apple mentah 1,528665r vs blend 1,15r/1,2r/1,3r. Apple mentah inset 0,2915r benar tapi extent 1,529r memakan tepi lurus (blob, keluhan 1.4.48); Apple murni 1,15r/1,3r inset 0,219r/0,248r tetap kurang rounded = GAGAL. Standar lolos: (1) permukaan KAPSUL radius >= setengah sisi pendek = CIRCULAR PERSIS, ujung island/sidepill/notch setengah lingkaran penuh seperti Dynamic Island Apple; termasuk tab bar r32+indikator r27, pill button r19, chip r16, input r22, badge r9, volume track, progress/equalizer, tombol strip r15 pada 30dp; (2) kartu/tombol non-kapsul = blend koefisien Apple tiga cubic Bézier (reverse-engineering publik 1.528665, 1.08849296, 0.86840694, 0.63149379, 0.07491139, 0.37282383, 0.16905956, dinormalisasi) 52,2% ke busur circular pada extent 1,2r — inset diagonal persis circular 0,2929r, area potong 0,225r², kelengkungan naik lembut dari tepi lurus, tepi lurus hanya kehilangan transisi ekstra 0,2r, tidak blob; (3) capsuleFade smoothstep 70%→100% radius/setengah-sisi memudarkan kurva+extent ke circular persis supaya morph expanded↔compact tidak pop. Konsentris tetap dalam = luar - padding, celah diagonal nested = padding persis, min sampel >=98,5% padding; skala semantik tetap (pill tinggi/2, expanded 34, volume 30, section 16, tile 8, artwork ~22%, info panel 22, tab 32+indikator 27 pad 5, segmented 10=thumb 8+2, sheet 24 atas). Strip 1.4.51: tombol 80x30dp radius = setengah tinggi persis (r15) ujung setengah lingkaran sejati, celah sampel ke kartu volume 3,74dp vs inset 4dp (sudut blend kartu lebih penuh dari circular, selisih sub-pixel), landscape identik terotasi di sidepill kamera fisik. Radius kapsul tidak boleh melebihi setengah sisi pendek: r25 konsentris 1.4.50 extent-nya 25 horizontal ter-cap 14 vertikal = sudut seperempat elips, itulah elips yang dilihat Wafy — konsentris kalah dari setengah lingkaran untuk ujung kapsul. Cakupan: island/sidepill/notch (background morph + outline clip), kartu volume, tombol strip, expanded/info/action/chip/input, panel, section/tile/segmented/tab, sheet atas, preview, clip artwork, track/fill volume, progress/equalizer, badge, mask ripple, Material via ContinuousCornerTreatment — aturan kapsul otomatis dari radius vs sisi pendek, jangan hardcode. GradientDrawable hanya lingkaran persis queue/privacy dot/avatar/idle kamera. Performa morph: 12 cubic per rect ke Path pakai-ulang tanpa alokasi, cache bila rect/radius tidak berubah, outline = path sama. Logika murni core/CornerRadius.kt (ContinuousCorner.SEGMENTS/CIRCULAR_SEGMENTS/capsuleFade), jangan hardcode radius/sudut baru di luar standar ini.
- Sidepill jiggling + sumbu (1.4.56, Wafy 2026-12-30 12:58 dari audit render): jiggling bukan overshoot spring — akar rebind+alpha dip tiap update progress/text/isPlaying, window/box swap awal+settle snap 0,5-1px, queue circle diam lalu lompat, clip Int vs bg float, slot chrono ikut lebar digit + bearing step. Sekarang: sig layout vs konten terpisah (update konten in-place tanpa rebind/morph/alpha dip), alpha hanya appearance/swap/volume (retarget aktivitas sama alpha=1, retract fade belakangan 0,45-0,98), box/window gambar satu ukuran tetap selama sesi (hanya tumbuh, tidak shrink di settle; touch saja yang resize), queue circle per-frame float translation gap 6dp konstan, hysteresis panjang 4dp + slot chrono tetap template tanpa bearing step, clip outline float saja, paritas panjang=hole + centre parity float. Sumbu: clamp landscape 6dp dihapus — sidepill centred persis di hole seperti portrait (boleh flush/X negatif), konten+circle ikut sumbu hole; volume tetap anchor tepi kamera compact tumbuh ke dalam. Portrait tidak berubah.
- Sidepill posisi portrait + jiggle intermiten (1.4.57, Wafy 2026-12-30 13:18 posisi tidak sesuai portrait + 13:20 jiggling kadang masih): posisi landscape = posisi portrait dirotasi persis — inset tepi kamera = max(0, jarak pusat hole ke tepi - ketebalan/2) + offsetY user (flush clamp portrait, BUKAN X negatif 1.4.56, BUKAN clamp 6dp lama), pusat sepanjang pill = pusat hole + offsetX terotasi (rotateOffset sama seperti privacy dot); konten+circle+volume anchor tepi compact itu. Box/window gambar ukuran tetap maksimum geometri sejak awal (expanded volume + panjang terpanjang + slack), tidak pernah resize selama tampil/sembunyi — grow-only 1.4.56 masih tumbuh pada morph terbesar pertama (volume expanded pertama/aktivitas terpanjang pertama/flip rotasi) = window pindah seframe sebelum relayout. Swap/retarget pill yang sedang tampil: konten rata-ujung end-tracking mengikuti ujung pill yang morph (bukan snap ke panjang final + slice clip), alpha swap lantai 0,45 tidak vanish; volume compact<->expanded = resize box sama tanpa dip/scale/offset; reappear saat retract shrink alpha tetap 1; kembali dari suppressed notch fade dari alpha saat ini (bukan reset 0). Portrait tidak berubah.
- Notch compact bebas tengah + action asli (1.4.58, Wafy 2026-12-30 13:40-13:41 + 14:17-14:18): notch landscape di tepi atas tengah tidak ada punch hole menghalangi, jadi compact notch BUKAN belah portrait — logo kiri, judul langsung di kanan logo mengalir bebas melewati tengah (weight 1, ellipsize hanya di ujung kanan), trailing/Answer rata kanan sesudah gap 8dp, identik ROTATION_90/270 seperti expanded (mirror kamera 1.4.17 dicabut, Answer tidak pindah sisi). Lebar mengikuti isi barisnya (pad 14 + logo + 8 + judul + trailing, kuantisasi 4dp) di dalam min/max notch user; judul panjang tumbuh sampai maksimum baru ellipsize, system menampilkan judul + nominal, nama ringing utuh. Expanded notch lebar/layout tidak berubah (keputusan Wafy), portrait compact tetap belah celah kamera asli. Expanded call/ongoing memakai action ASLI notifikasi (label + PendingIntent persis shade, Discord voice Hang Up merah/Unmute/Deafen), bukan tombol generik End/Open: parser tidak membuang action asli demi extras CallStyle, generik Decline/End/Answer hanya bila notifikasi tanpa action (suplemen hanya bila action asli kehilangan answer/decline esensial), expanded call menampilkan maks 3 action asli tanpa Open tambahan, label action ikut contentHash (Mute/Unmute rebind). Pengecualian WhatsApp: expanded cukup Reply saja (Reply/Balas/remote-input), tanpa Mark as read/Mute/Open; tanpa Reply fallback Open saja. App lain tetap baris dua action + Open.

- Pop-up view (1.4.59, Wafy 2026-12-30; diperbaiki 1.4.60): swipe down saat expanded (bukan tap) membuka app terkait Samsung pop-up view/freeform, bounds 60%x46% tengah (1.4.61; 94%x72% 1.4.60 terlalu besar), threshold 28dp + fling pendek; launch package sebagai task freeform baru dulu (MULTIPLE_TASK+LAUNCH_ADJACENT, task fullscreen lama menelan launch dan mengabaikan windowingMode) lalu contentIntent menyusul untuk deep link; HANYA notifikasi pesan/chat (Kind.MESSAGE, Wafy 14:49: panggilan buat apa) — panggilan/sistem/media/progress/live/navigation/timer/generic-sosial-non-pesan/ongoing/volume/panel/tools/input tidak memicu.
- Prioritas + pop-up + auto-expand (1.4.61, Wafy 2026-12-30 15:01/15:04/15:05): tangga persis ringing 100 > pesan 95 > sistem penting (payment/timer-done) 90 > navigation 80 > charging 75 > timer 70 > media 60 > live 55 > progress 50 > volume 48 > active call 45 > tool 25 > note 20 > generic 10 > persistent 5 (core/PriorityLogic.kt satu sumber). Charging dipisah dari SYSTEM 90 ke 75 di bawah navigation (Kind/permukaan/toggle sama), payment/timer-done tetap 90 di atas navigation. Volume transient punya rung eksplisit 48: boleh menutupi active call, tidak merebut ringing/pesan fresh (flick dikonsumsi, bukan fallback panel sistem; pesan fresh landscape di notch tidak memblokir volume sidepill), dan peek pesan/payment fresh menggantikan panel volume/tools yang terbuka. Pop-up bounds 60% lebar x 46% tinggi tengah (1.4.60 94%x72% terlalu besar, tinggi proporsional). Auto-expand tanpa tap hanya: ringing selalu, portrait pesan fresh/payment/timer-done/plugin alert-calendar peek; landscape notifikasi compact di notch; update konten ongoing (media/timer/nav/progress/live/charging/sistem, peek=false) tidak pernah auto-expand. GENERIC tidak lagi auto-expand (dulu menimpa nav/media, bertentangan setting "Pop open: new messages and calls") — compact/queue, tap expand. Dismiss expanded: hanya notifikasi antrean berikutnya yang naik expanded, ongoing naik compact.
- Island blank hitam (1.4.61, Wafy 15:11): host settled invisible/alpha<1/tanpa anak dari fade terinterupsi + sig render tidak berubah = refresh early-return selamanya, sembuh saat expand/update konten mengubah sig. Sig early-return (main/side/volume-side/in-place 1.4.56) wajib cek host settled benar-benar terpopulasi; artwork recycled fallback ikon/letter + rebind; gen animator reduced-motion terpisah dari morphGen fade (dulu end-callback selalu stale); watchdog aman core/BlankRenderLogic 700ms sesudah refresh, maks 2x per item, tidak saat spring jalan: finish fade macet, bersihkan sig, rebind.
- Expanded blank + call menguasai + volume mengganggu (1.4.62, Wafy 2026-12-30 15:24, screenshot 15:21): (1) Auto-expand blank hitam, teks "ppppp" vertikal, hanya tombol Open: root expanded ditambah ke host terkunci tanpa LayoutParams (WRAP_CONTENT) dan FLIP icon/title bisa macet di rect compact (sliver hijau di kamera, title hilang) tanpa watchdog menangkapnya karena alpha/anak normal. Root expanded/tools/inbox/stack sekarang MATCH_PARENT sendiri + addView eksplisit MATCH_PARENT, header/title/body/lines MATCH_PARENT; watchdog BlankRenderLogic juga repair konten settled lebih sempit dari 80% host atau transform FLIP/host non-identitas tanpa animasi; FLIP post basi (gen morph lama) tidak lagi mentransform konten baru. ExpandedLayoutTest (host tanpa LayoutParams seperti overlay) + BlankRenderLogicTest. (2) Active call selalu menguasai island, pesan tidak punya waktu: refresh memaksa preferredId=call setiap preferredId null — persis saat pesan fresh membersihkannya via keepPreferred — sehingga compact/queue/circle selalu call (45) mengalahkan pesan 95/sistem 90/navigation 80; dan onPeek hanya menggantikan expanded call/panel/notifikasi saat call aktif, jadi pesan di atas expanded media/navigation/timer dibuang. Sekarang active call tidak dipaksa: tanpa preferensi pemenang tangga yang tampil, call kembali sendiri sesudah peek berakhir/dismiss, tetap queue/circle selama pesan tampil; peek fresh menggantikan expanded apa pun di bawahnya di tangga (PriorityLogic.peekMayReplaceExpanded), kecuali ringing dan kartu yang sedang dipegang/dibuka user; takeover sticky juga untuk peek fresh di atas shown (sistem/payment same-id). (3) Volume bar mengganggu notifikasi expanded: showVolume hanya memblokir ringing/pesan fresh, expanded lain diganti volume. Sekarang island busy = expanded notifikasi/pesan/call/ongoing/inbox/stack (PriorityLogic.volumeBusy): flick ditelan tanpa panel sistem, kartu tetap; compact ongoing termasuk active call boleh ditimpa volume; landscape notifikasi expanded di notch tidak memblokir volume sidepill, ongoing expanded di notch memblokir. PriorityLogicTest busy/peek-replace.
- Silent ringing + global swipe-up clear + fluidity (1.4.63, Wafy 2026-12-31 07:30): swipe up while RINGING (compact or expanded, island/notch; sidepill outward = rotated up) SILENCES the call, never rejects — ringtone+vibration stop at once, call keeps ringing quietly in the system, island stays visible with red bell-off + "Silenced" (compact: dimmed caller + Silenced, Answer stays; expanded: "Silenced — still ringing", original Answer/Decline stay live; silencing from expanded shrinks to compact, second swipe-up on silenced compact does nothing). API research: TelecomManager.silenceRinger() is the exact stock volume-key behaviour but requires MODIFY_PHONE_STATE (signature/privileged) or the default-dialer role — Capsule has neither, so it is only a best-effort first layer (SecurityException expected on One UI). Working layer: notification-listener requestInterruptionFilter(INTERRUPTION_FILTER_ALARMS) (DND alarms-only: cellular ring+vibration off, alarms still sound) + HINT_HOST_DISABLE_CALL_EFFECTS + STREAM_RING mute for VoIP ringtones; ringer-mode silent only as no-listener fallback with policy access. Previous filter/ringer/stream state restored the moment the call stops ringing (answered/ended/missed, IslandRepository mutation hook + 30s watchdog re-check + listener-disconnect restore; user DND never forced back to ALL; own DND/ringer glimpses suppressed). Left silent: no wakelock/polling/extra rendering, speaker+vibrator power saved, call stays CALL_STATE_RINGING (caller hears ringback) until carrier/app timeout = missed call; side effect: other notifications quiet (alarms excepted) during that ringing window. Honest limit: a VoIP app vibrating via its own Vibrator call cannot be stopped by any public API — needs Wafy's real-call test (cellular + WhatsApp). Pure core/CallSilenceLogic + core/CallSilencer + IslandActivity.silenced preserved across re-posts. Clear global: swipe up clears compact AND expanded on island+notch (raw-tracked in forward() so action buttons cannot swallow it, 28dp portrait/14dp notch; poni 14dp), sidepill outward-to-camera-edge is the same rotated up; sideways/along-pill ONLY switches queue (expanded sideways with no queue now does nothing instead of collapsing); active call/panel swipe-up only collapses; swipe-down expanded message pop-up 60% and volume hide/expand unchanged. Pure core/GestureLogic (upAction matrix) + GestureLogicTest/CallSilenceLogicTest. Fluidity: pill follows the finger while swiping (rubber-band dragOffset, translation only on pillWrap/sideWrap, dragActive guard on bubble reset, reduced-motion off) and settles back on release with one soft spring overshoot (0.42/0.72, settle-simulation test: <=1 sign change, no jiggle); morph spring damping eased 0.86->0.78 expand / 0.92->0.84 collapse (one spring island+sidepill, settle thresholds unchanged — 1.4.56/57 jiggle and 1.4.61/62 blank paths untouched).
- Shake drop fix (1.4.64): kandidat kuat yang tidak qualify tidak boleh memakan window retry — onset naik sideways segar setelah umur kandidat >350 ms me-restart kandidat berapa pun peak-nya (guard jalan: baseline berkelanjutan tinggi/bobbing vertikal tetap menolak), cooldown 400 ms (bukan 800), watchdog safety-net di HandlerThread khusus bukan main looper + thread sensor urgent priority, timestamp sensor mundur >1 detik = epoch baru (gate terima + detektor reseed), FGS onTaskRemoved self-restart AlarmManager allowWhileIdle ~1 detik hanya bila shake enabled (swipe recents One UI), logcat CapsuleShake gap sample >400 ms throttle 5 detik tanpa wakelock. Threshold sensitivitas tidak berubah tanpa trace.
