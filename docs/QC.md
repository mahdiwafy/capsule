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
