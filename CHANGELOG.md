# Changelog

Format: [Keep a Changelog](https://keepachangelog.com/id-ID/1.1.0/); versi mengikuti SemVer.

## [0.2.0] — platform dua lingkungan

### Ditambahkan
- **Backend** (`backend/`): API Personal dan Enterprise terpisah; autentikasi, RBAC, isolasi tenant, enkripsi saat tersimpan, audit rantai hash, XNAI (chat, vision, terjemahan, transkripsi, saran balasan), knowledge base, tugas/proyek/pengumuman/rapat/laporan/analitik, registri kacamata, CLI operator (backup/restore/retensi/rotasi kunci). 108 tes otomatis.
- **Firmware** (`firmware/`): firmware kacamata ESP32-S3 (kamera, mikrofon PDM, speaker bone-conduction, BLE, autentikasi HMAC, LED kamera, saklar privasi, deep sleep) + inti protokol teruji di host.
- **Protokol BLE v1** (`docs/protocol/`) dengan pembangkit konstanta C++/Kotlin dan vektor uji lintas implementasi.
- **Aplikasi**: layar Welcome (Personal/Enterprise), Akun & Server, klien API, sesi terenkripsi, Enterprise berbasis server, klien BLE kacamata + asisten gestur, hapus akun.
- Deploy: Docker, Compose, HTTPS otomatis (Caddy), pembuat secret.
- Dokumentasi: arsitektur, protokol, hardware, operasi, keamanan, kebijakan, status jujur, panduan Play Store.

### Diubah
- PIN: SHA-256 tanpa salt → PBKDF2-HMAC-SHA256 + HMAC kunci Keystore + lockout (hash lama dimigrasi saat unlock berikutnya).
- Memori lokal dienkripsi dengan Android Keystore (data lama dimigrasi saat dibaca).
- `XnaiRepository`, `VisionRepository`, `TranslationRepository` memakai server SmartEyeX (sebelumnya endpoint kosong).
- Layar Perangkat dapat di-scroll dan memuat kartu kacamata.

### Diperbaiki (hasil CI pertama)
- `OrgRepository.kt`: komentar KDoc memuat `/*` yang di Kotlin membuka komentar bersarang tak tertutup; ekstensi `JSONObject.opt` bentrok dengan anggota `opt` bawaan (diganti `optStr`). Semua error `OrgScreen` di log CI adalah turunan dari dua masalah ini.
- CI kini menjalankan `tools/check_kotlin.py` sebelum Gradle (mendeteksi komentar bersarang tak tertutup).

### Dipertahankan
- Seluruh fitur lokal yang sudah berfungsi; papan tugas lokal lama tetap dapat dibuka dari layar Enterprise.

## [0.1.0]
- Aplikasi Android awal (UI, fitur lokal, privasi, reminder, memori).

## Audit increment — 2026-11-05

- Added audit-log events for Educational Mode student roster additions/removals and narrowed duplicate handling to SQLite uniqueness violations.
- Corrected Educational Mode policy feature lists so returned `allowed_features` always matches the active policy toggles.
- Enforced Educational Mode session duration on API access, persisted expiry, and recorded expiry in the audit log; added a regression test.
- Added all 8 Education API operations to the OpenAPI route generator and regenerated the committed YAML.
- Hardened Android PIN verification to fail closed when Android Keystore HMAC is unavailable; enforce the four-digit PIN contract and clear the PBKDF2 password spec.
- Replaced the misleading Typography placeholder note with the actual Material 3 type-scale declaration.
- Added the QA/release-readiness audit and removed unsupported SQLite capacity claims from operations documentation.


## Integrasi lanjutan — 2026-11-05

### Ditambahkan
- Android Educational Mode: Teacher/Student panels tersambung ke API server untuk kelas, roster, sesi, policy, kuis, progress, tutor, dan terjemahan; UI lama tetap dipertahankan.
- Quiz server-side dengan answer key terenkripsi dan tidak diekspos kepada siswa; penilaian dan agregasi progress dilakukan backend.
- Tutor privat adaptif berdasarkan status penyelesaian materi dan skor kuis terakhir, dengan gerbang Cloud Processing.
- Pengakuan kebijakan perangkat yang hanya mencatat klaim Device Owner; server tidak menganggap klaim klien sebagai bukti OS lockdown.
- Sinkronisasi dua arah Memory/Reminder melalui consent Personal di server, cursor per akun, merge last-write-wins, penghapusan bertombstone, dan offset jam server.
- Pengikatan identitas akun sinkronisasi lokal terenkripsi untuk mencegah data perangkat dikirim ke akun Personal berbeda; riwayat akun lama yang ambigu diblokir secara fail-closed.
- Tab Enterprise untuk proyek, rapat, dan laporan berbasis API serta permission gate, tanpa menghapus board lokal.
- Panduan operasional Education Mode dan Personal Data Sync.

### Diperketat
- Consent Cloud Processing tetap diperiksa di lapisan XNAI untuk penggunaan tutor/terjemahan Education.
- Teks pengaturan sinkronisasi menjelaskan bahwa opt-out menghentikan sync, tetapi tidak menghapus salinan yang sudah ada di server.
- Status produksi tetap 🟡/belum terverifikasi sampai build Android, tes Flask, validasi Device Owner, dan uji beban dijalankan.

- Privacy follow-up: Cloud Processing and Memory Sync consent are account-scoped and server-authoritative on login; local state from a prior account is no longer pushed as implicit consent. Failed local sync-owner validation preserves the server consent display for explicit opt-out while uploads remain blocked.


### Integrasi operasional lanjutan — 2026-11-05

- Notification Listener: menghubungkan endpoint XNAI reply suggestions ke UI setelah tindakan pengguna, menambahkan dikte balasan menggunakan Android speech activity, dan mengirim hanya setelah konfirmasi eksplisit melalui `RemoteInput` aktif dari aplikasi sumber. Pesan tidak disimpan oleh bridge notifikasi dan tidak dikirim ke XNAI tanpa tindakan pengguna/consent server.
- Education Mode: siswa otomatis memilih sesi aktif, melepaskan Lock Task ketika tidak ada sesi, dan UI hanya menampilkan lockdown sistem aktif setelah Android mengonfirmasi `LOCK_TASK_MODE_LOCKED`; klaim Device Owner tetap diverifikasi lokal.
- Quiz authoring: normalisasi opsi mempertahankan indeks jawaban benar setelah pilihan kosong dihapus; tes regresi ditambahkan.
- Reminder: migrasi penyimpanan entri dan tombstone ke AES-GCM Android Keystore dengan AAD terpisah; ciphertext lama tidak ditimpa jika dekripsi gagal; konten reminder diambil oleh receiver dari penyimpanan terenkripsi, bukan disisipkan dalam `PendingIntent`.
- Reminder UI: opsi sekali, harian, mingguan, dan bulanan; jadwal mingguan/bulanan tetap diikat ke hari/tanggal anchor; kegagalan AlarmManager ditampilkan terpisah dari kesalahan penyimpanan. Perhitungan jadwal diisolasi sebagai fungsi murni dan lima kasus regresi JVM ditambahkan.
- Tidak ada build APK/Gradle, suite Flask, atau build target ESP32-S3 yang diklaim lulus di lingkungan tanpa toolchain/dependency tersebut.

### Penguatan penyimpanan dan notifikasi — 2026-11-05

- Memory: ciphertext/tombstone yang gagal diverifikasi tidak lagi diperlakukan sebagai daftar kosong; migrasi plaintext dan write menggunakan commit terverifikasi, operasi edit/sync berhenti fail-closed, dan error pemulihan tampil di layar Memory/Profile/Privacy. Autosave profil didebounce agar commit tidak berjalan pada setiap karakter.
- Notification modes: preferensi mode dan prioritas disimpan persisten; Getar mendeklarasikan permission `VIBRATE`; Speak mengirim hasil Android TTS ke speaker kacamata; Dering menjadwalkan nada pada speaker kacamata; status UI membedakan perintah diterima dari hasil playback.
- Privacy/Data Safety: menjelaskan pemrosesan jaringan yang mungkin dilakukan oleh Android TTS engine pilihan pengguna.

## Implementasi rencana v2 — 2026-11-13

### Ditambahkan
- **Keselamatan**: pemeriksaan krisis di server (`backend/xnva/xnai/safety.py`) dan di ponsel (`CrisisGuard`) sebelum persona, izin cloud, kuota, dan jaringan. Pesan berisiko dijawab balasan statis (119 ekstensi 8, menyatakan XNAI adalah AI) tanpa memanggil model. Tombol telepon di balasan krisis dan layar Darurat. Tutor pelajar ikut diperiksa. Dokumen [CRISIS_PROTOCOL.md](docs/CRISIS_PROTOCOL.md); 14 tes backend dan tes unit `CrisisGuard` baru.
- **Persona Personal** ditulis ulang: teman yang perhatian, tanpa peran romantis, menyatakan diri AI, tidak membuat pengguna merasa bersalah.
- **Onboarding awal**: kunci sidik jari atau kunci layar (`BiometricPrompt` sistem) dan kalibrasi suara (nada dan tempo; hanya dua angka terenkripsi yang disimpan). Kunci biometrik juga bisa diatur di Privacy Control.
- **Mic ON/OFF**: layanan latar mikrofon dengan notifikasi permanen dan tombol Matikan, pendeteksi suara (VAD) di perangkat, STT di server, perintah suara "matikan mic". Tidak pernah menyala sendiri, termasuk setelah reboot.
- **Sapaan setelah lama tidak dipakai**: notifikasi teks lokal dengan jam tenang, batas harian dan mingguan, berhenti bila tidak dibuka, jeda 14 hari setelah sinyal krisis, dan tombol matikan.
- **Pengingat dini** (1 jam, 3 jam, atau 1 hari sebelumnya), **kartu teks** saat speaker kacamata tidak tersedia, suara berbeda per pengirim notifikasi, umur dari tanggal lahir di konteks AI, geser kiri/kanan di dashboard.
- **CI**: debug keystore tetap dari secret `DEBUG_KEYSTORE_BASE64` dan cetak sidik jari sertifikat ([CI_SIGNING.md](docs/CI_SIGNING.md)), supaya APK dari tiap build bisa dipasang sebagai update.
- Panduan penyedia model gratis (Groq) di [CONFIGURATION.md](docs/CONFIGURATION.md); dokumen fitur dan daftar uji perangkat [ASSISTANT_FEATURES.md](docs/ASSISTANT_FEATURES.md).
- Izin baru di manifest: `RECORD_AUDIO`, `USE_BIOMETRIC`, `FOREGROUND_SERVICE_MICROPHONE`.

### Diubah
- XNAI memeriksa izin Cloud Processing sebelum kesiapan penyedia, sehingga tes `test_tutor_and_translation_require_student_cloud_consent` (yang gagal pada baseline) lulus.
- `BootReceiver` menjadwalkan ulang sapaan; bila mic ON saat reboot, hanya menampilkan notifikasi "ketuk untuk menyalakan lagi".
- Kebijakan Privasi, pemetaan Play Store, Status, dan Roadmap diperbarui untuk fitur di atas.

### Belum dikerjakan
- Peniruan suara sebenarnya (hanya pendekatan nada dan tempo), wake word di ponsel, sapaan berbentuk suara, pengenalan wajah, memori jangka panjang/kamera/sosial (Fase 6 sampai 8), adaptor kacamata penuh (Fase G). Detail di [ASSISTANT_FEATURES.md](docs/ASSISTANT_FEATURES.md).
- Belum diverifikasi di perangkat atau CI: layar Compose, Gradle, lint, dan seluruh perilaku Android baru.

## Kamera live, balas otomatis, perintah suara — 2026-12-10

Empat fitur kritis dari pemilik (1 Desember). Penjelasan: [LIVE_VISION.md](docs/LIVE_VISION.md) dan [ASSISTANT_FEATURES.md](docs/ASSISTANT_FEATURES.md).

### Ditambahkan
- **Kamera Live**: CameraX mengambil sampel sekitar sekali per detik; penyaring perubahan adegan 16×16; cincin paling banyak 3 JPEG di RAM; irisan ke
  `POST /v1/xnai/vision/live`; ringkasan masuk ingatan jangka pendek (RAM, 10 menit); frame tidak pernah disimpan; pertanyaan baru membatalkan irisan
  yang berjalan dan menganalisis frame terkini. Tiga profil (HEMAT bawaan, SEIMBANG, PENUH), kuota live terpisah (`XNVA_PERSONAL_DAILY_LIVE_LIMIT`,
  `XNAI_LIVE_PER_MIN`), kamera hanya saat layar tampil. 14 tes backend.
- **Balas otomatis WhatsApp** (opt-in, mati bawaan): `POST /v1/xnai/autoreply` (krisis dulu, prompt dengan data bertanda, penyaring keluaran, model
  boleh diam) dan sisi Android (`data/autoreply/`, `service/AutoReply*`): kebijakan murni, mesin, antrean, runner, parser notifikasi, penanda wajib
  "balasan otomatis", batas (10 menit per kontak, 3 per jam, 40 per hari), pencegah loop, filter uang/kode, notifikasi "aktif" dengan tombol Matikan,
  riwayat tanpa isi pesan, mati sendiri dan dipulihkan setelah reboot. Pesan krisis dari kontak dijawab teks tetap dan pemilik diberi tahu; mode menolak
  menyala bila notifikasi diblokir. 36 tes backend dan 6 tes kesesuaian teks Kotlin/server.
- **Perintah suara** saat Mic ON (`TurnPlanner`, `VoiceCommandRouter`, `VoiceCommandExecutor`): putar lagu, jeda/lanjut/berikutnya/sebelumnya, volume,
  aktifkan/matikan balas otomatis, buka/tutup kamera live, jam dan tanggal; kata panggil opsional (dikenali setelah transkripsi); saat musik berbunyi
  ucapan non-perintah diabaikan; ucapan krisis selalu ke obrolan.
- **Musik lewat suara** (`MusicPlanner`): diputar oleh aplikasi musik pengguna (sesi media atau pencarian) atau halaman hasil pencarian dibuka; tidak
  mengambil audio dari situs mana pun.
- Layar **Asisten** (perintah suara, kata panggil, balas otomatis, hemat baterai, riwayat) dengan pintasan dari layar Notification Listener; layar
  Privasi dan Notification Listener kini dapat digulir.
- Manifest: izin `WAKE_LOCK`, penerima `AutoReplyControlReceiver`, `<queries>` untuk pencarian musik.

### Diubah
- `PhoneVoiceAssistant` memakai `TurnPlanner` (perintah, pertanyaan Kamera Live, abaikan, obrolan); "matikan mic" tetap jalur terpisah yang selalu berlaku.
- `BootReceiver` memulihkan balas otomatis; `SmartEyeXNotificationListener` meneruskan notifikasi ke `AutoReplyCoordinator`.
- Dokumentasi: [ASSISTANT_FEATURES.md](docs/ASSISTANT_FEATURES.md) ditulis ulang (perintah suara, musik, balas otomatis, daftar uji perangkat);
  [LIVE_VISION.md](docs/LIVE_VISION.md) baru; STATUS, privasi, krisis, konfigurasi, Play Store, arsitektur, ketentuan, keamanan, dan roadmap diperbarui.

### Verifikasi
- Backend: 188 tes lulus (132 + 56 baru). Kotlin: 380 tes lulus dengan kompiler asli; 95 berkas non-UI (kecuali `MainActivity`, `data/reengage`, `ReEngagementReceiver`) terkompilasi terhadap `android.jar` 36;
  `tools/check_kotlin.py` bersih; uji mutasi 61 mutasi, semuanya tertangkap.

### Belum diverifikasi
- Kompilasi Compose, CameraX, dan Gradle; lint; semua perilaku di perangkat (notifikasi WhatsApp, `RemoteInput`, Doze, `playFromSearch`, batas
  buka-layar dari latar belakang, latensi, baterai, suhu).
- Tinjauan praktisi atas teks bantuan krisis untuk kontak; kebijakan WhatsApp dan Google Play untuk balas otomatis.
