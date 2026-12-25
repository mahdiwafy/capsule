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
  - ISLAND (side pill di kamera): semua ongoing — now playing,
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
  hanya fill yang berubah.
- Hide in landscape default NONAKTIF (opt-in saja).
- Panel satu halaman, info kiri, slider kanan, tanpa scroll.
- Animasi Apple cepat di awal lambat di akhir, smooth di A51.
- Rain alert cek otomatis tiap 30 menit, seinformatif mungkin.
- Backup/restore semua, outline opsi, logo biru, update checker.
- Lebar pill: minimum 80–180dp (default 120), maksimum
  110–260dp (default 180), slider user di Settings (rentang
  dilebarkan 1.4.15, Wafy: jangan pelit kasih angka minimum). Nilai lama
  di-clamp masuk range; minimum tidak pernah melebihi maksimum
  (slider berpasangan). Konten menyesuaikan lebar itu (ellipsize),
  bukan pill melebar tanpa batas. Tidak ada setting Width % —
  redundan dengan min/max (dihapus 1.4.6).
- Circle antrean menyesuaikan ukuran pill/notch/side pill
  otomatis. Tidak ada setting Circle size (dihapus 1.4.6).
- Expand portrait: circle ketumpuk di belakang pill sampai tidak
  kelihatan, bukan kegeser ke samping.
- Kustomisasi landscape sama dengan portrait (1.4.15, Wafy):
  notch pakai minimum/maximum width seperti pill (minimum
  120–280dp, maksimum 140–480dp; fresh default 180/260), konten
  notch menyesuaikan lebar di dalam rentang itu (rapat, tidak
  menyebar ke dua tepi), cap layar/circle tetap menang, ringing
  boleh melewati maksimum sampai cap. Lebar tetap lama
  (notch_width_dp / persen) dimigrasi jadi min = max = lebar itu
  (di-snap ke grid 5dp) supaya tampilan tidak lompat. Halaman
  Landscape strukturnya setara Size/Fit: Minimum/Maximum width,
  notch length 20–72dp (default 36), notch touch area 0–64dp
  (default 28), side pill width 24–80dp (default 42) +
  minimum/maximum length seperti lebar pill/notch (1.4.16,
  Wafy: side pill jangan kelewat — minimum 70–240dp, maksimum
  90–420dp, default 80/200 mengapit panjang alami lama
  ~80–115dp jadi tampilan tidak lompat; konten menyesuaikan
  di dalam rentang; konten mulai dekat kamera: logo di sisi
  leading lubang, label di sisi trailing, jarak dari tepi
  lubang diatur slider "Side pill camera margin" 0–80dp
  (default 8dp, 1.4.20, Wafy — pin-ujung 1.4.19 membuat titik
  mulai konten terlalu jauh dari kamera saat pill panjang;
  sisa panjang jadi padding ujung membulat, margin di-clamp
  supaya konten tidak overflow ujung saat cap menang);
  logo aplikasi TIDAK dirotasi, tegak seperti
  portrait di kedua arah landscape, hanya label/timer yang
  berotasi membaca searah pill; cap
  layar/circle antrean selalu menang), lalu Roundness,
  Animation speed, Privacy Dot (key bersama portrait, bukan
  duplikat). Semua dalam dp absolut, bukan persen. Rentang slider
  jangan pelit (Wafy 2026-12-25).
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
  logo di ujung sisi kamera.

- Transisi landscape kiri <-> kanan instan (1.4.18): DisplayListener memicu recompute geometri + render di frame yang sama; timer resync 120-2000ms hanya jaring pengaman bounds lag, bukan jalur utama flip.
