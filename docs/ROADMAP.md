# Roadmap

Urutan menurut dampak terhadap kesiapan produksi. Belum ada janji tanggal.

**Sebelum rilis publik**
1. Kompilasi aplikasi Android di CI, perbaiki seluruh kegagalan, jalankan lint/unit tests, dan uji alur akun pada perangkat nyata.
2. Jalankan suite API Education di lingkungan dengan Flask/Werkzeug, lalu validasi guru/siswa, roster, kuis, progres, tutor adaptif, consent AI, masa sesi, dan pengakuan kebijakan secara end-to-end. Uji OS lockdown pada perangkat Android yang benar-benar diprovisikan sebagai Device Owner; aplikasi biasa tidak dapat memaksakan kiosk sistem.
3. Bangun APK, jalankan lint/unit/instrumentation, dan uji sinkronisasi Memory/Reminder pada dua perangkat dengan akun sama, akun berbeda, kondisi offline, konflik edit, tombstone, opt-out, dan migrasi data lama. Sinkronisasi saat ini berlangsung saat edit lokal/foreground dan manual; background WorkManager belum ditambahkan.
4. Validasi layar proyek/rapat/laporan Enterprise pada tiap role/permission dan tenant terpisah; pertahankan board lokal lama.
5. Rakit unit kacamata acuan; jalankan bring-up; perbaiki driver (mikrofon, daya kamera terikat-LED, speaker); ukur daya dan panas.
6. Uji end-to-end dengan penyedia model nyata (chat, vision, STT) dan catat batas latensi serta kuota.
7. Tinjauan hukum Kebijakan Privasi/Ketentuan; pilih lisensi; validasi alur penghapusan akun.
8. Uji perangkat untuk fitur pendamping dan fitur kritis (Mic ON/OFF, perintah suara dan musik, balas otomatis WhatsApp termasuk Doze dan format notifikasi, Kamera Live, kunci biometrik, kalibrasi suara, sapaan, tombol krisis): daftar ada di [ASSISTANT_FEATURES.md](ASSISTANT_FEATURES.md) dan [LIVE_VISION.md](LIVE_VISION.md). Tinjauan praktisi kesehatan jiwa atas protokol krisis, termasuk teks bantuan untuk kontak, dan verifikasi nomor layanan ([CRISIS_PROTOCOL.md](CRISIS_PROTOCOL.md)).
9. Audit keamanan independen (backend + protokol BLE) dan uji beban/isolasi minimal untuk target pengguna awal.
10. Keputusan kebijakan: risiko ketentuan WhatsApp dan kebijakan Google Play untuk balas otomatis dan akses notifikasi ([PLAY_STORE.md](PLAY_STORE.md)); ukur kuota dan latensi penyedia model gratis untuk Kamera Live, balas otomatis, dan obrolan sekaligus.

**Berikutnya**
- Fitur kritis tahap berikutnya: Kamera Live di latar belakang (layanan foreground tipe kamera) dan lewat kamera kacamata; balas otomatis untuk aplikasi pesan lain; integrasi musik lewat API resmi penyedia bila diinginkan; wake word on-device.
- Pendamping: wake word on-device atau tekan-untuk-bicara (mode Mic ON mengirim setiap ucapan yang lolos VAD), peniruan suara sebenarnya (Fase 5, butuh keputusan standar dan persetujuan), memori jangka panjang, kamera pendamping, fitur sosial (Fase 6 sampai 8), pengenalan wajah opsional, sapaan berbentuk suara, deteksi krisis di jalur suara kacamata, klasifikasi krisis berbasis model, adaptor perangkat kacamata penuh (Fase G).
- Validasi perangkat untuk Notification Listener: izin Notification Access, mode Getar/Speak/Dering/Senyap, saran XNAI, dikte, serta konfirmasi RemoteInput lintas aplikasi.
- Alur lupa password + email undangan (SMTP), MFA, SSO (OIDC).
- FCM untuk notifikasi; PostgreSQL + penyimpanan objek untuk skala; pembatas laju terdistribusi.
- Pencarian semantik; ingest PDF/DOCX; tag/kategori dokumen.
- Dashboard admin web.
- Firmware: OTA terenkripsi bertanda tangan; wake word on-device (ESP-SR); passkey/NFC out-of-band untuk pairing; kunci sesi per-frame; fuel gauge.
- Hardware: PCB dengan daya kamera terikat LED, saklar privasi memutus daya, rumah kacamata, sertifikasi.
