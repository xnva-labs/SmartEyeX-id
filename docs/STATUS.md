# Status implementasi (jujur)

Aturan proyek: **tidak ada fitur simulasi yang dipresentasikan sebagai fitur produksi.** Tabel ini adalah sumber kebenaran untuk apa yang boleh diklaim.

Legenda: ✅ implementasi dan tes otomatis tersedia dalam source · 🟡 ada, tetapi **belum dibuktikan lewat build/integrasi/perangkat** pada audit ini · 🔴 belum ada. Lihat catatan batas eksekusi di bagian masing-masing.

## Backend (`backend/`)

**Status 10 Desember 2026 (kamera live dan balas otomatis):** suite backend dijalankan dan **188 tes lulus** di lingkungan pengembangan
(132 pada zip 1 Desember + 56 tes baru: 14 kamera live, 36 balas otomatis, 6 kesesuaian teks krisis Kotlin dan server). Belum diulang di CI
atau terhadap penyedia model nyata.

**Status 13 November 2026 (increment keselamatan dan pendamping):** suite backend dijalankan dan **132 tes lulus** di lingkungan pengembangan
(118 lama + 14 tes protokol krisis). Catatan audit sebelumnya di bawah ini sudah tidak berlaku untuk suite Flask di lingkungan itu, tetapi
belum diulang di CI atau terhadap penyedia model nyata.

**Status audit 5 November 2026 (increment integrasi):** 118 metode tes backend terdefinisi. Suite Flask masih terblokir saat collection karena `Flask` tidak tersedia dan akses paket eksternal gagal; definisi tes bukan bukti tes lulus. Pemeriksaan sintaks Python, migrasi SQLite v1→v3, integritas DB, dan kesesuaian hasil generator OpenAPI dijalankan terpisah.

| Fitur | Status | Bukti / catatan |
|---|---|---|
| Autentikasi Personal & Enterprise, refresh rotasi, deteksi pemakaian ulang, penguncian, ganti password, sesi | ✅ | `tests/test_auth.py` |
| Pemisahan realm (DB, token, kunci) | ✅ | tes token silang-realm, tes isolasi |
| RBAC 5 peran, aturan penetapan peran, owner terakhir | ✅ | `tests/test_enterprise.py::RbacTests` |
| Isolasi tenant (semua sumber daya) | ✅ | `TenantIsolationTests` |
| Enkripsi saat tersimpan; teks asli tidak ada di berkas DB | ✅ | tes memori, tugas, KB, secret perangkat |
| Crypto-shredding saat hapus akun/organisasi | ✅ | tes hapus akun/organisasi |
| Audit rantai hash, verifikasi, ekspor, retensi dengan checkpoint | ✅ | `InsightTests`, `test_core.py` |
| Organisasi, divisi, karyawan, undangan, proyek, tugas, komentar, pengumuman | ✅ | `tests/test_enterprise.py` |
| Knowledge base (BM25 atas indeks buta, visibilitas per peran) | ✅ | `KnowledgeTests` |
| Rapat + ringkasan, laporan, analitik agregat, transparansi | ✅ | `InsightTests`, `test_xnai.py` |
| Registri kacamata, secret, rotasi, pencabutan, telemetri | ✅ | `tests/test_devices.py` |
| XNAI chat/vision/translate/transcribe/saran balasan: pembentukan permintaan, gerbang izin & kuota, pemetaan error, sanitasi gambar | ✅ | diuji terhadap **server penyedia tiruan lokal** (`tests/helpers.py::Upstream`) |
| Kamera live: `POST /v1/xnai/vision/live` (1–3 gambar + ringkasan sebelumnya, atau pertanyaan; krisis dulu; kuota live terpisah; pembatas per menit; petunjuk jarak irisan) | ✅ | `tests/test_live.py` (14 tes) terhadap penyedia tiruan; gambar tidak disimpan, hanya metadata aktivitas. [LIVE_VISION.md](LIVE_VISION.md) |
| Balas otomatis: `POST /v1/xnai/autoreply` (krisis dulu → teks pihak ketiga tanpa model; lalu consent dan kuota; prompt dengan data bertanda; penyaring keluaran; model boleh diam) | ✅ | `tests/test_autoreply.py` (36 tes) dan `tests/test_android_texts_sync.py` (6 tes: teks krisis dan kalimat standar di Kotlin sama dengan di server). Yang diuji: urutan, penyaring, penolakan; bukan mutu balasan model |
| XNAI **terhadap penyedia nyata** (OpenAI, Anthropic, vLLM, …) | 🟡 | membutuhkan kredensial operator; bentuk request mengikuti dokumentasi publik API tersebut |
| Protokol krisis: pesan berisiko dijawab balasan statis **sebelum** persona, izin cloud, kuota, dan model; persona Personal tanpa peran romantis, menyatakan diri AI | ✅ | `tests/test_safety.py` (14 tes), [CRISIS_PROTOCOL.md](CRISIS_PROTOCOL.md); yang diuji adalah pola dan urutan pemeriksaan, bukan perilaku model |
| Peninjauan pola krisis oleh praktisi kesehatan jiwa, verifikasi nomor 119 ekstensi 8, eval perilaku model pada giliran lanjutan | 🔴 | wajib sebelum rilis publik |
| Backup/restore, rotasi kunci induk, CLI operator | ✅ | `tests/test_ops.py` |
| Dokumentasi API selalu sinkron dengan rute | 🟡 | generator diperbarui untuk 18 operasi Education; YAML lolos pemeriksaan deterministik lokal, tetapi tes Flask belum dapat dijalankan di lingkungan audit |
| Education Mode server (kelas, roster, sesi, kebijakan, progres, kuis, tutor privat adaptif, translasi, pengakuan kebijakan perangkat) | 🟡 | 18 operasi tercantum di generator OpenAPI; kuis dinilai server dan kunci jawaban tidak dikirim ke siswa; tutor adaptif memakai progres/score; cloud consent ditegakkan oleh XNAI service; sesi kadaluarsa diaudit; tes regresi ditulis tetapi runtime belum dijalankan di audit ini |
| Image Docker, compose, Caddy/HTTPS | 🟡 | tidak dijalankan di lingkungan penulis; CI membangun image |
| Notifikasi push (FCM) | 🔴 | hanya kotak masuk (polling) |
| Pengiriman email undangan/reset password | 🔴 | kode undangan ditampilkan ke admin; belum ada alur lupa password |
| PostgreSQL / multi-node | 🔴 | SQLite satu node |
| SSO (OIDC/SAML), MFA | 🔴 | |
| Pencarian semantik (embedding) | 🔴 | BM25 kata kunci |
| Unggah PDF/DOCX ke knowledge base | 🔴 | teks/markdown dan foto (OCR via XNAI) |
| Dashboard admin berbasis web | 🔴 | fungsi admin tersedia lewat API dan tab Enterprise di aplikasi |

## Aplikasi Android (`app/`)

| Fitur | Status | Catatan |
|---|---|---|
| Fitur lokal yang sudah ada (reminder, memori, privasi, translasi UI, darurat, dsb.) | ✅/🟡 | perilaku lokal nyata; bukan data demo. Perlu verifikasi build dan perangkat |
| Perpustakaan belajar + progress pribadi lokal + rencana belajar XNAI | 🟡 | data lokal lama tetap dipertahankan; EducationScreen guru/siswa terhubung ke Education API untuk roster, sesi, kebijakan, kuis, progres, tutor, dan translasi; belum dikompilasi/diuji di perangkat |
| PIN: PBKDF2 + HMAC Keystore + lockout; migrasi hash lama | 🟡 | diperketat agar gagal tertutup ketika HMAC Keystore tidak tersedia; belum dikompilasi di Android |
| Memori dan Reminder terenkripsi Keystore; migrasi plaintext lama | 🟡 | Memory dan Reminder memakai AES-GCM + AAD terpisah; migrasi plaintext memakai commit terverifikasi; ciphertext/tombstone yang gagal didekripsi tidak lagi dibaca sebagai daftar kosong; seluruh write/sync diblokir fail-closed dan error ditampilkan; teks reminder tidak dibawa di Intent alarm; implementasi Android belum dibuktikan dengan perangkat/Gradle |
| Login Personal/Enterprise, undangan, sesi terenkripsi, auto-refresh | 🟡 | |
| XNAI, Vision, Translation lewat server | 🟡 | |
| Layar Enterprise berbasis server: tugas, pengumuman, tim, knowledge base, wawasan/audit, notifikasi | 🟡 | papan lokal lama tetap dipertahankan; belum ada build/lint Android yang dapat diverifikasi |
| Klien BLE kacamata: scan, bonding, autentikasi, perintah, foto, suara, speaker | 🟡 | codec protokol: tes unit paritas dengan firmware (jalan di CI) |
| Asisten gestur (tahan = bicara, tekan = lihat, dobel = baca teks) | 🟡 | |
| Hapus akun dalam aplikasi (syarat Google Play) | 🟡 | |
| Sinkronisasi memori/reminder ke server | 🟡 | Dua arah dengan consent server, last-write-wins, tombstone penghapusan, offset jam server, cursor per akun, dan pengikatan identitas akun terenkripsi; Reminder lokal kini AES-GCM; uji runtime Android dan retry saat offline belum dijalankan; sync otomatis pada edit lokal/foreground + tombol manual, belum WorkManager background job |
| Notification Listener + saran XNAI + balasan eksplisit | 🟡 | Feed berasal dari NotificationListenerService; saran XNAI hanya setelah tindakan pengguna dan Cloud Processing consent; dikte Android; kirim via RemoteInput hanya setelah konfirmasi (satu-satunya pengecualian: balas otomatis, baris di bawah); mode Getar/Speak/Dering/Senyap tersimpan dan menjalankan aksi ponsel/kacamata; prioritas feed persisten; izin VIBRATE dideklarasikan; Android runtime/build belum diverifikasi |
| Reminder lokal terenkripsi dan alarm | 🟡 | AES-GCM Android Keystore; migrasi plaintext dilakukan tanpa menimpa blob yang gagal didekripsi; PendingIntent hanya membawa ID opaque; pengulangan sekali/harian/mingguan/bulanan; kegagalan AlarmManager ditampilkan; kalkulasi jadwal diuji 5 kasus JVM; perlu tes Keystore/AlarmManager perangkat |
| Layar manajemen proyek/rapat/laporan di aplikasi | 🟡 | Tab Enterprise mengonsumsi API server dengan permission gate; belum dikompilasi atau diuji terhadap tenant nyata di audit ini |
| Push FCM | 🔴 | Inbox saat ini masih polling; tidak diganti dengan notifikasi palsu |
| Pendamping (rencana v2), penjelasan lengkap di [ASSISTANT_FEATURES.md](ASSISTANT_FEATURES.md): | | |
| Pemeriksa krisis di ponsel (`CrisisGuard`) + tombol telepon 119 | 🟡 | logika diuji unit (kompiler Kotlin asli); layar Compose belum dikompilasi; pola dan nomor perlu tinjauan |
| Onboarding awal + kunci sidik jari/kunci layar (`BiometricPrompt` sistem) | 🟡 | tidak ada data biometrik yang dilihat aplikasi; belum dijalankan di perangkat |
| Kalibrasi suara (nada dan tempo) dan profil suara terenkripsi (2 angka) | 🟡 | analisis diuji unit dengan sinyal sintetis; belum diuji dengan suara nyata. **Bukan kloning suara** |
| Mic ON/OFF (foreground service `microphone`, VAD di perangkat, STT di server, perintah suara "matikan mic") | 🟡 | tidak menyala sendiri setelah reboot (aturan Android 14+ dan keputusan OFF). Tanpa wake word di perangkat: ucapan apa pun yang lolos VAD dikirim ke STT (kata panggil opsional hanya dikenali setelah transkripsi). VAD diuji unit; layanan belum diuji di perangkat |
| Sapaan setelah lama tidak dipakai (notifikasi teks lokal, AlarmManager tidak tepat) | 🟡 | aturan (jam tenang, batas, jeda setelah krisis) diuji unit; belum diuji di perangkat. Teks saja |
| Pengingat dini (tepat waktu, 1 jam, 3 jam, 1 hari sebelumnya) | 🟡 | kalkulator jadwal diuji unit (10 tes baru); belum disinkronkan ke server |
| Kartu teks bila speaker kacamata tidak tersedia; suara berbeda per pengirim; umur dari tanggal lahir; geser di dashboard | 🟡 | belum dikompilasi/diuji di perangkat |
| Pengenalan wajah (opsional) | 🔴 | belum ada |
| Peniruan suara sebenarnya, wake word di ponsel, sapaan berbentuk suara, deteksi krisis di jalur suara kacamata | 🔴 | belum ada |
| Fitur kritis (1 Desember), penjelasan di [ASSISTANT_FEATURES.md](ASSISTANT_FEATURES.md) dan [LIVE_VISION.md](LIVE_VISION.md): | | |
| Kamera Live: CameraX ±1 sampel/detik → penyaring perubahan adegan → irisan ke server → ingatan jangka pendek di RAM; frame tidak pernah disimpan; pertanyaan baru menghentikan pembuangan | 🟡 | mesin keputusan, penyaring adegan, ingatan, geometri, dan klasifikasi galat diuji unit; `LiveFrameAnalyzer` dan `LiveVisionScreen` (CameraX, Compose) belum dikompilasi; latensi, baterai, suhu, dan mutu jawaban belum diukur. Profil bawaan HEMAT |
| Perintah suara saat Mic ON (musik, volume, balas otomatis, kamera live, jam) + kata panggil opsional dikenali setelah transkripsi | 🟡 | pengenal, `TurnPlanner`, `VoiceCommandExecutor`, `WakeWord` diuji unit; layar Asisten dan `AndroidCommandHost` belum diuji di perangkat. Pengenal sengaja ketat |
| Musik: diputar oleh aplikasi musik pengguna (sesi media atau pencarian) atau halaman hasil pencarian dibuka; tidak mengambil audio dari situs | 🟡 | `MusicPlanner` diuji unit; `playFromSearch` dan batas Android 10+ untuk membuka layar dari latar belakang belum diuji. Tidak ada pemutar sendiri |
| Balas otomatis WhatsApp: layar mati, kontak pilihan, penanda "balasan otomatis", batas jeda/jam/hari, pencegah loop, filter uang/kode, krisis → teks tetap + peringatan pemilik; menolak menyala bila notifikasi diblokir | 🟡 | kebijakan, mesin, antrean, runner, parser, wire, dan teks diuji unit (uji mutasi: semua mutasi tertangkap); notifikasi WhatsApp nyata, `RemoteInput`, Doze, dan kebijakan WhatsApp/Play belum |
| Teks bantuan krisis untuk kontak (pihak ketiga) | 🔴 | ditulis, belum ditinjau praktisi kesehatan jiwa; wajib sebelum dipakai nyata |
| Kamera Live di latar belakang atau lewat kamera kacamata; balas otomatis untuk aplikasi selain WhatsApp | 🔴 | belum ada |

**Verifikasi Kotlin per 10 Desember 2026:** di lingkungan pengembangan, **380 tes unit JVM** (36 berkas tes; logika murni, termasuk
`GlassesProtocolTest` asli yang tidak diubah) lulus dengan kompiler Kotlin 2.1.0 resmi; 95 berkas non-UI (seluruh pohon non-UI kecuali `MainActivity`, `data/reengage`, dan `ReEngagementReceiver`) terkompilasi
terhadap `android.jar` 36 dengan stub `androidx`; `tools/check_kotlin.py` melaporkan 0 masalah; dan pemeriksa silang UI (setiap anggota yang dipanggil layar ada, setiap
`Screen` punya cabang `when`) bersih. Uji mutasi pada kebijakan, mesin, teks, runner, wire, parser, dan antrean balas otomatis: 61 mutasi
disuntikkan dan semuanya tertangkap tes (dua yang lolos di awal, batas jeda krisis dan kebocoran teks ke log, sudah ditutup dengan tes baru).
**Belum dijalankan**: kompilasi Compose, CameraX, dan Gradle (`LiveFrameAnalyzer`, `LiveVisionScreen`, `AssistantScreen`, `MainActivity`), lint,
dan seluruh perilaku di perangkat.

**Verifikasi Kotlin per 13 November 2026:** di lingkungan pengembangan, 76 tes unit JVM (logika murni, termasuk `GlassesProtocolTest` asli yang tidak
diubah) lulus dengan kompiler Kotlin 2.1.21 resmi, dan 59 berkas non-UI terkompilasi terhadap `android.jar` 36 dengan stub `androidx`.
Layar Compose (`ui/`, `MainActivity.kt`), Gradle, lint, dan seluruh perilaku di perangkat **belum** dijalankan; hanya diperiksa lewat
`tools/check_kotlin.py` dan pembacaan kode.

**Tentang 🟡 Android:** Build Android penuh (Gradle, Compose, lint) belum dijalankan karena Android SDK/Gradle tidak tersedia di lingkungan audit dan pengembangan; hanya sebagian kode yang dikompilasi di sana (lihat verifikasi per 13 November di atas). Pre-check struktur Kotlin berhasil, tetapi itu bukan kompilasi Kotlin. Workflow CI disiapkan, tetapi status eksekusi CI jarak jauh tidak tersedia di arsip. Jalankan `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` dan perbaiki semua kegagalan sebelum rilis.

## Firmware (`firmware/`)

**Status audit 5 November 2026:** tes host inti protokol benar-benar dijalankan pada audit ini: 539 pemeriksaan, 0 gagal dengan AddressSanitizer + UndefinedBehaviorSanitizer; tes berkas terbangkitkan 2/2 lulus. Build firmware target ESP32-S3 belum dijalankan karena PlatformIO tidak tersedia di lingkungan audit.

| Fitur | Status | Catatan |
|---|---|---|
| Inti protokol: CRC32, HMAC-SHA256, IMA ADPCM, frame, autentikasi, penguncian, kurva baterai | ✅ | 539 pemeriksaan, ASan+UBSan, vektor dari implementasi referensi independen |
| Driver: kamera OV2640, mikrofon PDM, speaker I2S, GATT BLE, NVS, deep sleep, tombol, LED, ADC baterai | 🟡 | diperiksa sintaksnya terhadap header SDK tiruan; **belum dikompilasi dengan toolchain ESP32 dan belum dijalankan pada perangkat** |
| Konsol diagnostik (`info`, `cam`, `mic`, `spk`, `led`, `batt`, `pair`, `unpair`) | 🟡 | prosedur bring-up di HARDWARE.md |
| LED kamera sebelum sensor, saklar privasi | 🟡 | desain daya terikat-LED butuh keputusan PCB |
| OTA update | 🔴 | |
| Wake word / selalu mendengarkan | 🔴 | hanya push-to-talk |
| Output visual (display) | 🔴 | audio saja |
| Flash/NVS encryption, secure boot | 🔴 | langkah pengerasan produksi, bukan kode |

## Hardware

| | Status |
|---|---|
| Desain acuan A (XIAO ESP32S3 Sense + MAX98357A) | 🟡 tertulis dari datasheet/pinout; **belum dirakit/diuji** |
| Pengukuran daya, panas, bobot, ergonomi | 🔴 |

## Hukum dan publikasi

| | Status |
|---|---|
| Kebijakan Privasi, Ketentuan Layanan | 🟡 disusun dari perilaku kode; **perlu tinjauan hukum** dan pengisian kontak/penyedia model operator |
| Kebijakan WhatsApp dan Google Play untuk balas otomatis dan akses notifikasi | 🔴 belum ditinjau; risiko dicatat di [PLAY_STORE.md](PLAY_STORE.md) dan di layar persetujuan balas otomatis |
| Pemetaan Data Safety & izin Google Play | 🟡 [PLAY_STORE.md](PLAY_STORE.md); verifikasi terhadap kebijakan Play terkini |
| Lisensi kode | 🔴 belum dipilih (keputusan pemilik) |
| Audit keamanan independen | 🔴 |
