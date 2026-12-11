# Protokol krisis (v1, harus ditinjau sebelum rilis)

Implementasi: `backend/xnva/xnai/safety.py`. Tes: `backend/tests/test_safety.py`.

## Apa yang terjadi

1. Setiap pesan ke `POST /v1/xnai/chat`, pertanyaan tutor (`/v1/education/sessions/{id}/tutor`), dan pertanyaan Kamera Live (`/v1/xnai/vision/live`) diperiksa **sebelum** persona,
   izin cloud, kuota, dan penyedia model.
2. Jika ada sinyal krisis, server mengembalikan **balasan statis**: model tidak dipanggil, tidak ada teks pengguna yang dikirim ke
   penyedia, tidak ada catatan aktivitas, dan balasan tetap datang walau penyedia belum dikonfigurasi.
3. Respons memuat `crisis: true`, `crisisLevel` (`watch` atau `high`), dan `helplines` agar klien bisa menampilkan tombol bantuan.
4. Untuk beberapa giliran berikutnya, model tetap dipanggil tetapi dengan catatan sistem tambahan (`prompts.CRISIS_FOLLOWUP`):
   tanpa candaan, tanya keselamatan, jangan membenarkan, jangan beri cara melukai diri, jangan tulis pesan perpisahan.
5. Teks pengguna tidak disimpan oleh modul ini.

## Tingkat

- `high`: istilah eksplisit, metode, rencana, atau waktu (misalnya "bunuh diri", "mengakhiri hidup", "loncat dari jembatan",
  "pengen mati malam ini"). Balasan mengutamakan keselamatan sekarang.
- `watch`: ide pasif atau ambigu (misalnya "pengen mati", "capek hidup", "hidup gue nggak ada gunanya"). Balasan bertanya langsung
  dan memberi jalur bantuan.

## Pesan berat dari pihak ketiga (balas otomatis WhatsApp)

Saat [balas otomatis](ASSISTANT_FEATURES.md#balas-otomatis-whatsapp) menyala, yang menulis adalah **kontak pemilik ponsel**, bukan pengguna aplikasi. Aturannya berbeda:

1. Pesan kontak yang belum dijawab diperiksa di ponsel (`CrisisGuard`) dan di server (`safety.assess`) **sebelum** model, gerbang consent, dan kuota. Server menjawab dengan teks tetap untuk pihak ketiga (`safety.THIRD_PARTY_HIGH` atau `THIRD_PARTY_WATCH`); model tidak dipanggil.
2. Teks itu menyatakan bahwa ini balasan otomatis dari asisten AI, bahwa asisten tidak bisa mengecek keadaan atau memanggilkan bantuan, menyebut nomor bantuan (119 ekstensi 8), dan bahwa pemilik ponsel akan diberi tahu.
3. Pemilik **selalu** mendapat notifikasi peringatan untuk setiap pesan krisis baru (saluran prioritas tinggi; versi layar kunci tanpa nama kontak). Kalimat peringatan tidak mengklaim bahwa teks bantuan sudah terkirim; pemilik diminta membuka percakapan untuk melihatnya. Teks bantuan ke kontak dikirim paling sering sekali per 30 menit per kontak.
4. Balas otomatis menolak menyala bila notifikasi SmartEyeX diblokir, karena tanpa notifikasi pemilik tidak bisa diberi tahu.
5. Kedua salinan teks (Kotlin `AutoReplyTexts` dan Python `safety.THIRD_PARTY_*`) harus sama persis; `backend/tests/test_android_texts_sync.py` gagal bila berbeda.
6. Pesan yang tampak balasan otomatis bot lain tidak memicu teks krisis, supaya dua asisten tidak saling memicu tanpa henti.

Batas yang diketahui:

- Teks untuk pihak ketiga belum pernah ditinjau praktisi. Ditulis sengaja pendek, tanpa janji, dan tanpa diagnosis.
- Pemeriksaan krisis server hanya terjadi bila sebuah balasan diminta ke server. Pesan yang hanya dikenali pola server dan masuk dalam jeda 10 menit (atau di atas batas per jam/hari) hanya diperiksa pola lokal yang lebih sempit.
- Pola dibuat untuk percakapan dengan pengguna; untuk pesan antar-kontak (sindiran, bahasa daerah, campur bahasa) belum diuji.
- Pemilik bisa tidak melihat notifikasi (mode jangan ganggu, ponsel ditinggal). Balas otomatis bukan layanan darurat dan tidak boleh dipresentasikan sebagai pengaman.
- Tidak ada eskalasi ke pihak lain selain pemilik.

## Yang HARUS dilakukan sebelum rilis

- **Tinjau daftar pola dan balasan dengan praktisi kesehatan jiwa.** Daftar saat ini versi awal dan sengaja konservatif.
  Konsekuensinya, pertanyaan informatif (misalnya tugas sekolah tentang topik ini) juga memicu balasan krisis.
- **Perluas set uji** dari sekitar 66 kalimat menjadi percakapan nyata yang beragam (slang daerah, campur bahasa, sindiran, kalimat
  setengah jadi). Set uji saat ini hanya memeriksa pola, bukan perilaku model.
- **Verifikasi nomor layanan.** Balasan memuat 119 ekstensi 8 (Healing119.id, Kemenkes) dan 119 untuk darurat medis. Nomor ini berasal
  dari sumber sekunder pada saat riset. Cek ke https://healing119.id atau kanal resmi Kemenkes, termasuk jam layanan.
  Nomor ada di `HELPLINES` dan di teks `_REPLY_HIGH`, `_REPLY_WATCH`, `THIRD_PARTY_HIGH`, `THIRD_PARTY_WATCH`, `prompts.CRISIS_FOLLOWUP`, serta `AutoReplyTexts.kt` di aplikasi.
- **Uji perilaku model** pada giliran tindak lanjut dengan penyedia sungguhan (eval otomatis).
- **Tinjau teks untuk pihak ketiga** (`THIRD_PARTY_HIGH`, `THIRD_PARTY_WATCH`): dikirim ke kontak pemilik ponsel, bukan ke pengguna aplikasi, tanpa model. Putuskan juga apakah teks itu boleh dikirim ke kontak atau cukup peringatan ke pemilik.

## Yang belum ada

- Deteksi di sisi klien untuk jalur suara kacamata (saat ini deteksi terjadi di server, setelah STT).
- Klasifikasi berbasis model (saat ini hanya pola).
- Mode senyap, time capsule emosional, reverse care, dan surat masa depan **tidak boleh dirilis** sebelum protokol ini ditinjau.
