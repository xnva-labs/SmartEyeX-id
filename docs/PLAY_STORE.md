# Rilis Google Play

Daftar periksa berikut dipetakan dari perilaku kode yang sebenarnya. Kebijakan Play berubah; **verifikasi setiap butir terhadap dokumentasi Play Console saat mengirim.**

## Teknis

- [ ] `targetSdk = 36` (sudah). `versionCode`/`versionName` dinaikkan setiap rilis.
- [ ] Keystore rilis dibuat sendiri dan **tidak** masuk repositori. GitHub Secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`; variabel repositori `XNVA_API_BASE_URL` (https). Jalankan workflow *Release AAB*.
- [ ] Aktifkan **Play App Signing**. Simpan upload key di tempat aman.
- [ ] Uji pada beberapa perangkat/versi Android (31–36), termasuk Bluetooth dengan kacamata fisik, izin ditolak, mode hemat daya.
- [ ] Server produksi di HTTPS dengan `XNAI_*` terisi (tanpa itu AI menampilkan "belum dikonfigurasi").
- [ ] Siapkan akun uji dan instruksi untuk reviewer (akun Personal; bila perlu akun Enterprise dari organisasi demo yang Anda buat).

## Izin dan alasannya (untuk formulir deklarasi)

| Izin | Mengapa |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Komunikasi dengan server SmartEyeX |
| `CAMERA` | Analisis visual dan Kamera Live dengan kamera ponsel (diminta saat dipakai; kamera hanya aktif saat layar yang memakainya tampil, tidak ada kamera di latar belakang) |
| `RECORD_AUDIO` | Kalibrasi suara dan mode Mic ON; diminta saat pengguna mengetuk tombol. Rekaman kalibrasi tidak disimpan; mode Mic ON mengirim potongan ucapan ke server untuk transkripsi |
| `FOREGROUND_SERVICE_MICROPHONE` | Layanan latar mikrofon yang dinyalakan pengguna sendiri, dengan notifikasi permanen dan tombol Matikan; tidak dimulai otomatis. Siapkan deklarasi tipe foreground service dan video demonstrasi di Play Console sesuai kebijakan terbaru |
| `USE_BIOMETRIC` | Kunci aplikasi dengan sidik jari atau kunci layar lewat dialog sistem; aplikasi tidak menerima data biometrik |
| `VIBRATE` | Mode Getar Notification Listener memakai vibrator ponsel ketika dipilih pengguna |
| `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT` | Menemukan dan menyambung ke kacamata SmartEyeX; tidak dipakai untuk lokasi |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Menjaga koneksi kacamata agar tombolnya tetap berfungsi saat layar mati; notifikasi persisten ditampilkan |
| `POST_NOTIFICATIONS` | Pengingat, notifikasi koneksi kacamata, notifikasi mode balas otomatis aktif, dan peringatan ke pemilik bila kontak menulis hal yang berat (balas otomatis menolak menyala bila notifikasi diblokir) |
| `WAKE_LOCK` | Menjaga CPU tetap menyala paling lama 150 detik selama satu putaran balas otomatis saat layar mati, supaya panggilan ke server tidak terputus |
| `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED` | Pengingat/alarm tepat waktu dan dijadwalkan ulang setelah reboot |
| Notification listener (`BIND_NOTIFICATION_LISTENER_SERVICE`) | Membaca notifikasi yang dipilih pengguna dan menampilkan feed lokal; mode Getar/Speak/Dering/Senyap; saran balasan hanya setelah pengguna menekan permintaan dan Cloud Processing ON; balasan dikirim hanya setelah konfirmasi melalui RemoteInput. Speak memakai mesin TTS Android terpilih yang mungkin memiliki pemrosesan jaringan sendiri. **Pengguna mengaktifkan izin ini sendiri di pengaturan sistem.** Siapkan prominent disclosure, privacy policy, deklarasi Notification Access, dan video/review flow sesuai kebijakan Play terbaru. **Mode balas otomatis** (opt-in) membalas pesan WhatsApp atas nama pengguna tanpa konfirmasi per pesan; lihat [risiko kebijakan](#risiko-kebijakan-yang-perlu-diputuskan). |

## Data Safety (rancangan jawaban)

| Kategori Play | Dikumpulkan? | Dibagikan? | Catatan |
|---|---|---|---|
| Info pribadi: nama, email | Ya (akun) | Tidak | wajib untuk akun; bisa dihapus |
| Foto/video, audio | Diproses sementara untuk permintaan AI (termasuk irisan gambar Kamera Live dan potongan ucapan dari mikrofon ponsel pada mode Mic ON); tidak disimpan | Diteruskan ke penyedia model sebagai pemroses | Play mengecualikan pemrosesan ephemeral dari "dikumpulkan" — verifikasi definisi terbaru. Profil suara (2 angka) hanya di ponsel |
| Pesan/teks pengguna | Diproses sementara untuk AI/terjemahan dan saran balasan notifikasi (hanya setelah tindakan pengguna) | idem | XNAI tidak menyimpan isi permintaan di aplikasi; penyedia model mengikuti kebijakan yang dikonfigurasi operator |
| Pesan dari notifikasi aplikasi lain | Tidak untuk feed lokal; ya, bila pengguna meminta saran balasan XNAI atau menyalakan balas otomatis | Ya, ke penyedia model | hanya isi notifikasi yang secara eksplisit dipilih/dikirim untuk saran balasan, atau percakapan WhatsApp dari kontak pilihan pengguna saat balas otomatis menyala (nama kontak dan paling banyak 6 baris terakhir); bukan semua notifikasi. Mode Speak juga meneruskan teks ke mesin TTS Android yang dipilih; pemrosesan engine tersebut bergantung konfigurasi/provider pengguna |
| Data aplikasi: memori/pengingat Personal | Ya, bila Memory Sync diaktifkan | Tidak | Sinkronisasi ke server SmartEyeX; dienkripsi saat tersimpan; opt-out tidak menghapus salinan server yang sudah ada |
| Aktivitas aplikasi | Metadata penggunaan AI (waktu, jenis, ukuran) | Tidak | untuk kuota/transparansi |
| ID perangkat | ID kacamata (MAC eFuse), label | Tidak | untuk pairing |
| Keamanan | Data dienkripsi saat transit **dan** saat tersimpan | — | |
| Penghapusan | Pengguna dapat meminta penghapusan: ya (dalam aplikasi dan web) | — | |

Jika penyedia model yang Anda pakai **menyimpan** data, jawaban berubah: isi sesuai kebijakan penyedia.

## Risiko kebijakan yang perlu diputuskan

Belum ada yang ditinjau terhadap kebijakan Play terbaru; ini daftar yang harus diperiksa sebelum distribusi publik:

- **Balas otomatis lewat akses notifikasi**: aplikasi yang membaca notifikasi aplikasi lain lalu membalas atas nama pengguna berada di wilayah yang diawasi ketat (akses notifikasi, pesan otomatis, perilaku mirip bot). Siapkan prominent disclosure, deklarasi, dan video alur, atau distribusikan hanya sebagai APK pasang-sendiri.
- **Ketentuan WhatsApp**: otomatisasi pada WhatsApp pribadi lewat notifikasi bukan jalur resmi (jalur resmi: WhatsApp Business Platform). WhatsApp dapat membatasi atau menangguhkan akun. Risiko ini dinyatakan di layar persetujuan balas otomatis dan ada pada pengguna.
- **Mikrofon latar belakang**: layanan foreground tipe `microphone` memerlukan deklarasi dan video demonstrasi (lihat tabel izin).
- **Deskripsi toko**: SmartEyeX tidak mengunduh atau memutar audio dari situs; jangan menjanjikannya. Kamera Live tidak menyimpan video; jangan menyiratkan fungsi keselamatan (AI bisa salah).

## Penghapusan akun (wajib bila ada pembuatan akun)

1. Dalam aplikasi: *Privacy Control → Akun & Server → Hapus akun* (sudah ada).
2. Play juga mensyaratkan **URL web** untuk permintaan penghapusan. Terbitkan halaman (mis. GitHub Pages atau situs XNVA Labs) berisi: langkah menghapus akun dalam aplikasi; bagi yang sudah memasang ulang/kehilangan perangkat, cara meminta penghapusan lewat kontak resmi; data apa yang dihapus segera (akun, memori, perangkat, kunci enkripsi) dan apa yang bertahan (cadangan operator sampai kedaluwarsa); lalu masukkan URL itu di Play Console.

## Kelengkapan toko

- [ ] URL Kebijakan Privasi (terbitkan [PRIVACY_POLICY.md](PRIVACY_POLICY.md) setelah tinjauan hukum dan pengisian detail operator)
- [ ] Deskripsi, screenshot, ikon fitur, kategori, peringkat konten, kontak dukungan
- [ ] Deklarasi: aplikasi tidak menargetkan anak; pengguna < 18 butuh persetujuan wali
- [ ] Sistem dukungan pengguna dan penanganan bug (issue tracker/email dukungan)
