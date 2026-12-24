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
- Lebar pill: minimum 100–160dp (default 120), maksimum
  130–200dp (default 180), slider user di Settings. Nilai lama
  di-clamp masuk range; minimum tidak pernah melebihi maksimum
  (slider berpasangan). Konten menyesuaikan lebar itu (ellipsize),
  bukan pill melebar tanpa batas. Tidak ada setting Width % —
  redundan dengan min/max (dihapus 1.4.6).
- Circle antrean menyesuaikan ukuran pill/notch/side pill
  otomatis. Tidak ada setting Circle size (dihapus 1.4.6).
- Expand portrait: circle ketumpuk di belakang pill sampai tidak
  kelihatan, bukan kegeser ke samping.
- Kustomisasi landscape dalam dp absolut, bukan persen (1.4.7):
  notch width 150–320dp (default 210), notch length 24–56dp
  (default 36), side pill 28–64dp (default 42), notch touch area
  0–48dp (default 28 = grab room lama). Nilai persen lama
  dimigrasi saat dibaca (100% = default baru). Selain itu: ukuran
  privacy dot, pill min/max, posisi dot, tinggi pill, offset,
  hole, roundness, opacity, pop-up.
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
