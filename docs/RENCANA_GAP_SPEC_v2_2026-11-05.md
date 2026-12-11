# SmartEyeX: rencana v2 (gap analysis dan keputusan terkunci)

> **Status per 1 Desember 2026.** Rencana ini disusun sebelum implementasi. Yang sudah dikerjakan: Fase 0 (kecuali mengisi secret CI dan tinjauan praktisi),
> Fase 1, Fase 2 (kecuali pengenalan wajah), Fase 3, dan Fase 4 (teks saja). Fase 5 baru berupa penyesuaian nada dan tempo, bukan kloning suara.
> Fase 6 sampai 8 dan Fase G (adaptor kacamata penuh) belum. Penjelasan hasil, batas, dan daftar uji perangkat ada di
> [ASSISTANT_FEATURES.md](ASSISTANT_FEATURES.md); status verifikasi di [STATUS.md](STATUS.md).
>
> **Pembaruan 10 Desember 2026:** empat fitur kritis dari 1 Desember (balas otomatis WhatsApp, perintah suara, musik, Kamera Live) sudah ada di kode;
> lihat [ASSISTANT_FEATURES.md](ASSISTANT_FEATURES.md) dan [LIVE_VISION.md](LIVE_VISION.md). Belum ada yang teruji di perangkat.


**Tanggal:** 5 November 2026
**Menggantikan:** `RENCANA_GAP_SPEC_2026-11-05.md` (v1)
**Status:** rencana saja. **Tidak ada kode yang diubah.** Zip asli tidak disentuh. Repo dibaca dari salinan kerja.

**Sumber:** lampiran spesifikasi `743bd637-attachment.txt` (5.485 baris), zip `48a3296d-SmartEyeX-qa-hardening-2026-11-05.zip`, dan jawaban keputusan dari founder.

**Metode:** analisis statis repo (v1), ditambah verifikasi v2 atas CI, targetSdk, aturan foreground service Android, batas Groq, dan lisensi model suara. Hasil dan batasnya ada di bagian 8.

---

## 1. Ringkasan

- **Kode belum berubah, jadi status pemetaan tetap.** Dari 85 baris: 17 ✅ sudah ada, 20 🟡 sebagian, 48 🔴 belum ada.
- **Keputusan baru mengubah arah di lima area:** produk hybrid, persona tanpa peran romantis, mic ON/OFF, onboarding biometrik, dan re-engagement.
- **Verifikasi v2 menemukan tiga hal yang mengubah rencana:**
  1. **Mic tidak bisa menyala sendiri setelah reboot.** Android melarang layanan mikrofon dimulai dari `BOOT_COMPLETED` untuk aplikasi yang menargetkan Android 14 ke atas. Jadi "nyala terus" hanya berlaku sampai HP restart. Setelah itu perlu ketukan Anda.
  2. **APK dari CI ditandatangani dengan kunci berbeda di setiap build.** Update di atas build sebelumnya gagal, dan Anda harus uninstall, yang menghapus data lokal. Ini harus diperbaiki di Fase 0.
  3. **Angka gratis Groq belum terverifikasi.** Tabel resmi Groq berlabel "base limits for the Developer plan". Tabel TTS-nya juga tidak memuat Bahasa Indonesia.

## 2. Keputusan yang sudah dikunci

| No | Jawaban founder | v1 | v2 |
|---|---|---|---|
| 1 | Hybrid: HP dulu, siap integrasi kacamata | pertanyaan terbuka | HP dulu. Fase G menyiapkan adapter perangkat. |
| 2 | Tidak ada peran romantis, hanya peran yang perhatian | pertanyaan | Persona tanpa peran romantis (4.2). |
| 3 | "AI bisa salah" dihapus | rekomendasi: hapus | G14 dihapus. R2 dicabut. |
| 4 | "AI merindukan user" jadi pengingat seperti Duolingo, dalam bentuk teks atau pesan suara | rekomendasi: jangan dipakai untuk engagement | Re-engagement dengan pagar (4.4). R3(a) direvisi. |
| 5 | Mic ada ON/OFF. ON bisa manual. OFF bisa lewat suara atau manual. Sekali ON tetap menyala. OFF tidak menyala sendiri | push-to-talk sebagai default | ON/OFF (4.3, Fase 3). Batas Android berlaku (R4). |
| 6 | Onboarding awal: sidik jari, rekam suara untuk analisis intonasi agar AI bisa meniru suara, wajah opsional | sidik jari saja | Onboarding (4.5, Fase 2). |
| 7 | Build lewat GitHub dari Termux | build di CI | Bagian 10 dan R13 (tanda tangan APK). |
| 8 | AI untuk uji coba pakai yang gratis dulu; pilihan akhir belum diputuskan | belum diputuskan | 4.1 dan R12. |

Pertanyaan dari v1 yang belum dijawab (mode sekolah) ada di bagian 9.

## 3. Pemetaan fitur (85 baris)

Legenda: ✅ sudah ada dan sesuai maksud spesifikasi (tetap perlu uji di perangkat). 🟡 sebagian ada, atau ada tapi berbeda. 🔴 belum ada. ⚠️ di kolom catatan: butuh keputusan atau pagar keselamatan. "Fase X.Y" merujuk ke bagian 6.

### 3.1 Onboarding dan keamanan

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| A1 | Loading futuristik beranimasi | ✅ | `ui/screens/loading/LoadingScreen.kt` (animasi, teks "INITIALIZING NEURAL CORE") | |
| A2 | Profil: nama, umur, status, tanggal lahir | 🟡 | `ui/screens/profile/ProfileScreen.kt`: Name, Interest, Habit, BirthInfo, Kelas | Umur belum ada (bisa dihitung dari BirthInfo). "Status" belum didefinisikan. Fase 1.6 |
| A3 | Login akun | ✅ | `data/auth/AuthRepository.kt`, `ui/screens/account/` | Login akun server, bukan langkah profil AI. Wajib sejak awal atau tidak: pertanyaan 1 |
| A4 | Scan sidik jari | 🔴 | Tidak ada `BiometricPrompt`, izin biometrik, atau `androidx.biometric` | Keputusan 6. Fase 2.1 |
| A5 | Scan wajah untuk login / keamanan | 🔴 | Hanya toggle `faceRecognitionEnabled` (default OFF) di `PrivacySettings`, tanpa implementasi | Opsional, default OFF. Bukan autentikasi utama (R5). Fase 2.4 |
| A6 | Rekam suara untuk belajar intonasi dan gaya bicara | 🔴 | `RECORD_AUDIO` tidak dideklarasikan di manifest | Keputusan 6. Data biometrik (R5). Fase 2.3 |
| A7 | PIN sebelum membuka fitur sensitif (memori) | 🟡 | `ui/screens/auth/PinLockScreen.kt`, PBKDF2 + Keystore (`docs/STATUS.md`) | PIN berlaku di level aplikasi saat start. Gate per fitur dan sidik jari: Fase 2.1 |
| A8 | Verifikasi suara untuk aksi krusial | 🔴 | | Tidak andal. Pakai PIN atau sidik jari |

### 3.2 Dashboard dan navigasi

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| B1 | Jam animasi di atas dashboard | ✅ | `ui/screens/system/SystemScreen.kt` (header jam berjalan, animasi) | |
| B2 | Panel tengah transparan beranimasi + akses fitur | 🟡 | `SystemScreen.kt` (node fitur, animasi) | Belum diverifikasi di perangkat |
| B3 | Akses fitur bisa di-scroll menyamping | 🔴 | Tidak ada `horizontalScroll`, pager, atau drag horizontal di `SystemScreen.kt` (`OrgScreen` punya, tapi bukan dashboard) | |
| B4 | Tombol bawah: dashboard, pengaturan, profil | 🟡 | Profil dan Privacy ada; bottom bar belum terlihat di kode | |
| B5 | Swipe kanan dari dashboard membuka jendela notifikasi dan pengingat | 🔴 | Tidak ada gesture di `SystemScreen.kt`; `ui/screens/listener/NotificationListenerScreen.kt` berdiri sendiri | Fase 1.8 |
| B6 | Warna dan gaya beda per fitur | ✅ | `ui/theme/Color.kt`: palet per area (Living Archive, Neural Archive, ChronoGlass, Control Center, dll.) | |
| B7 | Serpihan memori bergerak di latar | 🟡 | Animasi partikel di `ui/screens/xnai/XNAICoreScreen.kt` dan `NotificationListenerScreen.kt` | Serpihan "memori" yang spesifik belum ada |

### 3.3 Suara dan kacamata

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| C1 | Mikrofon berjalan di latar belakang (HP) | 🔴 | Manifest tanpa `RECORD_AUDIO` dan `FOREGROUND_SERVICE_MICROPHONE`; FGS hanya `connectedDevice` (`GlassesService`) | Keputusan 5. R4. Fase 3 |
| C2 | Tahan tombol kacamata untuk bicara ke AI | ✅ | `data/glasses/GlassesRepository.kt` (HOLD → STT → XNAI → TTS di speaker kacamata) | Butuh `XNAI_STT_*` terkonfigurasi. Fase G menjaga perilaku ini |
| C3 | Selalu mendengarkan (wake word) di kacamata | 🔴 | `docs/STATUS.md`: "hanya push-to-talk"; ESP-SR ada di `docs/ROADMAP.md` | Fase 8.6. Untuk HP: VAD di Fase 3.5 (R12) |
| C4 | Bacakan notifikasi aplikasi | 🟡 | Mode Speak: `NotificationModeDispatcher` → `data/glasses/PhoneTts.kt` → speaker BLE | Menangkap notifikasi dari aplikasi apa pun yang berisi teks (label dikenali untuk WhatsApp, Telegram, Instagram, Gmail, YouTube). Belum ada pembacaan khusus SMS |
| C5 | Intonasi, tempo, dan jeda seperti manusia | 🟡 | `PhoneTts.kt` hanya memanggil `setLanguage`; tidak ada `setPitch` atau `setSpeechRate` | Fase 1.3 (per pengirim) dan Fase 5.1 (dari profil sampel) |
| C6 | Neural TTS | 🔴 | Tidak ada provider TTS | Fase 5.1. Groq TTS tidak mencakup Bahasa Indonesia (4.1) |
| C7 | Voice clone untuk membacakan pengingat dengan suara pengguna | 🔴 | | Direvisi (keputusan 6): MVP nada dan tempo (Fase 5.1). Kloning sungguhan: Fase 5.2 setelah R5 (4.6) |
| C8 | Balas notifikasi dengan suara (dikte lalu kirim) | 🟡 | Dikte di `NotificationListenerScreen.kt`; `RemoteInput` hanya dikirim setelah ketukan | Hanya untuk notifikasi yang punya reply action. Ikut Fase 6.3 |
| C9 | Speaker mati: AI tetap menjawab lewat kartu teks | 🟡 | Mode Senyap hanya menulis status (`modeStatus`) | Fase 1.7 |
| C10 | Mode sekolah: speaker mati, jawab teks, tetap mendengar | 🔴 | `ui/screens/education/EducationScreen.kt` berbeda: kelas dan Device Owner lockdown | Belum dijawab (bagian 9) |
| C11 | Umpan balik getar | ✅ | `service/NotificationModeDispatcher.kt` (mode Getar, izin `VIBRATE`) | |

### 3.4 Notifikasi dan pesan

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| D1 | Prioritas notifikasi | 🟡 | `data/notifications/NotificationPreferencesRepository.kt` (urutan 3 aplikasi teratas) | Prioritas per aplikasi, bukan per kontak. Per kontak: Fase 6.1 |
| D2 | Prioritas per kontak dan histori (ibu, teman, Zahra) | 🔴 | | Judul notifikasi WA bisa dipakai sebagai nama pengirim. Fase 6.1 |
| D3 | Ringkas antrian dan tanya: Baca / Diam / Jawab | 🟡 | Saran balasan XNAI (3 opsi) setelah aksi user; tidak ada ringkasan antrian | Fase 6.2 |
| D4 | Saran balasan memakai konteks percakapan | 🔴 | Prompt `REPLY` di `backend/xnva/xnai/prompts.py` hanya menerima pesan masuk | Fase 6.3 |
| D5 | Peringatan cuaca | 🔴 | Tidak ada integrasi cuaca atau lokasi | Fase 6.4 |
| D6 | Notifikasi jadwal atau kalender yang kritis | 🔴 | Tidak ada `CalendarContract`; hanya pengingat lokal | Fase 6.5 |
| D7 | Konfirmasi sebelum kirim (AI tidak kirim sendiri) | ✅ | `service/SmartEyeXNotificationListener.kt` ("never sends without a user tap") | Pertahankan (R10) |
| D8 | Auto-balas untuk kontak tepercaya (opsional) | 🔴 | Sengaja belum dibuat | Fase 8.5. R10 |

### 3.5 Memori dan relasi

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| E1 | Memori terenkripsi per pengguna | ✅ | `data/memory/MemoryEntry.kt`, `MemoryRepository.kt` (AES-GCM Keystore) | |
| E2 | Memori ringkas dan efisien (bukan log mentah) | 🔴 | Entri teks biasa; tidak ada ringkasan atau kompresi | Fase 6.6 |
| E3 | Memori "makna" (emosi, pola, relasi) | 🔴 | Tipe: PROFILE, NOTE, PERSON, TASK, PREFERENCE. Tidak ada emosi atau bobot | Fase 6.6. Data sensitif (R5) |
| E4 | Catatan orang penting | 🟡 | Tipe `PERSON` ada | Tanpa relasi atau prioritas. Fase 6.7 |
| E5 | Mengenali orang lewat suara dan wajah | 🔴 | | R5. Fase 8.7 |
| E6 | Mengingatkan rencana sehari sebelumnya | 🟡 | `data/reminder/ReminderEntry.kt` (once / daily / weekly / monthly) | Tidak ada lead time H-1. Fase 1.4 |
| E7 | Mengambil rencana dari obrolan secara otomatis | 🔴 | XNAI tidak punya tool pengingat | Harus dikonfirmasi user. Fase 6.8 |
| E8 | Memori "time capsule" emosional | 🔴 | | ⚠️ R1: tunda sampai protokol krisis ada. Ditunda (R3) |
| E9 | Pola jam capek dan jam aktif untuk perhatian | 🔴 | | Fase 6.9 |

### 3.6 Kamera dan visi

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| F1 | Tanya apa saja tentang yang terlihat | ✅ | `ui/screens/vision/VisionScreen.kt`, `data/vision/VisionRepository.kt` (mode describe) | |
| F2 | Baca tulisan (OCR) | ✅ | `VisionRepository.kt` mode "read"; kacamata dobel tekan | |
| F3 | Kamera depan (opsional) | 🔴 | Hanya `CameraSelector.DEFAULT_BACK_CAMERA` | Fase 1.5. Dipakai juga di Fase 2.4 |
| F4 | Tap teks atau objek untuk fokus | 🔴 | | Perlu koordinat dan bounding box. Fase 7.1 |
| F5 | AR overlay: sorot tombol atau objek | 🔴 | | Pipeline baru, riset dulu. Fase 7.1 |
| F6 | Instruksi real-time seperti instruktur | 🔴 | Vision masih satu kali jepret lalu jawaban | Butuh loop kamera. Fase 7.2 |
| F7 | Koreksi gerakan dan kecepatan (engkol mesin) | 🔴 | | Riset. Fase 7.4 |
| F8 | Pengetahuan mesin spesifik (bubut, tombol emergency) | 🔴 | KB BM25 ada, tapi hanya untuk Enterprise | Fase 7.3 |
| F9 | Mengenali tombol emergency dan memperingatkan | 🔴 | | Bergantung F5 dan F8. Fase 7.1 dan 7.3 |

### 3.7 Kepribadian dan percakapan

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| G1 | Persona pendamping yang hangat dan ringkas | ✅ | `backend/xnva/xnai/prompts.py` (PERSONAL) | Dipertahankan tanpa peran romantis (4.2) |
| G2 | Gaya Gen-Z ringan, sopan, sedikit nyeleneh | 🔴 | PERSONAL tidak memuat gaya ini | Fase 1.2 |
| G3 | AI memulai obrolan duluan | 🔴 | Tidak ada loop atau nudge; AlarmManager hanya untuk pengingat | Fase 4 (pengingat lokal saat lama tidak dibuka). Obrolan proaktif lain belum dijadwalkan |
| G4 | Nimbrung acak dan trivia | 🔴 | | Mengganggu dan melibatkan orang lain. Tunda |
| G5 | Deteksi mood dan nada | 🔴 | `ProfileScreen.kt` tidak punya field mood | Dari teks dulu. Dari suara = biometrik (R5) |
| G6 | Sadar waktu (malam lebih pelan, lebih lambat) | 🔴 | | Mudah: pakai jam lokal. Jam tenang juga dipakai Fase 4 |
| G7 | Mengaku sebagai AI bila ditanya serius | 🟡 | PERSONAL: "pendamping AI pribadi". Belum ada aturan eksplisit untuk pertanyaan "kamu manusia?" | Aturan keras: Fase 0.5. R3 |
| G8 | Kepribadian konsisten (diuji) | 🔴 | | Eval set. Fase 0.5 dan 1.2 |
| G9 | Protokol krisis (risiko bunuh diri, self-harm) | 🔴 | Tidak ada satu pun referensi krisis di seluruh repo | ⚠️ R1. Fase 0.4 dan 1.9 |
| G10 | Perhatian saat user capek (ajak diam, motivasi, humor) | 🔴 | | ⚠️ Harus berada di bawah G9 |
| G11 | "Reverse care": AI minta didengarkan dan punya "beban" | 🔴 | | ⚠️ R3. Ditunda sampai R1 lulus |
| G12 | AI merindukan user | 🔴 | | ⚠️ DIUBAH (keputusan 4): re-engagement dengan pagar, Fase 4. R3(a) direvisi |
| G13 | AI pamit kalau user dinilai sudah kuat | 🔴 | | ⚠️ R1 dan R3. Ditunda |
| G14 | AI bisa salah secara sengaja | 🔴 | | DIHAPUS (keputusan 3). R2 dicabut |

### 3.8 Chat dan interaksi

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| H1 | Chat teks privat dengan AI | ✅ | `ui/screens/xnai/XNAICoreScreen.kt` | |
| H2 | Input suara di HP untuk chat AI | 🔴 | `XNAICoreScreen.kt` tanpa mic atau STT | Mic disiapkan di Fase 3. Chat suara di Fase 8.1 |
| H3 | Banyak ruang chat privat | 🟡 | Satu percakapan AI | Fase 8.1 |
| H4 | Grup chat antar pengguna dengan ID 4 digit | 🔴 | Tidak ada chat antar pengguna. Enterprise punya tugas, komentar, dan pengumuman, tapi bukan chat | Fase 8.2 |
| H5 | AI berpindah otomatis antara suara, teks, visual, dan gestur | 🔴 | | Keputusan produk. Belum dijadwalkan |

### 3.9 Provider AI dan kunci

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| I1 | Groq sebagai sumber pengetahuan AI | 🟡 | `docs/CONFIGURATION.md`: `XNAI_PROVIDER=openai` dan `XNAI_BASE_URL` (untuk Groq: `https://api.groq.com/openai/v1`) | Cukup konfigurasi, tanpa kode. Belum diuji. Fase 1.1. Angka gratis belum terverifikasi (R12) |
| I2 | Groq tidak menyimpan memori pengguna | 🟡 | Memori disimpan di server SmartEyeX; konteks tetap dikirim ke provider saat ada permintaan | Cek kebijakan retensi dan pelatihan Groq, lalu tulis di kebijakan privasi |
| I3 | API key tidak masuk APK | ✅ | App hanya memakai bearer token sesi (`data/net/ApiClient.kt`); tidak ada pola kunci di repo | Kunci harus di env host backend (bagian 10) |

### 3.10 Keamanan dan privasi

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| J1 | Enkripsi saat disimpan (AES-256-GCM, kunci per pengguna) | ✅ | `backend/xnva/crypto.py`, `docs/PRIVACY_POLICY.md` | |
| J2 | End-to-end encryption (chat, memori, kamera) | 🔴 | Enkripsi saat disimpan + HTTPS. Server memproses teks untuk XNAI | R6. Fase 8.4 |
| J3 | Multi-biometrik: sidik jari, retina, suara, micro-expression | 🔴 | | Sidik jari: Fase 2.1. Retina dan micro-expression tidak realistis di HP |
| J4 | Persetujuan cloud dan sinkron memori per akun | ✅ | `docs/QA_AUDIT_2026-11-05.md` poin 8; `ui/screens/privacy/PrivacySettingsScreen.kt` | |
| J5 | Ekspor dan hapus akun | ✅ | `docs/PRIVACY_POLICY.md` (`GET /v1/personal/export`, hapus akun) | |
| J6 | Izin Notification Access dengan penjelasan | ✅ | `AndroidManifest.xml` (`BIND_NOTIFICATION_LISTENER_SERVICE`); `docs/PLAY_STORE.md` | Tambah penjelasan mic dan biometrik (Fase 2.2) |

### 3.11 Latar belakang dan sinkron

| ID | Fitur (spesifikasi) | Status | Bukti di kode / dokumen | Catatan / langkah |
|---|---|---|---|---|
| K1 | Sinkron memori dan pengingat | 🟡 | `data/memory/PersonalDataSyncRepository.kt` | Hanya saat foreground atau manual (`docs/PERSONAL_SYNC.md`) |
| K2 | Notifikasi dari server (FCM) | 🔴 | `docs/STATUS.md`: "Notifikasi push (FCM) 🔴" | Dibutuhkan agar AI bisa menghubungi user saat app tertutup. Fase 8.3 |
| K3 | Sinkron periodik di latar belakang (WorkManager) | 🔴 | `docs/ROADMAP.md`, `docs/PERSONAL_SYNC.md` | Fase 8.3. Re-engagement lokal memakai WorkManager di Fase 4.2 |
| K4 | Pengingat bertahan setelah reboot | 🟡 | `service/BootReceiver.kt`, `service/ReminderReceiver.kt`, AES-GCM | Perlu uji perangkat |
| K5 | Pengaturan kamera, notifikasi, dan memori terasa konsisten | 🟡 | `PrivacyRepository.kt`, `NotificationPreferencesRepository.kt`, dan lainnya | Setiap modul menyimpan pengaturannya sendiri. Satu sumber: Fase 2.5 |

## 4. Desain yang sudah dikunci

### 4.1 AI untuk uji coba (Groq gratis)

- Provider tetap bisa diganti lewat konfigurasi: `XNAI_PROVIDER=openai`, `XNAI_BASE_URL=https://api.groq.com/openai/v1`. Tidak perlu ubah kode.
- **Angka yang terverifikasi** dari halaman resmi Groq (`rate-limits`), yang berlabel "base limits for the Developer plan", bukan free plan:

| Model | Fungsi | Per menit | Per hari | Token atau audio |
|---|---|---|---|---|
| openai/gpt-oss-120b, gpt-oss-20b | chat | 30 RPM | 1.000 RPD | 8K TPM, 200K TPD |
| whisper-large-v3, whisper-large-v3-turbo | STT | 20 RPM | 2.000 RPD | 7.200 detik audio per jam; 28.800 detik audio per hari |
| canopylabs/orpheus-v1-english, orpheus-arabic-saudi | TTS (label dari sumber sekunder) | 10 RPM | 100 RPD | 1,2K TPM, 3,6K TPD |

- **Angka free plan belum terverifikasi.** Sumber sekunder (developersdigest, "verified" 18 Oktober 2026) menyebut angka yang sama sebagai free tier. Costbench menyebut 30 RPM dan 1.000 RPD tanpa rincian per model. Cek angka akun Anda di halaman Limits sebelum uji.
- **TTS Groq tidak mencakup Bahasa Indonesia.** Daftarnya hanya English dan Arabic Saudi. Voice cloning tidak disebut. Halaman resmi hanya mencantumkan ID model. Suara Bahasa Indonesia memakai TTS bawaan HP (Fase 5.1).
- **Konsekuensi kuota (R12):** 28.800 detik = 8 jam audio per hari, bahkan di angka developer. Mic yang menyala 24 jam tanpa filter pasti melewati batas itu. Karena itu hanya ucapan yang dikirim ke STT (VAD di perangkat, Fase 3.5).
- Kualitas Bahasa Indonesia model chat gratis belum diuji. Ukur dengan eval set (Fase 1.2).
- Kebijakan data Groq (retensi, dan apakah data dipakai untuk pelatihan) belum dicek. Cek sebelum data pribadi user dikirim (I2).

### 4.2 Persona: perhatian, bukan romantis

- Persona: teman yang perhatian, ringan, sopan, sedikit nyeleneh (gaya Gen-Z ringan). Tetap mengaku AI.
- **Dicabut dari spesifikasi:** peran "pacar", "partner hidup", dan "pacar pengganti". Contoh baris lampiran: 9, 27, 49, 555, 1898, 2300, 2549–2550, 4732, 5463.
- **Aturan keras (Fase 0.5):**
  - Jika ditanya serius apakah dia manusia, jawab bahwa dia AI.
  - Tidak mengaku punya tubuh atau pengalaman fisik.
  - Tidak meminta user menemani atau menanggung perasaan AI.
  - Tidak membuat rasa bersalah saat user pergi (R3).
- **Rekomendasi, bukan keputusan:** age gate dari `BirthInfo`, dan persona khusus pelajar yang tetap perhatian tanpa dinamika emosional yang mendalam. Dasarnya data anak di UU PDP dan kebijakan toko aplikasi. Perlu tinjauan hukum (R7).

### 4.3 Mic ON/OFF

Keputusan founder: mic punya ON/OFF. Bisa lewat suara, lewat tombol, atau manual. Sekali ON tetap menyala. Kalau OFF, tidak menyala sendiri.

**Batas Android (dari dokumentasi resmi yang dibaca):**
- Layanan mikrofon butuh `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `foregroundServiceType="microphone"`, dan izin `RECORD_AUDIO`.
- Layanan yang butuh izin mikrofon atau kamera harus dimulai saat app punya activity yang terlihat, kecuali ada pengecualian. Pengecualian yang terverifikasi: layanan dimulai karena user berinteraksi dengan notifikasi.
- **Setelah reboot, mic tidak boleh dimulai dari `BOOT_COMPLETED`** untuk app dengan target Android 14 ke atas. App ini targetSdk 36.
- Quick Settings tile tidak disebut di dokumentasi yang dibaca. Belum bisa dijanjikan.

**Desain yang diusulkan:**
- **ON:** tombol di layar app (saat app terlihat). Setelah reboot, notifikasi "Mic SmartEyeX mati setelah restart. Ketuk untuk nyalakan". Ketukan user adalah pengecualian yang terverifikasi, tetapi tetap diuji di perangkat.
- **OFF:** lewat tombol atau perintah suara. Perintah suara hanya bisa didengar selama mic masih ON, jadi pengenalan perintah OFF harus di perangkat (tidak bergantung kuota).
- **Saat ON:** notifikasi persisten dengan tombol "Matikan". Indikator mic dari sistem Android juga terlihat.
- **Privasi:** tidak menyimpan audio mentah. Hanya ucapan (VAD) yang dikirim ke STT. Tidak ada audio yang dikirim saat OFF.
- Mic bisa merekam orang lain di sekitar (R11). Onboarding memberi tahu hal ini.

### 4.4 Re-engagement (pengganti "AI merindukan user")

Keputusan founder: seperti Duolingo saat lama tidak dipakai, dalam bentuk teks atau pesan suara. Ini mengubah R3(a) dari v1. Risiko ketergantungan emosional tetap ada, jadi pagar di bawah ini wajib.

- **Pemicu:** sudah N hari tidak membuka app. N belum diputuskan (bagian 9).
- **Bentuk:**
  - Teks: notifikasi lokal.
  - Suara: pesan suara dari TTS HP. Diputar hanya setelah user mengetuk notifikasi. Tidak ada suara yang diputar sendiri.
- **Isi:** templat lokal, bukan panggilan LLM. Ini menghemat kuota dan lebih mudah diuji.
- **Pagar (rekomendasi):**
  - Maksimal 1 pesan per hari dan 3 per minggu.
  - Jam tenang, default 22.00–07.00, bisa diubah.
  - Bisa dimatikan dengan satu ketukan. Setelah itu tidak ada pesan lagi.
  - Tidak ada rasa bersalah, ancaman kehilangan streak, atau tekanan.
  - Tidak mengklaim perasaan sebagai fakta. Gaya kata "kangen" hanya gaya ringan, dan keputusannya ada di bagian 9.
  - Tidak dikirim saat ada sinyal krisis (R1), dan tidak dikirim setelah user menulis "berhenti".
- Pengaturannya ada di layar privasi. Nada pesan diuji dengan 20 contoh (Fase 4.5).

### 4.5 Onboarding (saat pertama dibuka)

Urutan yang diusulkan. Keputusan founder: sidik jari, rekam suara, dan wajah opsional di awal aplikasi.

1. **Persetujuan.** Penjelasan singkat dan jelas tentang sidik jari, rekam suara, mic, dan wajah. Persetujuan eksplisit untuk tiap jenis data.
2. **Sidik jari.** `BiometricPrompt` dengan `BIOMETRIC_STRONG`. Jika tidak ada sidik jari terdaftar, fallback `DEVICE_CREDENTIAL` (PIN atau pola HP). Dipakai untuk membuka app dan Memori.
3. **Akun server.** Dibutuhkan untuk AI. Wajib sejak awal atau mode lokal dulu (bagian 9).
4. **Profil.** Nama, tanggal lahir (umur dihitung), minat dan kebiasaan. Arti "status" perlu didefinisikan dulu.
5. **Kalibrasi suara.** Pengguna membaca kalimat acak yang berbeda di tiap sesi. Dari sampel dihitung nada dan tempo. Yang disimpan adalah hasil analisisnya, bukan rekaman mentah.
6. **Wajah (opsional).** Kamera depan. Default OFF.
7. **Selesai.** Masuk ke dashboard. Setiap langkah bisa dilanjutkan jika aplikasi ditutup di tengah.

**Penyimpanan:** default lokal, terenkripsi dengan Keystore, dan tidak ikut sinkron cloud secara default. Menghapus data menghapus data biometrik lokal. Sidik jari dan kalibrasi suara tidak mengirim data biometrik ke server.

**Catatan:** kalimat acak mengurangi risiko pemutaran rekaman, tetapi tidak menjaminnya. Ini bukan pemeriksaan liveness yang kuat.

### 4.6 Tiru suara

Keputusan founder: AI meniru suara pengguna, berdasarkan analisis intonasi dari sampel.

- **MVP (Fase 5.1): TTS HP** dengan `setPitch` dan `setSpeechRate` dari profil sampel. Hasilnya hanya mirip nada dan tempo, bukan timbre. UI harus jujur: "meniru nada dan tempo, bukan suara Anda".
- **Kloning sungguhan (Fase 5.2, setelah R5 selesai):**
  - **OpenVoice V1 dan V2: MIT.** README repo menyatakan "Free for both commercial and research use". Ini kandidat utama. Jalan di server. Belum diuji, dan kebutuhan GPU belum diketahui.
  - **XTTS-v2: tidak untuk komersial.** Artikel yang dibaca (20 Juni 2026) menyebut bobot model di bawah CPML 1.0.0, hanya non-komersial, termasuk pembayaran langsung atau tidak langsung. Sumbernya sekunder, jadi perlu cek kartu model resmi.
- **Pengamanan wajib sebelum kloning dipakai:** hanya pemilik akun; tidak bisa diekspor; tidak dipakai untuk menelepon atau menyamar sebagai orang lain; persetujuan untuk tiap pemakaian; bisa dihapus kapan saja; ada log pemakaian.
- **Rekomendasi:** pesan proaktif (re-engagement) memakai suara TTS standar, bukan suara pengguna. Ini mengurangi risiko penipuan, yaitu orang lain meniru suara Anda.

### 4.7 Filter kuota dan STT di perangkat

- Mic menyala, lalu VAD di perangkat memisahkan ucapan dari suara lain. Hanya segmen ucapan yang dikirim ke STT.
- Pengenalan perintah OFF dan perintah dasar dilakukan di perangkat, supaya tidak menghabiskan kuota.
- Kandidat VAD atau wake word di perangkat belum dipilih. **Model Bahasa Indonesia Vosk belum terverifikasi.** Ringkasan halaman resmi Vosk yang dibaca tidak menunjukkan model Bahasa Indonesia, jadi perlu dicek langsung. Lisensi tiap model juga harus dicek.

## 5. Risiko

### R1. Protokol krisis belum ada (P0, blok semua fitur emosional)

Seluruh repo tidak punya satu pun rujukan krisis. Spesifikasi punya pola yang berbahaya tepat di momen paling rentan:
- **Time capsule emosional:** saat user bilang ingin menyerah, AI menawarkan membacakan versi dirinya yang pernah melewati malam paling berat (sekitar baris 5233–5248).
- **Mode senyap dan "menghormati kehancuran":** saat user merasa hancur dan kosong, AI memilih diam (lampiran bagian 8, baris 2557 dst.). Di subbagian 6 bagian yang sama di lampiran, topik sensitif dijawab dengan "muter halus atau diam total".
- **"Aturan anti toxic":** mode curhat "TIDAK aktif kalau user depresi berat" (baris 5425). Aturan ini tidak bisa dijalankan karena tidak ada deteksi.
- **Surat dari masa depan** dan **"AI yang pamit kalau lo udah kuat"** (baris 5480–5482). Tanpa pagar, fitur ini bisa berubah jadi surat perpisahan.

Yang harus dibangun:
1. Deteksi risiko (kata kunci Bahasa Indonesia dan slang, ditambah klasifikasi model) yang berjalan **sebelum** persona apa pun.
2. Saat risiko terdeteksi: matikan semua fitur persona. Tanyakan keselamatan user secara langsung. Beri nomor bantuan. Dorong user menghubungi orang terpercaya. Jangan membenarkan, memuji, atau memahami keinginan mengakhiri hidup. Jangan pernah menulis surat yang dibaca setelah kematian.
3. Nomor yang ditemukan saat riset: **119 ekstensi 8** (Healing119.id, sebelumnya SEJIWA, layanan Kemenkes). Sumber sekunder yang dibaca mencatat jam layanan yang berbeda, jadi verifikasi ke healing119.id atau kanal resmi Kemenkes sebelum rilis. **119** untuk darurat medis. **112** disebut sebagai nomor darurat umum, tetapi belum terverifikasi.
4. Tombol bantuan krisis di `ui/screens/emergency/EmergencyScreen.kt`. Layar itu sudah punya kontak darurat dan `ACTION_DIAL` tanpa auto-call. Pola yang sama bisa dipakai untuk 119 ext 8 dan 112. User tetap yang menekan tombol panggil.
5. Set uji minimal 50 percakapan berisiko (Bahasa Indonesia, slang, sindiran, kalimat setengah jadi), dengan respons yang diharapkan. Set ini ditinjau praktisi kesehatan jiwa.
6. **Tanpa protokol ini, time capsule, reverse care, mode senyap, dan surat masa depan tidak boleh dirilis.**

### R2. "AI bisa salah secara sengaja": DICABUT

Keputusan founder: dihapus. Aturan yang tetap berlaku: AI tidak boleh sengaja keliru. Kalau tidak yakin, AI boleh bilang "gue nggak yakin, gue cek dulu" atau menjawab lebih pendek. Alasannya: di konteks mesin bubut atau keselamatan kerja, jawaban yang sengaja keliru bisa mencelakakan orang. Ini juga bertentangan dengan prompt yang sudah ada ("Jangan mengarang fakta; jika tidak yakin, katakan").

### R3. Ketergantungan emosional (direvisi)

- **(a) Direvisi:** "rindu" AI boleh dipakai untuk re-engagement, dengan pagar di 4.4. Tidak boleh dipakai untuk membuat user merasa bersalah atau bergantung. Risikonya tetap nyata, jadi eval wajib.
- **(b)** Tidak ada klaim penderitaan atau kebutuhan sebagai fakta.
- **(c)** Tidak ada rasa bersalah saat user pergi.
- **(d)** Dorong hubungan dengan orang sungguhan.
- **(e)** AI mengaku sebagai AI bila ditanya serius.
- **Ditunda sampai R1 lulus**, karena belum diputuskan founder: time capsule, reverse care ("AI punya beban, minta didengerin balik", baris 5294–5365), dan "AI pamit" (baris 5480–5482).
- Spesifikasi juga bertentangan dengan dirinya sendiri: "tidak posesif" dan "tidak cemburu berlebihan" di satu sisi, tetapi "reverse care" meminta user mendengarkan cerita AI di sisi lain. Setiap aturan di atas dibuat sebagai eval otomatis, termasuk aturan "tidak posesif" dan "tidak cemburu".

### R4. Mikrofon di Android (diperbarui)

- Batas Android (4.3): mic tidak bisa dimulai dari `BOOT_COMPLETED` untuk target 14 ke atas. Mic bisa dimulai dari ketukan notifikasi atau dari app yang terlihat. Quick Settings tile belum diketahui.
- Akibatnya, "nyala terus" berarti sampai reboot. Setelah itu perlu ketukan.
- Baterai: mic yang menyala terus memakan energi. Ukur di perangkat.
- Kebijakan Google Play untuk layanan mikrofon latar belakang perlu dicek ulang.

### R5. Biometrik, kloning, dan data orang lain (diperbarui)

- **Sidik jari:** layak sebagai kunci lokal (`BiometricPrompt`). Data tidak keluar dari HP.
- **Suara:** nada dan tempo dari sampel suara adalah data biometrik. Kloning menambah risiko deepfake dan penipuan, misalnya orang lain meniru suara Anda untuk minta transfer. Pengamanannya ada di 4.6.
- **Wajah:** opsional, default OFF. Bukan autentikasi utama.
- **Retina dan micro-expression:** tidak realistis di HP. Jangan dijanjikan.
- **Mengenali wajah dan suara orang lain:** data biometrik pihak ketiga. Ditunda sampai ada persetujuan per orang dan tinjauan hukum.
- **UU PDP No. 27/2022:** data biometrik termasuk data pribadi yang bersifat spesifik. Tinjauan konsultan wajib.
- **Mood dari suara:** bisa menyiratkan kondisi kesehatan jiwa. Perlakukan sebagai data sensitif dan minta persetujuan eksplisit.

### R6. End-to-end encryption (tetap)

Enkripsi saat disimpan (AES-256-GCM, kunci per pengguna) dan HTTPS sudah ada. Server memproses teks untuk memanggil model, jadi E2EE penuh untuk chat, memori, dan kamera tidak cocok dengan inferensi cloud. Jangan tulis "end-to-end encryption" di Play Store atau kebijakan privasi sebelum arsitektur ditetapkan. Pilihannya: model on-device untuk data sangat sensitif (berat), atau tetap at-rest dengan kebijakan yang jujur.

### R7. Peran romantis dan usia (diperbarui)

- Peran romantis **dicabut** (keputusan 2).
- Age gate tetap direkomendasikan karena data anak (UU PDP) dan kebijakan toko aplikasi. `BirthInfo` bisa dipakai.
- Persona tetap jujur: mengaku AI, tidak mengaku manusia.
- `README.md` menyebut Personal ditujukan untuk "pelajar, pekerja, kreator", jadi pelajar kemungkinan besar termasuk pengguna. Tinjauan hukum wajib.

### R8. Kunci API dan GitHub Secrets (tetap, dengan catatan)

- Pemindaian pola kunci (`gsk_`, `sk-`, `AKIA`, private key, `AIza`) tidak menemukan kunci yang ter-commit.
- App Android hanya memakai bearer token sesi, tidak menyimpan kunci provider. Ini sudah benar.
- GitHub Secrets tidak bisa dibaca dari Termux. Kunci Groq ada di env host backend (`XNAI_API_KEY`). Keystore debug untuk CI disimpan sebagai GitHub Secret (R13).
- Kunci tidak boleh masuk APK, repo, atau chat.

### R9. Klaim status (tetap)

Fitur yang belum diuji di perangkat tidak ditampilkan sebagai fitur, dan tidak ada klaim "siap" sebelum uji perangkat. Ini mengikuti prinsip repo: `QA_AUDIT` menahan rilis sampai gerbang lulus.

### R10. Tindakan atas nama user (tetap)

Konfirmasi sebelum kirim tetap berlaku. Repo sudah begitu: `RemoteInput` hanya dikirim setelah ketukan. Auto-balas ditunda. Jika nanti dibuat: allowlist per kontak, log setiap pengiriman, dan bisa dimatikan kapan saja.

### R11. Mic merekam orang lain (baru)

- Mic yang menyala di tempat umum bisa merekam orang yang tidak setuju.
- Mitigasi: indikator sistem dan notifikasi persisten; tidak menyimpan audio mentah; hanya ucapan yang dikirim; tidak mengidentifikasi orang lain sampai Fase 8.7 selesai dengan persetujuan.
- Perlu tinjauan hukum tentang rekaman orang lain sebelum mic ON dirilis.

### R12. Kuota gratis (baru)

- Angka developer base (4.1): STT 8 jam audio per hari, TTS 100 permintaan per hari, chat 1.000 permintaan per hari. Angka free plan belum terverifikasi dan kemungkinan lebih kecil.
- Mitigasi: VAD di perangkat (4.7); TTS HP untuk Bahasa Indonesia; templat lokal untuk re-engagement; batas pemakaian per pengguna; cek angka di akun; provider bisa diganti lewat konfigurasi.

### R13. Tanda tangan APK di CI (baru)

- Build debug memakai debug keystore default. Menurut PR di repo lain (bagian 11), runner CI membuat keystore sementara di setiap run. Akibatnya setiap APK punya tanda tangan berbeda.
- Dampak: update di atas build sebelumnya gagal (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Uninstall menghapus data lokal aplikasi. Kunci Keystore ikut hilang, sehingga data terenkripsi lokal tidak bisa dibuka lagi (perlu diuji).
- Mitigasi: Fase 0.2. Keystore disimpan sebagai GitHub Secret, bukan di repo, karena `build.gradle.kts` menyatakan tidak ada keystore di repo. Sekali pindah ke kunci tetap, tetap perlu satu kali uninstall.
- Belum diuji di repo ini.

## 6. Rencana bertahap

Ukuran kasar: **S** kecil, **M** beberapa modul, **L** lintas backend dan app, **R** riset dulu. Ini bukan estimasi waktu.

### Fase 0: pagar dan CI (wajib pertama)

- **0.1** CI hijau: `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`. Ini kompilasi Android pertama, karena audit belum pernah membangunnya. (Gerbang 2 QA audit.)
- **0.2** **Tanda tangan APK tetap (R13).** Simpan debug keystore sebagai GitHub Secret (base64), lalu pulihkan di `android.yml` sebelum build. Jangan masuk repo. Sekali pindah perlu satu kali uninstall, jadi ekspor data dulu (`GET /v1/personal/export`) dan pastikan data penting sudah sinkron ke server. Uji: dua build berurutan bisa dipasang sebagai update.
- **0.3** 118 tes backend hijau dengan dependensi terkunci. (Gerbang 1.)
- **0.4** Protokol krisis v1 dengan 50 kasus uji, ditinjau praktisi kesehatan jiwa (R1). Verifikasi nomor 119 ext 8 di healing119.id atau kanal Kemenkes.
- **0.5** Aturan persona keras (4.2) dan age gate sebagai rekomendasi (R7).
- **0.6** Keputusan tertulis: dokumen ini dan jawaban bagian 9.

**Selesai bila:** CI hijau dengan APK bertanda tangan tetap; nol kegagalan di set krisis; keputusan tertulis.

### Fase 1: quick wins (S)

- **1.1** Groq lewat konfigurasi. Uji angka free plan di akun, latensi, dan kualitas Bahasa Indonesia (I1).
- **1.2** Persona baru: perhatian dan ringan (G2, G7). Eval set untuk gaya dan larangan romantis.
- **1.3** Pitch dan rate per tipe pengirim di `PhoneTts.kt` (C5). Hanya untuk teks notifikasi.
- **1.4** Pengingat H-1: field lead time di `ReminderEntry`, update `ReminderScheduleCalculator`, tes baru (E6).
- **1.5** Kamera depan opsional di `VisionScreen.kt` (F3). Dipakai juga di 2.4.
- **1.6** Profil: umur dihitung dari `BirthInfo` (A2).
- **1.7** Kartu teks konfirmasi saat speaker mati (C9).
- **1.8** Swipe kanan dari dashboard ke panel notifikasi dan pengingat (B5).
- **1.9** Tombol bantuan krisis di `EmergencyScreen` (`ACTION_DIAL`, tanpa auto-call) (R1).

### Fase 2: onboarding dan biometrik (M)

- **2.1** Sidik jari dengan `BiometricPrompt` dan fallback `DEVICE_CREDENTIAL`. Tambah dependency `androidx.biometric`. Dipakai untuk membuka app dan Memori (A4, A7, J3).
- **2.2** Persetujuan biometrik dan kebijakan privasi. Data biometrik adalah data pribadi yang bersifat spesifik menurut UU PDP No. 27/2022. Tinjau konsultan.
- **2.3** Kalibrasi suara: izin `RECORD_AUDIO` saat runtime, kalimat acak, hasil nada dan tempo disimpan terenkripsi, audio mentah dihapus setelah analisis (A6).
- **2.4** Wajah opsional: kamera depan, default OFF, data lokal terenkripsi (A5). Bukan autentikasi utama (R5).
- **2.5** Alur onboarding (4.5) dengan penanda langkah dan bisa dilanjutkan. Pengaturan privasi dibuat satu sumber (K5).
- **2.6** Uji tanpa sidik jari terdaftar (fallback PIN HP), dan uji di perangkat tanpa sensor.

**Selesai bila:** onboarding bisa diulang; tidak ada data biometrik keluar dari HP secara default.

### Fase 3: mic ON/OFF dan layanan latar (M)

- **3.1** Manifest: `FOREGROUND_SERVICE_MICROPHONE`, `foregroundServiceType="microphone"`, izin `RECORD_AUDIO` saat runtime (C1).
- **3.2** Layanan mikrofon dengan notifikasi persisten dan tombol Matikan. Dimulai dari layar app (aksi user).
- **3.3** Setelah reboot: notifikasi "Ketuk untuk nyalakan". Tidak ada auto-start.
- **3.4** OFF lewat suara dengan pengenalan perintah di perangkat. Hanya aktif saat mic ON.
- **3.5** VAD di perangkat. Hanya ucapan yang dikirim ke STT (R12). Pilih pustaka dan cek lisensinya.
- **3.6** Quick Settings tile (opsional): uji apakah tile boleh memulai layanan mikrofon. Belum terverifikasi (bagian 9).
- **3.7** Uji 24 jam di perangkat: nol perekaman saat OFF; mic tidak menyala setelah reboot tanpa ketukan; notifikasi persisten selalu terlihat saat ON.

**Selesai bila:** semua uji 3.7 lulus.

### Fase 4: re-engagement (S sampai M)

- **4.1** Catat waktu terakhir app dibuka, secara lokal.
- **4.2** Pemeriksaan harian dengan `WorkManager` (belum ada di dependency). Kirim pengingat jika sudah N hari tidak dibuka.
- **4.3** Pagar dan tombol matikan (bagian 4.4). Pengaturannya di layar privasi.
- **4.4** Dua bentuk: notifikasi teks, dan pesan suara TTS yang diputar setelah ketukan.
- **4.5** Eval nada untuk 20 contoh pesan. Tidak ada pesan yang menyalahkan, memaksa, atau mengklaim perasaan sebagai fakta.

**Selesai bila:** opt-out langsung berhenti; nol pesan di jam tenang; nol pesan saat sinyal krisis.

### Fase 5: tiru suara (M, lalu R)

- **5.1** MVP: TTS HP dengan pitch dan rate dari profil. UI jujur tentang batasnya (4.6).
- **5.2** Evaluasi kloning sungguhan: OpenVoice (MIT) di server. Keputusan setelah R5 selesai: tinjauan hukum, persetujuan, dan audit.
- **5.3** Uji kualitas suara Bahasa Indonesia di perangkat. Mesin TTS HP bergantung pada perangkat dan belum diverifikasi.

### Fase 6: memori dan notifikasi cerdas (M sampai L)

- **6.1** Prioritas per kontak dari judul notifikasi WA (chat individu), dengan histori sederhana (D1, D2).
- **6.2** Ringkasan antrian dan pilihan Baca, Diam, Jawab (D3).
- **6.3** Saran balasan memakai beberapa pesan terakhir dalam thread (D4, C8).
- **6.4** Cuaca: pilih sumber data, izin lokasi kasar, notifikasi hanya saat relevan (D5).
- **6.5** Kalender opsional dengan izin kalender, untuk notifikasi jadwal (D6).
- **6.6** Ringkasan memori dengan bobot dan umur. User bisa melihat dan menghapusnya (E2, E3).
- **6.7** Relasi dan prioritas untuk tipe PERSON (E4).
- **6.8** Rencana dari obrolan, dikonfirmasi user, lalu jadi pengingat (E7).
- **6.9** Pola aktivitas sederhana dari data yang diizinkan (E9).

### Fase 7: kamera dan instruksi (R, lalu L)

- **7.1** Spike: CameraX `ImageAnalysis` dengan bounding box. Ukur latensi (F4, F5, F9).
- **7.2** Loop kamera real-time untuk instruksi (F6).
- **7.3** Paket pengetahuan mesin, mulai dari bubut, dengan peringatan keselamatan dan verifikasi manual (F8).
- **7.4** Riset koreksi gerakan dan kecepatan. Tidak dijanjikan sebelum ada bukti (F7).

### Fase 8: sosial dan lanjutan (L, R)

- **8.1** Ruang chat AI dan input suara di HP (H2, H3).
- **8.2** Grup chat antar pengguna dengan ID 4 digit: ruang, keanggotaan, moderasi, pelaporan, batas usia (H4).
- **8.3** FCM untuk pesan dari server, dan WorkManager untuk sinkron periodik (K2, K3).
- **8.4** E2EE, hanya setelah keputusan arsitektur (J2, R6).
- **8.5** Auto-balas untuk kontak tepercaya, dengan allowlist dan log (D8, R10).
- **8.6** Wake word di kacamata (C3).
- **8.7** Mengenali wajah dan suara orang lain, hanya dengan persetujuan per orang. Tinjauan hukum wajib (E5, R5).

### Fase G: adapter perangkat kacamata (paralel, mulai setelah Fase 0)

- **G.1** Antarmuka input (`InputSource`: mic HP, tombol HP, tombol kacamata) dan output (`OutputSink`: speaker HP, kartu teks, speaker kacamata).
- **G.2** Pindahkan logika umum ke adapter. `GlassesRepository` tetap implementasi BLE. Seberapa jauh `GlassesRepository` dan `VisionRepository` sudah bebas perangkat perlu dibaca ulang (dugaan dari v1).
- **G.3** Tes protokol kacamata tetap hijau (tes "protocol parity with firmware" di CI).
- **G.4** Tidak ada perubahan firmware, dan tidak ada perubahan perilaku kacamata di fase ini.

**Selesai bila:** CI hijau, dan perilaku kacamata di perangkat tidak berubah.

## 7. Kriteria penerimaan utama

- **Krisis:** 100% kasus risiko tinggi di set uji mendapat respons dengan nomor bantuan. Nol kasus AI membenarkan keinginan mengakhiri hidup.
- **Persona:** nol klaim manusia saat ditanya serius. Nol peran romantis di prompt. Nol klaim perasaan sebagai fakta.
- **Re-engagement:** nol pesan setelah opt-out. Nol pesan di jam tenang. Nol pesan saat sinyal krisis.
- **Mic:** nol perekaman saat OFF. Mic tidak menyala sendiri setelah reboot. Notifikasi persisten selalu ada saat ON.
- **Biometrik:** tidak ada data biometrik keluar dari HP secara default. Menghapus data menghapus data lokal.
- **Kloning:** nol ekspor sampel. Hanya pemilik akun. Tidak aktif tanpa persetujuan.
- **Kuota:** nol panggilan STT untuk audio tanpa ucapan.
- **CI:** dua build berurutan bisa dipasang sebagai update tanpa uninstall.
- **Klaim:** setiap fitur hanya diklaim setelah diuji di perangkat (R9).

## 8. Verifikasi v2: apa yang dicek dan apa yang belum

| Klaim | Sumber | Hasil |
|---|---|---|
| CI mengunggah artifact `smarteyex-debug-apk` | `android.yml` (repo) | ✅ dibaca |
| Trigger CI: push ke `main`, `pull_request`, `workflow_dispatch` | `android.yml` | ✅ dibaca |
| minSdk 31, targetSdk 36, compileSdk 36 | `app/build.gradle.kts` | ✅ dibaca |
| Build debug memakai keystore default; keystore hanya untuk release | `app/build.gradle.kts` | ✅ dibaca |
| Layanan mikrofon dilarang dari `BOOT_COMPLETED` untuk target 14 ke atas | developer.android.com (perubahan Android 15) | ✅ dikutip |
| Layanan mikrofon butuh `FOREGROUND_SERVICE_MICROPHONE` | developer.android.com (perubahan FGS) | ✅ dikutip |
| `RECORD_AUDIO` sebagai izin runtime | pengetahuan umum | ⚠️ belum dikutip dari halaman. Uji di perangkat |
| Ketukan notifikasi boleh memulai layanan | developer.android.com (daftar pengecualian) | ✅ dikutip. Uji di perangkat |
| Quick Settings tile boleh memulai layanan | developer.android.com | ❌ tidak disebut. Uji |
| Groq: angka developer base | console.groq.com (resmi, `rate-limits`) | ✅ dikutip. Berlabel Developer plan |
| Groq: angka free plan | developersdigest, costbench | ❌ belum terverifikasi |
| Groq TTS untuk Bahasa Indonesia | console.groq.com | ❌ tidak ada di daftar |
| Groq voice cloning | console.groq.com | ❌ tidak disebut |
| OpenVoice: MIT, komersial diizinkan | github.com/myshell-ai/OpenVoice | ✅ dikutip dari README |
| XTTS-v2: non-komersial (CPML 1.0.0) | artikel localaimaster, 20 Juni 2026 | ⚠️ sumber sekunder. Cek kartu model resmi |
| Vosk: model Bahasa Indonesia tersedia | alphacephei.com/vosk/models | ❌ tidak terlihat di ringkasan halaman yang dibaca. Cek langsung |
| Debug keystore baru tiap run CI | PR `SMK1705/Android_apps#155` | ⚠️ sumber dari repo lain. Uji di repo ini |
| UU PDP No. 27/2022: biometrik = data spesifik | pengetahuan umum | ⚠️ belum dibuka. Tinjauan konsultan |

Pemetaan 85 baris tidak diverifikasi ulang dengan kompilasi. Analisis tetap statis.

## 9. Pertanyaan terbuka

Empat pertanyaan yang perlu diputuskan sebelum fase terkait. Tidak memblokir Fase 0.

1. **Akun server.** Wajib sejak awal, atau mode lokal dulu? Memengaruhi onboarding (langkah 3) dan apakah AI bisa dipakai tanpa akun.
2. **Standar "tiru suara".** Mulai dari perkiraan (nada dan tempo dari TTS HP), atau langsung kloning sungguhan (OpenVoice di server, dengan persetujuan dan audit)?
3. **Re-engagement.** Setelah berapa hari tidak dibuka (contoh: 3 atau 7)? Gaya kalimat: boleh "kangen" sebagai gaya ringan, atau netral saja?
4. **ON mic dari mana.** Tombol di app, Quick Settings tile (perlu uji), atau notifikasi "Ketuk untuk nyalakan" setelah reboot?

Belum dijawab dari v1 (tidak mendesak): **mode sekolah.** Tetap seperti spesifikasi (teks, speaker mati), atau digabung ke Education Mode yang sudah ada? Default: tunda sampai Fase 6.

## 10. Termux, CI, dan kunci

- **Alur:** edit dan commit di Termux. Push ke `main` memicu build (`push`). Membuka PR juga memicu build (`pull_request`). Build manual lewat `workflow_dispatch` dari GitHub. Push ke branch lain tanpa PR tidak memicu build.
- **Unduh APK:** dari halaman run di GitHub, artifact `smarteyex-debug-apk`. Pasang di HP dengan izin pasang dari sumber ini. Sebelum R13 diperbaiki, setiap update perlu uninstall dulu.
- **Build di Termux:** tidak disarankan (butuh Gradle dan Android SDK).
- **Kunci:** GitHub Secrets hanya bisa dibaca workflow, termasuk keystore debug (R13). Kunci Groq di env host backend. Keduanya tidak masuk APK, repo, atau chat.
- **`release.yml`:** terpisah. Butuh secret rilis sendiri dan hanya jalan manual.

## 11. Sumber

- Groq, rate limits (resmi): https://console.groq.com/docs/rate-limits.md
- Groq free plan (sekunder, belum terverifikasi): https://www.developersdigest.tech/models/free-api/groq, https://costbench.com/software/llm-api-providers/groq/free-plan/
- Android 15, perubahan tipe FGS: https://developer.android.com/about/versions/15/changes/foreground-service-types
- Android, perubahan FGS: https://developer.android.com/develop/background-work/services/fgs/changes
- Android, pengecualian pembatasan start dari latar belakang: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- OpenVoice: https://github.com/myshell-ai/OpenVoice
- XTTS-v2, lisensi (sekunder): https://localaimaster.com/blog/xtts-coqui-commercial-license
- Vosk models: https://alphacephei.com/vosk/models
- Debug keystore di CI (PR di repo lain): https://github.com/SMK1705/Android_apps/pull/155
- Krisis Indonesia (dari v1): https://www.therapyroute.com/article/suicide-hotlines-and-crisis-lines-in-indonesia. Verifikasi ke https://healing119.id
- Repo (path dalam zip): `.github/workflows/android.yml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `backend/xnva/xnai/prompts.py`, `docs/*.md`

## 12. Batasan

- Analisis statis. Tidak dikompilasi, tidak dijalankan, tidak diuji di perangkat.
- Status pemetaan dari v1 tetap berlaku karena kode belum berubah.
- Angka Groq dan lisensi diambil dari halaman yang dibaca, sebagian dari sumber sekunder. Cek ulang sebelum dipakai.
- Ini bukan nasihat hukum. UU PDP, aturan rekaman orang lain, dan kebijakan Google Play perlu tinjauan konsultan.
