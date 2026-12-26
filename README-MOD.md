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
4. **Voice note & GIF terusan ikut terindeks**: pesan `MessageVoiceNote` dan
   `MessageAnimation` yang diteruskan ke channel drive kini dipetakan jadi file
   (voice note masuk kategori Audio, nama `voice-<tanggal>-<id>.ogg`), sama seperti
   foto/video/dokumen terusan. Sebelumnya keduanya dilewati saat sync.
5. **Pesan Tersimpan sebagai tujuan upload: belum ditambahkan.** Arsitektur TeleDrive
   menyimpan file di channel privat khusus dengan metadata di caption; menjadikan
   Pesan Tersimpan sebagai drive butuh perombakan penemuan drive, indeks, dan enkripsi,
   jadi tidak dikerjakan agar tidak merusak fungsi inti.

6. **Pemutar voice note & audio**: build mod sebelumnya tidak menyertakan decoder
   FFmpeg bawaan TeleDrive, sehingga audio yang tidak didukung perangkat
   (termasuk Opus voice note) gagal diputar. Workflow kini membangun ekstensi
   FFmpeg Media3 dengan decoder ac3/eac3/dca/truehd/opus/vorbis/flac/alac dan
   mengutamakannya; renderer Opus perangkat lunak Concentus tetap ada sebagai
   cadangan terakhir. Extractor kontainer kini dipilih eksplisit dari MIME type
   indeks (Ogg/MP4/MKV/MP3/FLAC/WAV/AAC) karena URI streaming sintetis tidak
   punya ekstensi. Layar error pemutar menampilkan codec/MIME dan kode error
   agar kegagalan berikutnya bisa didiagnosis dari screenshot.
7. **Pencarian per kategori**: kolom "Cari di kategori ini…" di bawah chip kategori
   menyaring nama file di dalam folder dan chip yang sedang aktif.
8. **Tandai offline sekali tap**: ikon pin di baris file (tampilan daftar) menandai
   file untuk diunduh dan dibuka offline; tap lagi untuk melepasnya.
9. **Urutkan file** (nama/ukuran/tanggal/dll) dan **sampah dengan hapus otomatis
   30 hari** adalah fitur bawaan TeleDrive: urutan lewat ikon Sort di toolbar layar
   File, sampah dibersihkan otomatis oleh `TrashCleanupWorker` sesuai pengaturan
   (default 30 hari, bisa diubah di Pengaturan > Penyimpanan).
10. **Caption metadata `td1:{...}` tidak bisa disembunyikan** tanpa merusak indeks:
    caption itulah manifest yang dipakai membangun ulang indeks dan folder saat
    instal ulang/login ulang. Menghapusnya membuat file tidak dikenali aplikasi.
    Pada drive terenkripsi caption tampil sebagai `tde1:` + base64 terenkripsi
    sehingga isinya tidak terbaca.

## Build

APK arm64 dibangun lewat GitHub Actions (`.github/workflows/build-android.yml`).
Bila secret `ANDROID_KEYSTORE_BASE64` diisi (keystore PKCS12/JKS base64, alias
`androiddebugkey`, password `android`), APK ditandatangani keystore itu sehingga
update berikutnya bisa menimpa instalasi sebelumnya. Tanpa secret, keystore debug
dibuat baru di runner dan tanda tangannya berbeda antar-build. Karena tanda tangan
berbeda dari rilis resmi, uninstall versi resmi dulu sebelum instal versi mod ini.
