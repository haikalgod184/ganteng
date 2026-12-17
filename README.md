# OMNIVISION CORE

Aplikasi computer vision Android (Kotlin + CameraX), dibangun sepenuhnya dari HP.

## Cara kirim kode
1. Unggah file `drop-XX-nama.zip` ke root repo (Add file > Upload files).
2. Workflow `Build OMNIVISION CORE` membongkar zip, meng-commit hasilnya, meng-compile APK, lalu menerbitkannya di tab Releases.
3. Unduh `omnivision-core-buildN.apk` dari Releases (atau lewat link di Summary run) dan pasang.

## Catatan
- Kunci tanda tangan `app/omnivision.keystore` dibuat otomatis sekali dan bersifat publik. Hanya untuk tes pribadi, jangan dipakai untuk rilis.
- Aplikasi tidak meminta izin internet. Kamera dipakai hanya saat layar aplikasi terbuka; tidak ada rekaman dan tidak ada unggahan gambar.

## Status
- Step 2: kamera live (CameraX), balik kamera, senter, zoom, dan HUD dengan FPS, latensi, luma, dan RAM yang diukur nyata.
