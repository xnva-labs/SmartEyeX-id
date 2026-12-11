# Konfigurasi backend

Seluruh konfigurasi lewat **variabel lingkungan**. Tidak ada secret yang punya nilai bawaan: tanpa `XNVA_MASTER_KEY` dan `XNVA_JWT_SECRET` layanan menolak start. Nilai di luar rentang yang diizinkan juga menghentikan start dengan pesan yang jelas.

`deploy/init-env.sh` membuat berkas `.env` berisi secret acak baru.

## Inti

| Variabel | Default | Keterangan |
|---|---|---|
| `XNVA_ENV` | `production` | `production`, `development`, atau `test`. Pada `production`, `XNVA_SCRYPT_N` minimal 32768 dan HSTS dikirim lewat HTTPS. |
| `XNVA_DATA_DIR` | `./data` | Lokasi `personal.db` dan `enterprise.db`. **Cadangkan.** |
| `XNVA_MASTER_KEY` | wajib | 32 byte base64: `openssl rand -base64 32`. Membungkus semua data key. **Hilang = seluruh data terenkripsi tak bisa dipulihkan.** Cadangkan terpisah dari data. |
| `XNVA_JWT_SECRET` | wajib | ≥ 32 karakter. Menandatangani access token (HS256). Mengganti nilainya mencabut semua access token yang sedang beredar. |
| `XNVA_TRUSTED_PROXIES` | `0` | Jumlah reverse proxy tepercaya di depan aplikasi (0–5), agar IP klien (rate limit, audit) benar. Compose memakai `1`. |
| `XNVA_CORS_ORIGINS` | kosong | Daftar origin (dipisah koma) yang boleh mengakses API dari browser. Aplikasi Android tidak membutuhkannya. |
| `XNVA_MAX_BODY_MB` | `8` | Batas ukuran request (gambar/audio base64 harus muat). |

## Akun dan keamanan

| Variabel | Default | Keterangan |
|---|---|---|
| `XNVA_ALLOW_PERSONAL_SIGNUP` | `1` | Pendaftaran akun Personal terbuka. |
| `XNVA_ALLOW_ORG_SIGNUP` | `0` | Pembuatan organisasi mandiri. Default mati: organisasi dibuat operator (CLI atau `POST /v1/platform/orgs`). |
| `XNVA_PLATFORM_TOKEN` | kosong | ≥ 32 karakter. Mengaktifkan `POST /v1/platform/orgs`. Kosong = endpoint selalu menolak. |
| `XNVA_ACCESS_TTL_S` | `900` | Umur access token (60–86400). |
| `XNVA_REFRESH_TTL_DAYS` | `30` | Umur refresh token; diperpanjang setiap rotasi. |
| `XNVA_SCRYPT_N` / `XNVA_SCRYPT_P` | `32768` / `3` | Biaya hash password (r=8). Hash lama otomatis di-upgrade saat login. |
| `XNVA_LOGIN_MAX_FAILURES` | `8` | Percobaan gagal sebelum akun dikunci. |
| `XNVA_LOGIN_LOCK_MINUTES` | `15` | Lama penguncian. |

## Kuota AI

| Variabel | Default | Keterangan |
|---|---|---|
| `XNVA_PERSONAL_DAILY_AI_LIMIT` | `200` | Permintaan AI per pengguna Personal per hari (UTC). |
| `XNVA_ORG_MONTHLY_AI_QUOTA` | `20000` | Kuota bulanan organisasi baru; dapat diubah per organisasi (`ai_monthly_quota`). |
| `XNVA_PERSONAL_DAILY_LIVE_LIMIT` | `400` | Permintaan Kamera Live per pengguna Personal per hari (UTC), dihitung terpisah dari kuota chat supaya sesi kamera tidak menghabiskan jatah chat. |
| `XNAI_LIVE_PER_MIN` | `8` | Batas permintaan Kamera Live per menit per pengguna (1–120); pembatas memberi tambahan 4 untuk pertanyaan. Juga menjadi jarak minimum antar irisan yang diminta server dari aplikasi (`nextInMs`). |

Balas otomatis (`POST /v1/xnai/autoreply`) memakai kuota harian yang sama dengan chat (`XNVA_PERSONAL_DAILY_AI_LIMIT`) dan pembatas tetap 6 permintaan per menit per pengguna (tidak bisa diatur lewat variabel lingkungan). Pesan kontak yang bernada krisis dijawab sebelum gerbang consent dan kuota. Pengguna dengan banyak kontak aktif menghabiskan kuota chat lebih cepat; pertimbangkan ini saat memilih `XNVA_PERSONAL_DAILY_AI_LIMIT`.

## Penyedia model XNAI

Tanpa konfigurasi ini server tetap berjalan; endpoint AI menjawab **503 `xnai_not_configured`** dan `/v1/status` melaporkan `not_configured`.

| Variabel | Keterangan |
|---|---|
| `XNAI_PROVIDER` | `openai` (OpenAI atau server kompatibel: vLLM, Ollama, LM Studio, OpenRouter, …) atau `anthropic`. |
| `XNAI_BASE_URL` | Default: `https://api.openai.com/v1` / `https://api.anthropic.com`. Untuk server sendiri, isi URL-nya (termasuk `/v1` bila dipakai). |
| `XNAI_API_KEY` | Kunci penyedia. Wajib untuk `anthropic`; opsional untuk server lokal. |
| `XNAI_MODEL` | **Wajib** (tidak ada nama model bawaan agar tidak usang). Harus mendukung chat. |
| `XNAI_VISION_MODEL` | Model untuk gambar; default sama dengan `XNAI_MODEL` (harus mendukung gambar). Dipakai juga oleh Kamera Live. |
| `XNAI_MAX_TOKENS` | `1024`. Mode `SUPERAUTOMATION` memakai 2× (maks 4096), `RELAX` maks 512. |
| `XNAI_MAX_TOKENS_PARAM` | `max_tokens` atau `max_completion_tokens` (sebagian model OpenAI baru). |
| `XNAI_TIMEOUT_S` | `60` (5–300). |
| `XNAI_STT_BASE_URL`, `XNAI_STT_API_KEY`, `XNAI_STT_MODEL` | Speech-to-text: endpoint `/audio/transcriptions` kompatibel OpenAI. Diperlukan agar tahan-tombol-bicara di kacamata berfungsi. |

### Contoh: Groq (untuk uji coba)

Groq menyediakan API kompatibel OpenAI, jadi tidak perlu kode tambahan. Isi di `.env` server (jangan di repo, jangan di APK):

```
XNAI_PROVIDER=openai
XNAI_BASE_URL=https://api.groq.com/openai/v1
XNAI_API_KEY=<kunci dari console.groq.com>
XNAI_MODEL=<nama model chat dari daftar Groq saat ini>
XNAI_STT_BASE_URL=https://api.groq.com/openai/v1
XNAI_STT_API_KEY=<kunci yang sama>
XNAI_STT_MODEL=<nama model Whisper dari daftar Groq saat ini>
```

Catatan:

- Nama model sengaja tidak ditulis di sini karena daftar Groq berganti. Pilih dari https://console.groq.com/docs/models dan cek apakah model itu mendukung gambar bila dipakai untuk `XNAI_VISION_MODEL`.
- Batas pemakaian (permintaan per menit/hari, token, detik audio STT) bergantung pada akun dan model. Lihat halaman rate limits di dokumentasi Groq sebelum mengandalkan angka tertentu. Kuota harian per pengguna di server diatur `XNVA_PERSONAL_DAILY_AI_LIMIT`.
- Groq tidak dipakai untuk suara balasan (TTS). Suara balasan memakai mesin TTS di ponsel (`PhoneTts`).
- Setiap pesan, gambar (termasuk irisan Kamera Live), audio, dan baris percakapan WhatsApp untuk balas otomatis yang lolos izin Cloud Processing dikirim ke Groq. Pesan bernada krisis tidak pernah dikirim (lihat `docs/CRISIS_PROTOCOL.md`).
- Kamera Live dan balas otomatis menambah permintaan ke kuota penyedia yang sama dengan obrolan. Profil HEMAT (bawaan) mengirim paling banyak 3 irisan per menit; ukur sebelum memakai profil lain. Kuota gratis berubah-ubah.
- Setelah mengisi variabel, cek `GET /v1/status`: harus melaporkan XNAI terkonfigurasi.

Yang dikirim ke penyedia: teks pesan + riwayat singkat + konteks profil (Personal, hanya bila pengguna mengizinkan Cloud Processing), potongan dokumen yang boleh dibaca peminta (Enterprise), gambar yang sudah dibersihkan metadata-nya (termasuk irisan Kamera Live beserta ringkasan sebelumnya), baris percakapan WhatsApp dari kontak yang dipilih pemilik (balas otomatis, hanya Personal), atau audio. Kunci penyedia **tidak pernah** dikirim ke klien.
