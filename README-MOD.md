# TeleDrive — Modifikasi Pribadi

Modifikasi pribadi dari [Mahmud0808/TeleDrive](https://github.com/Mahmud0808/TeleDrive),
berlisensi **Apache-2.0** (lihat `LICENSE`). Atribusi dan lisensi asli dipertahankan.
Bukan aplikasi resmi Telegram dan bukan rilis resmi pembuat aslinya.

## Perubahan

1. **Chip kategori di layar File**: Semua / Foto / Video / Audio / Dokumen / APK / Lainnya,
   lengkap dengan jumlah file per kategori. Voice note (audio/ogg) masuk kategori Audio.
   Kategorisasi memakai `FileCategory` bawaan TeleDrive; "Lainnya" mencakup
   OTHER + ARCHIVE + BOOK.
2. **Folder**: fitur asli TeleDrive (tombol buat folder di toolbar layar File).
3. **Tanpa iklan**: TeleDrive asli memang tanpa iklan.
4. **Pesan Tersimpan sebagai tujuan upload: belum ditambahkan.** Arsitektur TeleDrive
   menyimpan file di channel privat khusus dengan metadata di caption; menjadikan
   Pesan Tersimpan sebagai drive butuh perombakan penemuan drive, indeks, dan enkripsi,
   jadi tidak dikerjakan agar tidak merusak fungsi inti.

## Build

APK arm64 dibangun lewat GitHub Actions (`.github/workflows/build-android.yml`),
ditandatangani keystore debug yang dibuat di runner. Karena tanda tangan berbeda
dari rilis resmi, uninstall versi resmi dulu sebelum instal versi mod ini.
