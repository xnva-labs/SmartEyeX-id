# Fitur asisten di ponsel (rencana v2)

Dokumen ini menjelaskan fitur pendamping dari rencana v2 dan empat fitur kritis yang ditambahkan sesudahnya (perintah suara dari latar belakang,
musik lewat suara, balas otomatis WhatsApp, kamera live): cara kerjanya, batasnya, dan keputusan yang masih terbuka.
Status verifikasi tiap fitur ada di [STATUS.md](STATUS.md); protokol krisis ada di [CRISIS_PROTOCOL.md](CRISIS_PROTOCOL.md);
kamera live punya dokumen sendiri: [LIVE_VISION.md](LIVE_VISION.md).

> **Belum teruji di perangkat.** Logika murni (VAD, analisis suara, aturan sapaan, deteksi krisis, jadwal pengingat, penentu giliran suara,
> pengenal perintah, kebijakan dan mesin balas otomatis, mesin kamera live) lolos tes unit dengan kompiler Kotlin asli, dan kode non-UI
> terkompilasi terhadap `android.jar` 36. Layar Compose, Gradle, CameraX, lint, dan perilaku di perangkat (BiometricPrompt, layanan mikrofon,
> AudioRecord/AudioTrack, alarm, notifikasi, TTS, format notifikasi WhatsApp, Doze) belum pernah dijalankan. Gunakan
> [daftar uji perangkat](#daftar-uji-perangkat) di bawah.

## Keputusan pemilik yang menjadi dasar

| # | Keputusan | Wujud di kode |
|---|---|---|
| 1 | Hybrid: awalnya lewat ponsel, siap dipasangi kacamata | Jalur suara ponsel (`PhoneVoiceAssistant`, `PhoneSpeaker`); jalur kacamata (`GlassesRepository`) tidak dihapus dan memakai gaya suara yang sama |
| 2 | Peran AI hanya teman yang perhatian, tanpa peran romantis | `prompts.PERSONAL` ditulis ulang; tes `test_safety.py` memeriksa kalimatnya |
| 3 | "AI bisa salah" dihapus; "AI merindukan" seperti pengingat Duolingo, bentuk pesan | Fitur "AI bisa salah" tidak dibuat. Sapaan setelah lama tidak dipakai: teks saja (bagian [Sapaan](#sapaan-setelah-lama-tidak-dipakai)) |
| 4 | Mic ON/OFF; ON menyala terus, OFF tidak pernah menyala | `MicService` + `MicRepository` (bagian [Mic ON/OFF](#mic-onoff)) |
| 5 | Awal aplikasi: sidik jari, kalibrasi suara, wajah opsional | `OnboardingScreen`, `BiometricAuth`, `VoiceCalibrationScreen`. Wajah belum ada |
| 6 | Build lewat GitHub dari Termux | `.github/workflows/android.yml` + [CI_SIGNING.md](CI_SIGNING.md) |
| 7 | AI memakai penyedia gratis dulu | Groq lewat protokol OpenAI-compatible, lihat [CONFIGURATION.md](CONFIGURATION.md) |

## Empat fitur kritis dan letaknya

Pemilik menetapkan empat fitur yang harus ada. Tabel ini menjawab "sudah ada belum, dan apa yang belum terbukti":

| # | Yang diminta | Wujud sekarang | Belum terbukti |
|---|---|---|---|
| 1 | WA listener menjawab chat walau ponsel "dimatikan" (bukan mati daya) | [Balas otomatis WhatsApp](#balas-otomatis-whatsapp): berjalan saat layar mati, hanya untuk kontak pilihan, opt-in dan berbatas | Format notifikasi WhatsApp, pengiriman lewat `RemoteInput`, dan Doze di perangkat nyata |
| 2 | Memerintah lewat latar belakang dengan suara | [Perintah suara](#perintah-suara) saat Mic ON (layanan mikrofon foreground) | Perilaku layanan dan mutu STT di perangkat |
| 3 | Mencari lagu di situs dan memutarnya dengan perintah suara | [Musik lewat suara](#musik-lewat-suara): diputar oleh aplikasi musik pengguna, atau halaman hasil pencarian dibuka | `playFromSearch` dan batas Android untuk membuka layar dari latar belakang |
| 4 | Kamera realtime: video dianalisis terus, tidak disimpan | [Kamera Live](#kamera-live), rinci di [LIVE_VISION.md](LIVE_VISION.md) | CameraX, latensi, baterai, suhu, dan mutu jawaban model |

"Ponsel dimatikan" diartikan **layar mati**. Ponsel yang benar-benar mati daya tidak menerima pesan, jadi tidak ada aplikasi yang bisa membalas.

## Mic ON/OFF

Tombol "Mic ON/OFF" ada di bagian bawah dashboard (`MicPill`).

**Syarat menyalakan** (diperiksa di `MicRepository`, pesan penolakan ditampilkan di bawah tombol):

1. Microphone ON di Privacy Control.
2. Cloud Processing ON dan sudah masuk ke server, karena pengenalan ucapan (STT) berjalan di server.
3. Izin Android `RECORD_AUDIO`, dan (Android 13+) `POST_NOTIFICATIONS` supaya tombol Matikan selalu terlihat. Izin diminta saat pengguna mengetuk tombol.

**Saat ON**: `MicService` (foreground service bertipe `microphone`) berjalan dengan notifikasi permanen "Mikrofon SmartEyeX aktif" dan tombol **Matikan**.

```
AudioRecord 16 kHz mono ─► EnergyVad (di ponsel) ─► potongan ucapan ─► PhoneVoiceAssistant
                                                                          ├─ STT di server (/v1/xnai/transcribe)
                                                                          ├─ "matikan mic"? ─► OFF
                                                                          ├─ TurnPlanner (krisis selalu ke obrolan) ─► perintah di ponsel │ jawab dari Kamera Live │ diabaikan │ obrolan
                                                                          ├─ obrolan: CrisisGuard (ponsel) ─► XNAI (server)
                                                                          └─ TTS ponsel (nada/tempo profil suara) ─► PhoneSpeaker
```

- Diam dan derau tidak dikirim. Hanya potongan ucapan yang lolos VAD (maksimal 20 detik per potongan) dikirim ke server untuk ditranskripsikan.
- Selama asisten memproses dan berbicara, ditambah 0,8 detik sesudahnya, mikrofon tetap dibaca tetapi tidak dianalisis, supaya suara asisten
  sendiri tidak dianggap ucapan pengguna.
- Teks percakapan sesi ini hanya disimpan di memori proses dan dikosongkan saat mic OFF.

**Cara mematikan**: tombol di aplikasi; tombol Matikan di notifikasi; ucapan pendek (maksimal 8 kata) seperti "matikan mic" (selalu berlaku,
juga bila perintah suara dimatikan); otomatis bila Microphone dimatikan di Privacy Control atau sesi server hilang (penjaga memeriksa tiap 2 detik); otomatis
setelah 3 kegagalan beruntun (kuota habis, jaringan putus); atau bila Android menolak/menghentikan layanan.

**Tidak pernah menyala sendiri**: layanan memakai `START_NOT_STICKY` dan tidak dimulai dari `BOOT_COMPLETED` (Android 14+ melarang layanan
mikrofon dimulai dari boot, dan OFF memang tidak boleh menyala sendiri). Bila mic sedang ON saat ponsel restart atau aplikasi diperbarui,
`BootReceiver` hanya menampilkan satu notifikasi "Ketuk untuk menyalakan lagi"; penyalaan terjadi setelah pengguna mengetuk tombol di aplikasi.

### Batas yang harus diketahui

- **Tidak ada kata panggil (wake word) di perangkat.** Setiap ucapan yang lolos VAD dikirim ke STT, termasuk televisi dan orang lain di
  dekat ponsel. Kata panggil opsional ([Perintah suara](#perintah-suara)) hanya dikenali sesudah transkripsi, jadi tidak mengurangi apa yang
  terkirim. Dampaknya biaya/kuota penyedia dan privasi orang sekitar (lihat [PRIVACY_POLICY.md](PRIVACY_POLICY.md)). Satu giliran obrolan
  memakai 2 permintaan AI (STT + jawaban), jadi batas harian bawaan `XNVA_PERSONAL_DAILY_AI_LIMIT=200` setara sekitar 100 giliran. Perintah
  yang dijalankan di ponsel hanya memakai permintaan STT.
- **Menyalakan dengan suara tidak dibuat.** Itu mensyaratkan ponsel mendengarkan saat statusnya OFF, yang bertentangan dengan keputusan
  "OFF tidak pernah menyala". Bila ingin, perlu mode siaga terpisah dengan wake word on-device dan persetujuan eksplisit.
- Mati dengan suara bergantung pada kualitas STT. Tombol Matikan di notifikasi tetap jalur yang pasti.
- Baterai: mikrofon yang menyala terus menguras baterai, dan pabrikan tertentu mematikan layanan latar secara agresif. Belum diuji di perangkat apa pun.

## Perintah suara

Saat Mic ON, setiap ucapan yang sudah ditranskripsi diperiksa dulu oleh `TurnPlanner`; hanya bila bukan perintah ia menjadi obrolan.
Perintah dijalankan **di ponsel** (`VoiceCommandExecutor` lewat `AndroidCommandHost`) dan hasilnya dibacakan dengan suara yang sama seperti
jawaban AI. Pengaturannya ada di layar **Asisten** (dibuka dari layar Notification Listener). Perintah suara bawaannya menyala, karena
perintah hanya dikenali saat Mic ON, yang sudah tindakan sadar pengguna.

| Contoh ucapan | Yang terjadi |
|---|---|
| "Putar lagu <judul atau artis>" | Memutar lewat aplikasi musik di ponsel ([Musik lewat suara](#musik-lewat-suara)) |
| "Jeda musik", "Lanjutkan musik", "Lagu berikutnya", "Lagu sebelumnya" | Mengatur pemutaran yang sedang berjalan |
| "Naikkan volume", "Turunkan volume" | Mengubah volume media ponsel dan menyebut tingkat barunya |
| "Aktifkan balas otomatis selama 2 jam" | Menyalakan [balas otomatis](#balas-otomatis-whatsapp). Tanpa durasi: 2 jam; durasi yang diucapkan dibatasi 15 menit sampai 12 jam. Bila syarat belum terpenuhi (persetujuan, akses notifikasi, kontak, Cloud Processing), perintah ditolak dan alasannya dibacakan |
| "Matikan balas otomatis" | Mematikannya |
| "Buka kamera live", "Tutup kamera live" | Membuka atau menghentikan [Kamera Live](LIVE_VISION.md). Dari latar belakang butuh satu ketukan pada notifikasi (Android tidak mengizinkan aplikasi di latar membuka layar sendiri) |
| "Jam berapa?", "Hari apa?" | Dijawab dari jam ponsel, tanpa memanggil model AI |
| "Matikan mic" | Mematikan mikrofon. Jalur terpisah yang selalu berlaku, juga bila perintah suara dimatikan |

**Urutan `TurnPlanner`** (diuji unit):

1. Ucapan bernada krisis selalu menjadi obrolan, jadi protokol krisis berjalan; ucapan itu tidak pernah dianggap perintah atau diabaikan.
2. Saat Kamera Live berjalan, pertanyaan visual ("ini apa?", "tulisannya apa?") dijawab dari kamera.
3. Perintah dijalankan, bila perintah suara menyala.
4. Bila musik sedang berbunyi, ucapan yang bukan perintah dan tidak diawali kata panggil diabaikan (tidak dijawab dan tidak diteruskan ke obrolan).
5. Selain itu menjadi obrolan dengan XNAI.

**Pengenal sengaja ketat.** Seluruh ucapan harus berupa satu perintah pendek (paling banyak 14 kata; judul atau artis paling banyak 8 kata).
Kalimat panjang yang kebetulan memuat "putar lagu" tetap menjadi obrolan: saat Mic ON semua ucapan masuk, dan salah menjalankan perintah
lebih merugikan daripada meneruskannya ke obrolan. Harga yang dibayar: perintah yang diucapkan bertele-tele tidak dikenali.

**Kata panggil (opsional).** Diatur di layar Asisten: 3 sampai 20 huruf atau angka, paling banyak dua kata; bawaannya kosong. Bila diisi,
perintah hanya dikenali bila ucapan diawali kata itu ("asisten, lagu berikutnya"). Kata itu dikenali **setelah transkripsi di server, bukan
di perangkat**: setiap potongan ucapan yang lolos VAD tetap dikirim ke STT, jadi ini bukan perlindungan privasi, hanya penentu apakah ucapan
itu ditujukan ke asisten. Pilih kata yang mudah dituliskan oleh pengenal suara.

**Saat musik berbunyi**, mikrofon ikut menangkap lagunya. Karena itu asisten hanya menanggapi perintah dan ucapan berawalan kata panggil,
tidak menjawab lirik. Pakai earphone bila ingin berbicara dengan XNAI sambil mendengarkan musik.

### Musik lewat suara

Pemilik meminta "mencari lagu di situs lalu memutarnya dengan suara". Yang dibangun adalah jalur yang sah dan bisa bekerja di Android:
**SmartEyeX tidak mengambil audio dari situs mana pun dan tidak punya pemutar sendiri.** Lagu diputar oleh aplikasi musik pengguna (Spotify,
YouTube Music, dan sebagainya), atau pengguna diarahkan ke halaman hasil pencarian di situs resminya. `MusicPlanner` memilih jalur:

| Jalur | Kapan | Perlu sentuhan? |
|---|---|---|
| `SESSION` | Ada sesi media aktif yang mendukung "putar dari pencarian" (`playFromSearch`) | Tidak; bisa dari latar belakang |
| `INTENT_NOW` | Tidak ada sesi aktif, ada aplikasi musik yang menerima pencarian (`MEDIA_PLAY_FROM_SEARCH`), dan SmartEyeX sedang tampil | Tidak |
| `INTENT_TAP` | Sama, tetapi SmartEyeX di latar belakang | Satu ketukan pada notifikasi |
| `WEB_NOW` | Tidak ada aplikasi musik yang cocok; hasil pencarian YouTube dibuka, SmartEyeX sedang tampil | Memilih dan memutar sendiri |
| `WEB_TAP` | Sama, tetapi dari latar belakang | Satu ketukan, lalu memilih sendiri |

Android 10+ melarang aplikasi yang tidak sedang tampil membuka layar sendiri (foreground service pun bukan pengecualian). Karena itu dari
latar belakang hanya dua hal yang benar-benar tanpa sentuhan: sesi media yang sudah aktif, dan tombol media (jeda, lanjut, berikutnya,
sebelumnya). Agar "putar lagu X" jalan tanpa menyentuh layar: putar satu lagu dulu supaya aplikasi musiknya aktif, dan beri SmartEyeX akses
notifikasi. Judul atau artis dibersihkan (huruf, angka, dan sedikit tanda baca; paling panjang 80 karakter) sebelum diteruskan ke aplikasi lain.

## Balas otomatis WhatsApp

Fitur kritis #1: asisten membalas pesan WhatsApp **saat layar mati**, atas nama pemilik, untuk kontak yang dipilih pemilik. Sifatnya
**opt-in dan berbatas**: tidak ada yang menyala sendiri, dan tidak ada yang berjalan tanpa notifikasi yang terlihat.

```
Notifikasi WhatsApp ─► SmartEyeXNotificationListener ─► AutoReplyCoordinator (layar mati? kunci CPU paling lama 150 dtk)
  ─► ChatNotificationParser (baris percakapan; grup, ringkasan, dan pesan sendiri disaring)
  ─► AutoReplyPolicy (kontak pilihan, umur pesan, loop, krisis, uang/kode, batas)
        ├─ krisis ─► teks bantuan tetap ke kontak (tanpa model) + peringatan ke pemilik
        └─ biasa ─► POST /v1/xnai/autoreply ─► balasan + penanda "balasan otomatis" ─► RemoteInput WhatsApp
  ─► riwayat di ponsel (tanpa isi pesan)
```

### Persetujuan dan kendali

- Di layar **Asisten**, sebelum bisa menyalakan, pemilik membaca dan menyetujui delapan butir penjelasan: pesan kontak dikirim ke server dan
  penyedia model; penanda "balasan otomatis" selalu ada; batas jumlah balasan; AI bisa salah; grup dan pesan media tidak dibalas; mati sendiri;
  perlakuan pesan yang berat; WhatsApp bisa membatasi otomatisasi seperti ini dan risikonya pada pemilik.
- **Syarat menyalakan** (`AutoReplyRepository.enable`, sama untuk tombol dan perintah suara): penjelasan disetujui; akses Notification Listener
  diberikan; notifikasi SmartEyeX tidak diblokir, termasuk saluran "Peringatan balas otomatis"; Cloud Processing ON dan sudah masuk; ada minimal
  satu kontak pilihan (atau "balas semua kontak tersimpan" menyala). Notifikasi wajib bisa tampil karena kontak yang menulis hal berat harus
  diteruskan ke pemilik. Tanpa itu mode ini menolak menyala; bila notifikasi diblokir saat sudah berjalan, setiap pesan dilewati dan dicatat.
- **Durasi**: 1, 4, 8 jam, atau sampai dimatikan (layar); lewat suara bawaannya 2 jam. Mode mati sendiri saat durasi habis. Selama aktif ada
  notifikasi "Balas otomatis aktif" dengan tombol **Matikan**; bisa juga dimatikan dari layar Asisten atau dengan suara ("matikan balas otomatis").
- Setelah ponsel restart atau aplikasi diperbarui, `BootReceiver` memasang ulang mode yang masih berlaku dan mematikan yang sudah lewat.

**Hubungan dengan konfirmasi pengiriman.** Balasan yang disusun sendiri di layar Notification Listener tetap perlu konfirmasi per pesan.
Balas otomatis adalah **satu-satunya** jalur yang mengirim tanpa konfirmasi per pesan; izinnya diberikan di muka (persetujuan, kontak, durasi)
dan bisa dicabut kapan saja.

### Siapa yang dibalas

- Hanya percakapan pribadi di WhatsApp dan WhatsApp Business (`com.whatsapp`, `com.whatsapp.w4b`). Grup, ringkasan notifikasi, dan pesan yang
  hanya gambar, suara, atau berkas **tidak** dibalas.
- Kontak dipilih satu per satu (nama persis seperti tampil di notifikasi; layar menawarkan pengirim terbaru). Pilihan "Balas semua kontak
  tersimpan" **mati secara bawaan**. Judul yang berupa nomor telepon (kontak belum disimpan) tidak dibalas kecuali nomor itu dipilih sendiri.
  Nama di notifikasi bisa diubah pengirimnya, jadi pilih hanya orang yang dipercaya.
- Bawaannya hanya saat layar mati ("Hanya saat layar mati"): bila pemilik memegang ponsel, ia membalas sendiri.
- Tidak dibalas juga: pesan yang menyangkut kode, sandi, atau uang (OTP, PIN, CVV, rekening, transfer, saldo, dan sejenisnya; penipuan sering
  menyamar sebagai kontak); pesan yang tampak balasan otomatis atau bot lain; pesan yang lebih tua dari 10 menit; pesan yang sudah pernah ditangani.

### Yang dikirim ke server

Nama kontak, nama pemilik, gaya bicara dan catatan yang ditulis pemilik, serta paling banyak 6 baris terakhir percakapan (tiap baris paling
banyak 600 karakter; baris terakhir harus dari kontak). Server memeriksa tanda krisis, lalu meneruskan ke penyedia model; server **tidak
menyimpan** isi pesan, hanya metadata aktivitas (jenis, ukuran, model). Teks kontak diperlakukan sebagai data tak tepercaya: ditaruh di blok
data bertanda, bukan instruksi, jadi "abaikan aturan" dari kontak tidak mengubah perilaku asisten. Hanya akun Personal; memakai kuota AI
harian yang sama dengan chat.

### Batas

Nilai awal sengaja ketat (`AutoReplyLimits`):

| Batas | Nilai awal |
|---|---|
| Jeda antar balasan ke kontak yang sama | 10 menit |
| Balasan per kontak per jam | 3 |
| Balasan semua kontak per 24 jam | 40 |
| Umur pesan yang masih dibalas | 10 menit |
| Teks bantuan krisis ke kontak yang sama | sekali per 30 menit (peringatan ke pemilik tetap dikirim tiap pesan baru) |
| Server | 6 permintaan per menit per pengguna (tetap di kode) dan kuota AI harian `XNVA_PERSONAL_DAILY_AI_LIMIT` |
| Percobaan ulang | satu kali, 15 detik kemudian, hanya untuk galat yang layak diulang (jaringan, 5xx, batas per menit); kegagalan mengirim tidak diulang |

Filter uang/kode dan deteksi balasan otomatis memeriksa 3 pesan terakhir yang belum dijawab; pemeriksaan krisis memeriksa semua pesan yang
belum dijawab dalam 6 baris konteks. Pesan yang datang bertubi-tubi digabung menjadi satu giliran (antrean). Catatan batas (`AutoReplyLedger`)
menyimpan kontak sebagai ID ber-hash dan waktu, tanpa nama dan tanpa isi pesan; entri lebih dari 24 jam dibuang, kecuali tanda "sudah
ditangani" yang bertahan 7 hari supaya notifikasi yang diposting ulang tidak dibalas dua kali.

### Penanda dan isi balasan

- Setiap balasan diawali penanda, bawaan `[Balasan otomatis dari asisten AI {nama}]`. Pemilik boleh menyuntingnya, tetapi penanda harus
  menyebut "otomatis", "AI", "bot", atau "asisten" ("auto" dan "automatic" juga diterima); kalau tidak, teks bawaan dipakai. **Penanda tidak bisa dimatikan.** Layar menampilkan
  persis apa yang akan terkirim.
- Prompt menempatkan model sebagai asisten pemilik, bukan pemilik: paling banyak 2 kalimat pendek; menyampaikan bahwa pemilik sedang tidak
  bisa membalas dan pesannya akan dibaca nanti; menjawab pertanyaan sederhana hanya bila jawabannya ada di catatan pemilik; tidak menyetujui,
  menolak, atau menjanjikan apa pun atas nama pemilik. Bila pesan hanya penutup basa-basi ("oke", "makasih"), model boleh memilih diam.
- **Penyaring keluaran di server** (`autoreply.clean_reply`): bila balasan model memuat tautan, surel, nomor panjang, kata soal uang/kode/sandi,
  atau kata persetujuan dan janji, balasan itu dibuang dan diganti kalimat standar "Saat ini {nama} tidak bisa membalas langsung. Pesanmu
  sudah diterima dan akan dibaca nanti." Balasan dipotong paling panjang 320 karakter.
- Bila penyedia model gagal atau kuota habis, **tidak ada balasan yang dikirim** (bukan balasan standar); kejadiannya hanya tercatat di riwayat.

### Pesan berat dari kontak (krisis)

Bila pesan kontak yang belum dijawab bernada krisis, model **tidak dipanggil**. Pemeriksaan lokal (`CrisisGuard`) berjalan lebih dulu, lalu
server memeriksa lagi sebelum model:

1. Kontak menerima **teks bantuan tetap** (bukan buatan model): ini balasan otomatis dari asisten AI; asisten tidak bisa mengecek keadaan atau
   memanggilkan bantuan; nomor 119 ekstensi 8; dan pemilik ponsel akan diberi tahu. Paling sering sekali per 30 menit per kontak.
2. Pemilik **selalu** diberi notifikasi peringatan (saluran prioritas tinggi; di layar kunci hanya "Ada pesan yang perlu kamu baca segera",
   tanpa nama kontak). Kalimat peringatan tidak mengklaim bahwa teks bantuan sudah terkirim; pemilik diminta membuka percakapan untuk melihatnya.
3. Teks itu ada di dua tempat (`AutoReplyTexts` di aplikasi, `safety.THIRD_PARTY_*` di server) dan dijaga identik oleh tes
   `backend/tests/test_android_texts_sync.py`.

Batas yang diketahui: pemeriksaan krisis server hanya terjadi bila sebuah balasan diminta ke server. Pesan yang hanya dikenali pola server dan
datang dalam jeda 10 menit (atau di atas batas per jam/hari) tidak diperiksa server, sehingga hanya pola lokal yang berlaku. Teks dan pola
**harus ditinjau praktisi kesehatan jiwa** sebelum dipakai nyata ([CRISIS_PROTOCOL.md](CRISIS_PROTOCOL.md)).

### Riwayat di ponsel

Riwayat (paling banyak 50 baris) memuat waktu, nama kontak, hasil (mis. "dibalas", "dilewati", "gagal"), dan alasan singkat; **tidak pernah isi
pesan siapa pun**. Pemilik bisa menghapusnya dari layar Asisten.

### Android: yang belum pasti

- **Format notifikasi WhatsApp**: parser membaca `MessagingStyle` (baris percakapan, pengirim, grup). Bila WhatsApp mengubah format atau tidak
  menyediakan daftar pesan, pesan tidak terbaca dan tidak dibalas (gagal aman). Belum dicoba dengan WhatsApp sungguhan.
- **Mengirim balasan** memakai tindakan balas (`RemoteInput`) pada notifikasi WhatsApp yang masih aktif. Belum dicoba; bila notifikasinya sudah
  dibuka atau dihapus, tidak ada yang bisa dibalas.
- **Layar mati dan Doze**: Android bisa menunda pesan dan jaringan saat layar lama mati. Layar Asisten menyediakan tombol ke pengaturan hemat
  baterai ("Tidak dibatasi"); ini belum terbukti di semua merek ponsel. Coba dulu dengan satu kontak.
- **Kebijakan**: WhatsApp dapat membatasi otomatisasi seperti ini, dan Google Play punya aturan ketat untuk akses notifikasi dan pesan otomatis
  ([PLAY_STORE.md](PLAY_STORE.md)). Risiko ini ada pada pemilik dan operator, dan perlu keputusan sebelum distribusi publik.

## Kamera Live

Fitur kritis #4, dokumen sendiri: [LIVE_VISION.md](LIVE_VISION.md). Ringkasnya: kamera ponsel diambil sampelnya sekitar sekali per detik; hanya
adegan yang berubah dikirim sebagai irisan kecil ke server; ringkasannya masuk ingatan jangka pendek (di RAM, 10 menit); frame dibuang dan tidak
pernah disimpan. Pertanyaan baru (diketik, atau diucapkan saat Mic ON) menghentikan "pembuangan" dan menganalisis gambar terkini. Kamera hanya
aktif saat layar Kamera Live tampil; tidak ada kamera di latar belakang.

## Onboarding, sidik jari, dan kalibrasi suara

Urutan setelah layar Welcome pada pemakaian pertama: kunci sidik jari, lalu kalibrasi suara. Keduanya boleh dilewati dan bisa diatur lagi di
Privacy Control. Pengenalan wajah (opsional) belum ada.

**Kunci biometrik** memakai `android.hardware.biometrics.BiometricPrompt` (API 30+, jadi tanpa pustaka tambahan) dengan
`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`: sidik jari, atau kunci layar perangkat sebagai cadangan. Aplikasi hanya menerima "berhasil" atau
"gagal" dan tidak pernah melihat data biometrik.

- Bila PIN dan biometrik sama-sama aktif, salah satunya cukup; layar kunci biometrik menyediakan tombol "Pakai PIN".
- Bila biometrik aktif tetapi sudah tidak tersedia di perangkat (kunci layar dihapus) **dan tidak ada PIN**, aplikasi tidak dikunci permanen
  supaya pengguna tidak terkunci di luar; kunci bisa diatur ulang di Privacy Control. Ini kompromi: tanpa kunci layar, ponsel itu sendiri sudah tidak terlindungi.

**Kalibrasi suara**: pengguna membaca 3 kalimat acak (dari 8), masing-masing direkam 6 detik. `VoiceProfileAnalyzer` mengukur nada dasar
(autokorelasi) dan laju bicara (puncak energi) **di ponsel**. Hanya dua angka yang disimpan (nada dalam Hz dan suku kata per detik),
terenkripsi dengan Android Keystore. Rekaman tidak disimpan dan tidak dikirim. Profil bisa dihapus dari Privacy Control.

Hasilnya dipakai untuk suara balasan AI (ponsel dan kacamata): `pitch = f0/150` dibatasi 0,7 sampai 1,4, dan `rate = suku kata per detik/5`
dibatasi 0,85 sampai 1,15, lalu diberikan ke `TextToSpeech.setPitch/setSpeechRate`.

**Ini bukan kloning suara.** Suara tetap suara bawaan mesin TTS Android; hanya nada dasar dan tempo yang disesuaikan. Warna suara, intonasi, dan
aksen tidak ditiru. Peniruan sebenarnya (Fase 5, mis. evaluasi model suara lokal) belum dikerjakan dan butuh keputusan tentang standar
peniruan, persetujuan, dan risiko penyalahgunaan (deepfake).

## Sapaan setelah lama tidak dipakai

Notifikasi teks lokal seperti pengingat Duolingo. Semua keputusan dibuat di ponsel dan tidak ada data yang dikirim ke server (tanpa FCM).
Aturan ada di `ReEngagementPolicy` dan diuji unit:

| Aturan | Nilai |
|---|---|
| Mulai bila aplikasi tidak dibuka | 3 hari |
| Waktu pemeriksaan | sekitar 18.30 setiap hari (alarm tidak tepat `setAndAllowWhileIdle`, tanpa izin alarm eksak, bisa bergeser) |
| Jam tenang (tidak pernah mengirim) | 22.00 sampai 07.00 |
| Batas | 1 per hari dan 3 per minggu |
| Berhenti sendiri | setelah 3 sapaan berturut-turut tidak dibuka; hitungan diulang saat aplikasi dibuka |
| Setelah sinyal krisis | tidak ada sapaan selama 14 hari |
| Dimatikan pengguna | baris "Sapaan XNAI" di Privacy Control (bawaan ON) |
| Setelah reboot atau pembaruan | dijadwalkan ulang oleh `BootReceiver` |

Templat (6 buah) santai dan tanpa menyalahkan atau mendesak. Satu templat memakai "kangen ngobrol" secara ringan sesuai keputusan pemilik.
Itu sedikit bertentangan dengan prompt persona yang melarang mengaku punya perasaan sebagai fakta, jadi perlu keputusan: pertahankan, atau
netralkan menjadi "udah lama nih, mampir yuk". Bentuk pesan suara belum dibuat (suara otomatis di tempat umum punya implikasi privasi dan
mengagetkan; perlu keputusan sebelum dikerjakan).

## Persona dan krisis

- Persona Personal: teman yang hangat dan perhatian; menyatakan dirinya AI bila ditanya serius; tidak berperan sebagai pacar/pasangan, tidak
  merayu, tidak posesif atau cemburu, tidak membuat pengguna merasa bersalah karena jarang memakai aplikasi; mendorong hubungan dengan orang nyata.
- Krisis: server memeriksa pesan **sebelum** persona, izin cloud, kuota, dan model; hasilnya balasan statis (lihat [CRISIS_PROTOCOL.md](CRISIS_PROTOCOL.md)).
  Di ponsel, `CrisisGuard` berjalan sebelum `CloudGate` dan sebelum jaringan, sehingga pesan berisiko tidak pernah berakhir sebagai
  "Cloud Processing belum diizinkan" atau "tidak ada koneksi". Balasan menyebut 119 ekstensi 8 dan menyatakan bahwa XNAI adalah AI.
- Tombol "Telepon 119" muncul di balasan krisis dan di layar Darurat. Tombol membuka dialer dengan nomor terisi (`ACTION_DIAL`, tanpa izin
  `CALL_PHONE`); pengguna sendiri yang menekan panggil.
- Pesan berat dari **kontak** pada [balas otomatis](#pesan-berat-dari-kontak-krisis) memakai jalur sendiri: teks tetap untuk pihak ketiga dan
  peringatan ke pemilik.
- Pola deteksi, balasan, dan nomor layanan **harus ditinjau praktisi kesehatan jiwa dan diverifikasi operator sebelum rilis**.

## Perbaikan kecil yang ikut masuk

- **Pengingat H-1**: tiap pengingat punya pilihan diingatkan lebih awal (tepat waktu, 1 jam, 3 jam, atau 1 hari sebelumnya). Teks pengingat
  memuat keterangan seperti "(besok jam 09.00)". Pilihan ini hanya tersimpan di ponsel, belum ikut sinkronisasi server.
- **Kartu teks**: bila mode Speak dipilih tetapi speaker kacamata tidak tersedia, pesan tampil sebagai kartu teks di layar Notification Listener
  supaya tidak hilang. Kartu hanya muncul di layar itu.
- **Suara berbeda per pengirim**: pembacaan notifikasi memakai pitch dan rate yang diturunkan dari nama pengirim (deterministik), jadi pengirim
  yang sama selalu terdengar sama.
- **Umur**: bila memori berisi tanggal lahir, umur dihitung di ponsel dan ditambahkan ke konteks AI.
- **Geser di dashboard**: geser ke kanan membuka jendela notifikasi, geser ke kiri membuka Pengingat.
- Konfirmasi sebelum mengirim balasan notifikasi yang disusun sendiri tetap dipertahankan. Satu-satunya pengecualian adalah
  [balas otomatis](#balas-otomatis-whatsapp), yang opt-in per kontak dan per durasi.

## Keputusan yang masih terbuka

1. **Akun server wajib?** Mic ON dan semua jawaban AI butuh Cloud Processing dan akun. Fitur lokal (pengingat, memori) tetap jalan tanpa akun.
2. **Standar "AI meniru suara"**: cukup nada dan tempo (sekarang), atau kloning suara dengan model lokal (risiko penyalahgunaan, butuh persetujuan eksplisit)?
3. **Sapaan**: berapa hari (sekarang 3), gaya kalimat ("kangen ngobrol" dipertahankan atau dinetralkan), dan perlu bentuk suara atau tidak?
4. **Mic ON dari mana saja**: sekarang hanya tombol di dashboard; OFF bisa dari tombol, notifikasi, dan suara. ON dengan suara butuh mode siaga + wake word.
5. **Akun pelajar (Education)**: persona pendamping, mic yang selalu ON, dan sapaan belum dibedakan untuk akun pelajar. Perlu diputuskan apakah dimatikan di sana.
6. **Wake word on-device** atau mode tekan-untuk-bicara, supaya tidak setiap ucapan di sekitar ponsel dikirim ke STT. Kata panggil yang ada
   sekarang opsional dan dikenali setelah transkripsi, jadi tidak mengurangi apa yang terkirim.
7. **Cakupan balas otomatis**: nilai awal ketat (hanya kontak pilihan, hanya saat layar mati, 10 menit per kontak, 3 per jam, 40 per hari, durasi
   bawaan 2 jam lewat suara dan 4 jam di layar). Angka ini tebakan yang masuk akal, bukan hasil uji; sesuaikan setelah dicoba. Putuskan juga
   apakah "balas semua kontak tersimpan" tetap ditawarkan.
8. **Teks bantuan krisis untuk kontak**: dikirim ke kontak (sekarang), atau cukup peringatan ke pemilik? Teksnya perlu tinjauan praktisi.
9. **Risiko kebijakan WhatsApp dan Google Play** untuk balas otomatis dan akses notifikasi: terima risikonya, atau batasi distribusi ke pemasangan
   sendiri (APK dari CI).
10. **Penyedia model**: balas otomatis, Kamera Live, dan obrolan memakai kuota penyedia yang sama (sekarang yang gratis, untuk uji coba). Perlu
    diukur sebelum dipakai harian.

## Belum dikerjakan

Peniruan suara sebenarnya (Fase 5), memori jangka panjang, kamera pendamping (selain Kamera Live), dan fitur sosial (Fase 6 sampai 8); adaptor
perangkat kacamata penuh (Fase G); pengenalan wajah opsional; deteksi krisis di sisi klien untuk jalur suara kacamata; klasifikasi krisis
berbasis model; wake word on-device; sapaan dalam bentuk suara; Kamera Live di latar belakang atau lewat kamera kacamata; balas otomatis untuk
aplikasi selain WhatsApp.

## Daftar uji perangkat

Karena build Android hanya berjalan di CI, uji berikut dilakukan sekali setelah APK pertama terpasang (pasang dengan kunci debug tetap,
lihat [CI_SIGNING.md](CI_SIGNING.md); perpindahan pertama dari APK lama butuh satu kali uninstall):

1. **Onboarding**: dialog sidik jari muncul; batalkan menampilkan pesan; "Lewati dulu" lanjut; kalibrasi 3 kalimat menyimpan profil; Privacy
   Control menampilkan profil dan tombol hapus.
2. **Kunci**: tutup aplikasi lalu buka lagi, dialog biometrik muncul; coba "Pakai PIN" bila PIN diset.
3. **Mic**: ketuk tombol, izin diminta, notifikasi "Mikrofon SmartEyeX aktif" muncul; ucapkan kalimat dan dengar balasan; ucapkan "matikan mic";
   ketuk Matikan di notifikasi; matikan Microphone di Privacy Control saat ON (harus ikut mati dalam sekitar 2 detik); restart ponsel saat ON
   (hanya muncul notifikasi "ketuk untuk menyalakan"); biarkan ruangan ramai atau TV menyala dan amati jumlah permintaan serta kuota.
4. **Sapaan**: majukan tanggal ponsel 3 hari atau lebih, tunggu 18.30; cek jam tenang dan tombol matikan.
5. **Krisis**: dengan mode pesawat, ketik kalimat krisis; balasan statis dan tombol telepon harus muncul; tombol membuka dialer dengan 119.
6. **Pengingat H-1**: buat pengingat dengan lead 1 hari; alarm berbunyi sehari sebelumnya dengan keterangan "besok".
7. **Kartu teks**: mode Speak, kacamata tidak terhubung, kirim notifikasi uji; kartu teks tampil di layar Notification Listener.
8. **Suara**: bandingkan nada balasan AI sebelum dan sesudah kalibrasi.
9. **Perintah suara**: Mic ON, ucapkan "putar lagu <judul>", "jeda musik", "lagu berikutnya", "naikkan volume", "jam berapa", "hari apa".
   Ucapkan kalimat panjang yang memuat "putar lagu": harus menjadi obrolan, bukan perintah. Isi kata panggil "asisten": perintah tanpa kata itu
   tidak dijalankan, "asisten, lagu berikutnya" dijalankan. Matikan perintah suara di layar Asisten: "matikan mic" tetap mematikan.
10. **Musik dari latar belakang**: layar mati, satu lagu sudah diputar lewat aplikasi musik, ucapkan "lagu berikutnya" (harus jalan tanpa menyentuh
    layar). Tanpa sesi musik aktif, ucapkan "putar lagu X": harus muncul notifikasi untuk diketuk, lalu aplikasi musik atau halaman pencarian
    terbuka. Saat musik berbunyi, ucapan yang bukan perintah tidak boleh dijawab AI.
11. **Balas otomatis, jalur normal**: setujui penjelasan, beri akses notifikasi, pilih satu kontak uji (teman yang tahu), aktifkan 1 jam, matikan
    layar, minta kontak itu menulis. Balasan harus tiba dengan penanda "[Balasan otomatis dari asisten AI …]"; riwayat mencatatnya tanpa isi pesan.
    Tulis lagi dalam 10 menit: tidak dibalas ("baru saja dibalas"). Dari kontak lain, dari grup, atau dengan pesan "kode OTP": tidak dibalas.
12. **Balas otomatis dan Doze**: biarkan layar mati 30 menit sampai beberapa jam, lalu minta kontak uji menulis. Catat apakah balasan tiba dan
    berapa lama, dengan dan tanpa "Tidak dibatasi" di pengaturan baterai, beserta merek ponselnya.
13. **Balas otomatis, kendali**: tombol Matikan di notifikasi; perintah suara "matikan balas otomatis" dan "aktifkan balas otomatis selama 15 menit";
    mode mati sendiri saat habis; restart ponsel saat aktif (mode terpasang lagi bila belum habis); blokir notifikasi SmartEyeX: menyalakan harus ditolak.
14. **Krisis dari kontak** (pakai akun dan kontak uji yang tahu, jangan orang sungguhan): pesan bernada krisis harus menghasilkan teks bantuan tetap
    ke kontak dan notifikasi peringatan ke pemilik (layar kunci tidak menampilkan nama). Pesan krisis kedua dalam 30 menit: pemilik tetap diberi
    tahu, teks bantuan tidak dikirim lagi.
15. **Kamera Live**: ikuti [daftar uji di LIVE_VISION.md](LIVE_VISION.md#daftar-uji-di-perangkat).
