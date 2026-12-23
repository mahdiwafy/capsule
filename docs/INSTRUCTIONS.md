# Capsule — Instruksi Final (beku, satu halaman)

Sumber kebenaran tunggal mulai 1.4.2, diperbarui 1.4.5. Aturan lama yang bertentangan kalah.
QC lama tidak reliable: diganti unit test + test HP asli oleh Wafy.
Jangan klaim QC lolos.

## Berlaku
- Ongoing di kamera. Notifikasi landscape poni atas-tengah compact,
  tap expand. Ringing expand dulu, prioritas hanya ringing.
- Active call ongoing biasa: bisa digeser, tidak hilang, di bawah
  pesan dan senter.
- Privacy dot satu, di dalam island, mepet kiri kamera, otomatis
  sejajar sumbu kamera, tidak blink. Posisi bisa digeser user
  (offset X/Y di Settings, default 0 = posisi otomatis).
- Volume menyatu island, relative sliding, dua slider media +
  in-call hanya saat telepon. Varian: System / Dynamic Island / Panel.
- Panel satu halaman, info kiri, slider kanan, tanpa scroll.
- Animasi Apple cepat di awal lambat di akhir, smooth di A51.
- Rain alert cek otomatis tiap 30 menit, seinformatif mungkin.
- Backup/restore semua, outline opsi, logo biru, update checker.
- Pill lebar minimum dan maksimum adalah setting user (slider di
  Settings; default minimum Auto = lantai geo.compactW, maksimum
  340dp, sama seperti 1.4.2). Konten menyesuaikan lebar itu
  (ellipsize di dalam batas), bukan pill melebar tanpa batas.
- Expand: circle ketumpuk di belakang pill sampai tidak kelihatan,
  bukan kegeser ke samping.
- Circle landscape sejajar poni, ukuran sama dengan poni (skala
  circle user mengalikan ukuran dasar itu; default 100% = sama).
- Kustomisasi dibuka semua (1.4.4): lebar + panjang poni landscape,
  ukuran circle, ukuran side pill, ukuran privacy dot — selain pill
  min/max, posisi dot, tinggi/lebar pill, offset, hole, roundness,
  opacity, pop-up yang sudah ada. Default semua = perilaku 1.4.3.
- Setiap halaman kustomisasi (Look: Theme/When Idle/Size/Landscape/
  Pop-ups/Fit, dan Behaviour) preview-nya langsung di punch hole HP
  lewat overlay island asli (geometri asli), bukan gambar di layar
  settings — gambar decoy 1.4.4 berbeda dari HP asli (Wafy 1.4.5).
  Preview selalu tampak selama halaman terbuka dan mengikuti yang
  di-custom live saat slider digeser: slider min width preview
  selebar min persis, max width selebar max persis, poni landscape
  asli flush atas tengah walau HP portrait, dot asli di posisi/
  ukuran aslinya, begitu juga circle/offset/hole/pop-up/volume.
  Keluar halaman/app background: preview hilang, island asli balik.
  Ringing call tetap menang; peek notifikasi asli mengambil alih
  lalu preview kembali; pesan yang masuk ditahan expiry-nya supaya
  tidak hilang permanen di belakang preview.

## Dieliminasi
OTP extraction, tools duplikat QS, plugin eksternal, halo/blur,
nama Poni, package lama, call mengunci island, call circle kaku,
slider pill besar, QC gate lama.
