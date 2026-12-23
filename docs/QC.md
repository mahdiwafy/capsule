> DEPRECATED 1.4.2: QC gate ini tidak reliable (lolos di server, gagal di HP asli). Diganti unit test + test HP asli oleh Wafy. Lihat docs/INSTRUCTIONS.md. Jangan klaim QC lolos.

# QC gate — wajib sebelum rilis dinyatakan selesai

Aturan permanen mulai **Capsule 1.3.5** (Wafy, 23 Dec 2026, setelah slider
ganda 1.3.4 yang jelek lolos: dua pill besar bertumpuk dalam oval hitam).
**Tidak ada rilis yang dinyatakan selesai/release-ready sebelum gate ini
lolos.** Screenshot yang hanya dibuat tapi tidak dilihat = belum QC.

## 1. Render semua state yang berubah, lalu LIHAT

Render dengan Robolectric native graphics (view asli, ukuran dp asli):

```
./gradlew :app:testDebugUnitTest --tests "*ScreenshotTest*" -Pscreenshots=record
```

State wajib (tambah state lain yang ikut berubah di rilis itu):

1. Slider satu (media saja)
2. Slider dua (media + in-call, saat telepon aktif)
3. Panel shake (info kiri, slider kanan)
4. Landscape vertikal
5. Notifikasi peek / expanded
6. Call ringing
7. Call active

Bukti 1.3.5: `docs/screenshots/app/qc-135-volume.png` (state 1–4) dan
`docs/screenshots/app/qc-135-states.png` (state 5–7), dirender oleh
`ScreenshotTest.qc135` dengan label per state. Rilis berikutnya: buat
render `qc-<versi>-*.png` yang sama dan simpan di repo.

## 2. Checklist per state (semua harus lolos)

- [ ] Proporsi ramping, bukan oval/kapsul besar; tidak ada ruang kosong berlebihan
- [ ] Tidak kepotong punch-hole kamera (kartu di bawah kamera)
- [ ] Teks/persen terbaca, tidak terpotong, sejajar dengan ikon/track
- [ ] Ikon kecil, sejajar antarbaris/antar kolom
- [ ] Tidak menutupi UI berlebihan (ukuran kartu sekecil yang masuk akal)
- [ ] Privacy dot di dalam island, tidak dobel dengan dot sistem, tidak menimpa ikon/teks
- [ ] Fill muted, teks/ikon putih di atas hitam island (gaya Apple, bersih)

Bila ada yang gagal: perbaiki, render ulang, lihat lagi. Ulangi sampai
lolos — jangan nyatakan selesai dengan visual jelek.

## 3. Test notifikasi nyata (Redroid / perangkat)

Bila Redroid (atau perangkat uji) tersedia dan RAM aman: install APK,
aktifkan accessibility + notification listener, kirim notifikasi nyata,
screenshot island tampil, dan periksa dengan checklist di atas.

Bila Redroid belum siap / RAM sempit: **catat alasannya di laporan rilis**
dan pakai render Robolectric sebagai bukti sementara. Jangan mengganggu
Redroid/layanan lain demi QC.

Catatan 1.3.5: saat QC dijalankan container Redroid belum ada di server
(agen lain sedang memasangnya) — bukti visual 1.3.5 adalah render
Robolectric di atas; test notifikasi nyata menyusul saat Redroid siap.

## 4. Laporan QC di handoff rilis

Setiap rilis melaporkan: hasil per state (lolos/tidak), path bukti
screenshot, temuan yang diperbaiki selama QC, dan status test notifikasi
nyata (hasil, atau alasan belum bisa).

## 5. Instruksi Wafy — yang masih berlaku vs yang dieliminasi (permanen, 1.3.6)

QC wajib cek regresi terhadap daftar ini tiap rilis. Instruksi yang
sudah dieliminasi TIDAK boleh hidup lagi; instruksi berlaku tidak
boleh hilang diam-diam (poni landscape hilang di 1.3.5 karena QC
tidak mengecek daftar ini).

### Masih berlaku — cek tiap rilis

- [ ] **Poni landscape**: ongoing di kamera sisi (side pill),
  notifikasi poni atas-tengah compact, tap expand, ringing expand
  dulu. Default TIDAK hide landscape (hide = opt-in).
- [ ] **Privacy dot satu, konsisten semua state** (audit 1.3.7):
  ukuran sama 7dp, warna sama (kamera hijau/mic oranye), posisi kiri
  kamera di compact/expanded/volume/panel/ringing/active portrait;
  landscape di side pill atas kamera, dot poni hanya bila side pill
  tidak tampil (tidak pernah dua dot); tidak blink/hilang saat
  morph (alpha tidak ikut crossfade), tidak menimpa ikon/avatar/
  teks (nama ringing compact reserve ruang), tidak bertabrakan
  dengan call circle kiri jauh, tidak dobel dot sistem.
- [ ] **Volume menyatu island**: slider morph dari island itu
  sendiri, satu bentuk — portrait island tumbuh mengelilingi kamera
  (strip kamera + baris slider), landscape poni tumbuh jadi volume
  island flush atas. Bukan kartu terpisah tengah/bawah/samping.
- [ ] **Relative sliding**: drag mengikuti delta jari dari titik
  mulai, tap tidak melompat.
- [ ] **Dua slider media + in-call** saat telepon aktif, satu saat tidak.
- [ ] **Varian shake persis System / Dynamic Island / Panel.**
- [ ] **Panel: info kiri, slider kanan** (yang ditap/digeser kanan).
- [ ] **Animasi Apple**: cepat di awal, lambat di akhir
  (front-loaded ease-out / spring ζ≈0.86), morph tanpa layout
  per-frame, tidak ada frame hitam kosong, teks tidak terpotong.
- [ ] **Shake selalu aktif tanpa buka app**: listener register
  lagi setelah screen off/on, lock/unlock, dan service restart
  (retry + watchdog), tetap hanya screen-on unlocked (baterai).
- [ ] **Rain alert** benar-benar fire (jendela 60 mnt, sudah hujan
  pun alert, maks 1x/2 jam).
- [ ] **Notifikasi saat call**: ringing tertinggi & eksklusif;
  **active call di bawah semua notifikasi** (message/system/generic
  ambil main spot portrait/poni, compact + expanded), call jadi
  circle kecil **di samping notifikasi** (kiri/kanan bebas,
  1.3.9 — tidak kaku kiri jauh; bukan hilang saat expanded),
  kembali morph halus hanya setelah notifikasi expire/dismiss —
  tidak ada timer yang menyambar balik. Landscape: side pill
  mengalah (tidak dobel), tap circle kiri buka kartu call.
- [ ] **Logo biru** glass pill (ikon launcher + README).
- [ ] **Outline opsi** on/off berfungsi semua bentuk.
- [ ] **Backup/restore** setting utuh, backup lama tetap bisa restore.
- [ ] Expanded proporsional: tidak ada ruang kosong kanan
  berlebihan; landscape maks ~380dp standar.
- [ ] Side pill landscape pendek proporsional, tidak panjang kosong.

### Sudah dieliminasi / diganti — jangan dihidupkan lagi

- Slider capsule/pill gemuk 48dp & oval hitam (diganti baris tipis
  1.3.5); volume card drop di bawah kamera terpisah (1.3.4, diganti
  morph menyatu 1.3.6); slider vertikal landscape kartu tinggi
  tengah-atas (diganti poni volume 1.3.6).
- Privacy dot pojok kartu / pojok kanan atas dekat dot sistem.
- Active call prioritas tertinggi mengunci island & memfilter
  notifikasi (diganti: di bawah MESSAGE, 1.3.6); transisi queue
  menyambar satu langkah.
- Hide landscape sebagai default; expanded landscape 470/560/640dp;
  side pill tetap 140–180dp.
- Shake wiggle dua arah / shake keras; slider absolut tap-to-jump;
  varian slider selain tiga di atas.
- Patch premium / unlock fitur berbayar app lain; PR upstream
  tanpa diminta; install/release tanpa perintah Wafy.

### Cara cek per item

Screenshot QC state berubah (render + DILIHAT, proporsi dinilai
kritis) untuk visual; unit test untuk logika (prioritas call,
relative sliding, rain window, backup); Redroid notifikasi nyata
bila tersedia. Laporkan hasil per item di handoff rilis — item
yang tidak dicek disebut tidak dicek, bukan dianggap lolos.

## 6. Hasil QC 1.3.6

Bukti: `docs/screenshots/app/qc-136-portrait.png` (compact →
volume single/dual menyatu kamera, dot kiri kamera) dan
`qc-136-landscape.png` (side pill + poni compact, poni volume,
expanded notifikasi/DND 380dp). Detail per item di CHANGELOG 1.3.6
dan laporan rilis.

## 7. Hasil QC 1.3.7

Bukti: `docs/screenshots/app/qc-137-portrait.png` (notifikasi compact/
expanded + call circle kiri jauh, ringing, volume dual, panel) dan
`qc-137-landscape.png` (poni + call kiri, side pill + dot, expanded).
Privacy dot dicek per state: compact, expanded, landscape side pill +
poni, volume, call ringing/active + call-kiri, panel shake — satu
ukuran/warna/posisi kiri kamera, tidak blink saat morph.

## 8. Frame-sequence morph QC (permanen, 1.3.8)

Screenshot statis tidak cukup: 1.3.7 lolos QC statis tapi di video
Wafy privacy dot blink/pindah antar state. Setiap perubahan morph/
dot/volume/call wajib dicek sebagai **urutan frame** (minimal 5 frame:
compact → morph awal → tengah → expanded → shrink), dilihat berurutan.
Checklist per frame: dot satu, posisi sama persis, tidak blink/hilang/
dobel/pindah kanan; tidak ada frame hitam kosong; teks tidak terpotong;
volume menyatu island/side pill; call kiri menutup green chip.
Render bukti: `qc-138-frames.png` (frame morph + side-pill volume).
Redroid: notifikasi nyata + screenshot berurutan bila tersedia.

## 9. Hasil QC 1.3.8

Bukti render frame-sequence `docs/screenshots/app/qc-138-frames.png`;
unit test penuh + assembleRelease; Redroid notifikasi nyata dicatat di
laporan rilis. Batas: Redroid tanpa punch-hole/One UI/green chip Samsung.

## 10. Hasil QC 1.3.9

Frame-sequence `docs/screenshots/app/qc-139-frames.png`: dot satu,
posisi kanan/bawah baru sama persis tiap frame, call circle adjacent
di samping notifikasi (tidak kiri jauh kaku), pesan tidak tergeser.
Preview time = expand->shrink; Pill time slider 0-15s default 6s
mengatur durasi pill sebelum hilang. Redroid dicatat di laporan rilis.

## 11. Ukur otomatis — aturan permanen (1.4.0, Wafy)

**Semua yang bisa diukur otomatis, ukur otomatis — tidak usah manual,
dan jangan sampai regresi lagi.** Penilaian visual manual tetap wajib
(§1–2: render DILIHAT, proporsi dinilai), tapi tidak pernah jadi
satu-satunya bukti untuk hal yang punya angka.

- **Geometri dari bounds, bukan offset manual.** Posisi/ukuran island,
  privacy dot, dan batas kamera diturunkan otomatis dari cutout rect
  (centre + diameter efektif), status bar, dan screen bounds di
  `computeGeo`. Offset dp manual per-perangkat (mis. nudge dot
  +4dp/+3dp di 1.3.9) dilarang: itu yang bikin dot meleset dari sumbu
  kamera di HP Wafy.
- **Unit test geometri** untuk setiap rumus posisi baru/berubah
  (pusat island, dot, slot teks, circle) dengan nilai px eksplisit.
- **Analisis piksel screenshot/render QC**: ukur dari bitmap-nya —
  pusat island vs pusat kamera, centroid privacy dot vs posisi
  turunan cutout, piksel teks di zona kamera/gap (harus 0), lebar
  kartu — dengan toleransi tertulis (pusat ≤1px, dot ≤2px pada
  render xhdpi) dan nilai hasil ukur dicetak (`QC140-MEASURE ...`)
  serta dilaporkan di handoff rilis (nilai px/dp, toleransi,
  lolos/gagal). Assert di test, bukan cuma print: regresi geometri
  harus menggagalkan build.
- **Redroid**: screenshot notifikasi nyata juga diukur pikselnya
  (pusat island vs pusat layar/kamera semu, batas hitam island)
  dengan toleransi tertulis; batas Redroid (tanpa punch-hole/One UI)
  tetap dicatat.
- Item checklist §5 yang terukur (dot satu/posisi, island terpusat,
  teks tidak di belakang kamera, circle tidak menggeser) dibuktikan
  dengan angka di atas; item yang tidak terukur tetap dicek visual/
  unit test dan dilaporkan apa adanya.

## 12. Hasil QC 1.4.0

Render + ukur piksel `docs/screenshots/app/qc-140-frames.png`
(`ScreenshotTest.qc140`, xhdpi density 2.0, kamera semu centre
393px, d 48px): compact judul panjang + 2 circle, expanded + 2
circle, frame-sequence morph 5 frame. Hasil ukur otomatis
(toleransi pusat ≤1px, dot ≤2px, teks-di-gap = 0):

- Compact: islandCentre 392.5px vs cameraCentre 393px, err 0.5px;
  dotCentre (357.5, 35.5)px vs expected (358, 36)px, err (0.5, 0.5)px;
  textPixelsInCameraGap = 0, textPixelsRightOfGap = 1461.
- Expanded + 2 circle: cardCentre 392.5px, err 0.5px, cardWidth
  722px = expected 722px; dot err (0.5, 0.5)px.
- Morph frame 1–5: islandCentre err 0.5px dan dot err (0.5, 0.5)px
  di semua frame (dot tidak blink/pindah, pusat tidak bergeser).
- Unit test geometri: `PrivacyDotLogicTest` (dot dari cutout bounds,
  dua ukuran HP) + `MorphLogicTest` (lebar compact simetris, circle
  tidak menggeser pusat, clamp expanded) — lolos, suite penuh lolos.
- Redroid (720x1280, dpi 320, tanpa punch-hole): APK 1.4.0 install
  sukses, notifikasi nyata tampil expanded terpusat — ukur piksel
  screenshot: blackBounds y=60px 19..700, centre 359.5px vs screen
  centre 360px, err 0.5px (tol 1px); idle pill centre 359.5px.
  Video QC screenrecord: idle -> compact pill -> expanded ->
  expanded + queue circle -> shrink compact dua circle simetris ->
  idle. Batas Redroid: rotasi display tetap 0 (landscape poni tidak
  bisa direkam di Redroid), tidak ada dialer (call circle nyata
  tidak bisa), kamera/mic tidak memicu privacy dot — ketiganya
  dibuktikan render + ukur piksel qc140 dan unit test di atas.
- Catatan: `ScreenshotTest` verify untuk render lama
  (island-01/island-06) sudah gagal di HEAD 1.3.9 sebelum perubahan
  1.4.0 (drift render lama) — bukan regresi 1.4.0, tidak di-record
  ulang diam-diam.

## 13. Hasil QC 1.4.1
Active call = ongoing biasa prioritas 45, di bawah message/system/senter(88)/timer/media/live/progress; ringing tetap 100 eksklusif. Call tidak dipaksa side/preferred, bisa digeser queue, tidak hilang selama diangkat. Pill compact lebar terukur konten tanpa lantai factor. Bukti qc-141-frames.png + ukur otomatis + video Redroid di laporan rilis.
