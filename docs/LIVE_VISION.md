# Kamera Live (kamera realtime)

Kamera Live membuat AI "mengerti apa yang sedang dilihat kamera" secara berkelanjutan, tanpa menyimpan video. Dokumen ini
menjelaskan rancangannya, aturan privasi dan keselamatannya, serta apa yang sudah dan belum terbukti.

> **Status jujur:** logika (mesin keputusan, penyaring perubahan adegan, ingatan jangka pendek, klasifikasi galat) dan endpoint
> server diuji otomatis. Perekat Android (CameraX, jaringan, layar) lolos kompilasi terhadap `android.jar` 36 tetapi **belum pernah
> dijalankan di perangkat**; latensi, baterai, suhu, dan mutu jawaban model dengan penyedia nyata belum diukur. Lihat
> [Daftar uji di perangkat](#daftar-uji-di-perangkat).

## Gambaran: air, es batu, ember

| Perumpamaan | Di kode |
|---|---|
| **Air** (video/frame yang mengalir) | Sampel kamera ±1 per detik (`LiveFrameAnalyzer`): satu JPEG kecil (≤448 px, kualitas 60) dan cuplikan keabuan 16×16. |
| **Selang** | Cincin frame di RAM (`FrameRing`, maksimum 3 frame) dan penyaring perubahan adegan (`SceneChangeDetector`). |
| **Es batu** (yang "mendinginkan" air) | Model gambar di server, dipanggil lewat `POST /v1/xnai/vision/live`, hanya bila adegan berubah atau heartbeat jatuh tempo. |
| **Ember** (pembuangan) | Frame yang tergeser keluar dari cincin langsung dibuang; saat berhenti semuanya dikosongkan (`clear()`). Tidak ada yang ditulis ke penyimpanan. |
| **Memori jangka pendek** | Ringkasan teks hasil tiap irisan (`ShortTermMemory`): hanya di RAM, kedaluwarsa 10 menit, maksimum 12 butir / 1400 karakter. Dikirim sebagai konteks ke irisan berikutnya supaya AI "tahu apa yang baru saja terjadi". |
| **Pertanyaan baru** | `ask()` menghentikan "pembuangan": irisan yang berjalan dibatalkan, frame terbaru di cincin (termasuk yang sudah dikirim) dianalisis langsung bersama ingatan jangka pendek. Pertanyaan yang lebih baru menggantikan yang lama. |

Catatan kejujuran tentang "ember": frame tidak dibuang *setelah tiap irisan*, melainkan lewat jendela geser (frame tertua tergeser
keluar saat yang baru masuk) dan saat berhenti. Alasannya: pertanyaan butuh frame yang masih segar.

```
kamera ──► LiveFrameAnalyzer ──► LiveVisionRepository.onSample ──► LiveEngine
 (≈1/dtk)   JPEG kecil + 16x16          (kunci tunggal)             ├─ FrameRing (≤3 frame, RAM)
                                                                    ├─ SceneChangeDetector (skor 0..1)
                                                                    ├─ ShortTermMemory (teks, TTL 10 mnt)
                                                                    └─ tick() tiap 250 ms ─► kirim irisan? ─► server ─► model gambar
                                                                                                                  │
                          layar ◄── state (status, keterangan "yang kulihat", irisan n/maks) ◄── onSliceDone ◄───┘
```

## Profil kecepatan

Dipilih di layar Kamera Live sebelum mulai; **HEMAT** adalah bawaan karena penyedia model gratis memiliki kuota kecil.

| Profil | Irisan tiap | Frame/irisan | Frame/pertanyaan | Sesi | Heartbeat | Ambang perubahan |
|---|---|---|---|---|---|---|
| HEMAT | 20 dtk | 1 | 2 | 10 mnt | 120 dtk | 0,08 |
| SEIMBANG | 10 dtk | 2 | 3 | 20 mnt | 60 dtk | 0,06 |
| PENUH | 4 dtk | 3 | 3 | 60 mnt | 30 dtk | 0,05 |

Irisan hanya dikirim bila adegan berubah (skor ≥ ambang) atau heartbeat jatuh tempo; adegan diam tidak memakai kuota. Bila
baterai ≤ 20% (tidak mengisi) atau mode hemat daya aktif, jarak irisan digandakan. Server juga memberi petunjuk `nextInMs`
(60 detik ÷ batas per menit) yang menaikkan jarak irisan, maksimum 60 detik.

## Aturan privasi dan keselamatan

- **Dua gerbang**: *Camera ON* di Privacy Control dan *Cloud Processing ON*, serta izin kamera Android. Dicek sebelum sesi, sebelum
  setiap pertanyaan, dan terus selama sesi: dimatikan di tengah sesi berarti sesi berhenti seketika.
- **Hanya saat layar tampil**: kamera dipasang oleh layar Kamera Live dan dilepas begitu layar ditinggalkan atau aplikasi ke latar
  (`ON_STOP` memanggil `stop()`). Tidak ada kamera di latar belakang. Titik REC mengikuti `CaptureLedController`.
- **Tidak disimpan**: tidak ada tombol simpan/rekam. Di ponsel, frame dan ingatan hanya `ByteArray`/`String` di RAM. Di server, gambar
  diperiksa (`images.sanitize`), diteruskan ke penyedia model lalu dibuang; yang dicatat hanya metadata aktivitas (jenis, ukuran,
  waktu, model), tidak pernah isi gambar atau teks.
- **Gambar dan ringkasan meninggalkan ponsel**: 1–3 gambar kecil per irisan dikirim ke server SmartEyeX lalu ke penyedia model yang
  dikonfigurasi operator. Orang di sekitar bisa ikut terlihat; jangan dipakai di tempat pribadi tanpa izin
  (lihat [PRIVACY_POLICY.md](PRIVACY_POLICY.md)). AI tidak diminta mengenali orang dari wajah.
- **Krisis**: pertanyaan diperiksa `CrisisGuard` di ponsel (tanpa jaringan) dan `safety.assess` di server sebelum penyedia model
  dipanggil. Balasannya statis ([CRISIS_PROTOCOL.md](CRISIS_PROTOCOL.md)), tanpa mengirim gambar.
- **Injeksi perintah lewat gambar atau ringkasan**: ringkasan dan pertanyaan ditaruh dalam blok data (`<ringkasan_sebelumnya>`,
  `<pertanyaan>`), bukan instruksi; prompt sistem meminta model mengabaikan perintah yang tertulis di dalam gambar.
- **Bukan alat keselamatan**: AI bisa salah. Jangan dijadikan satu-satunya acuan untuk menyeberang jalan, kendaraan, tangga, api,
  atau listrik. Peringatan ini juga tampil di layar.

## Status mesin

| Status | Arti | Keluar |
|---|---|---|
| `OFF` | Tidak berjalan | `start()` |
| `WARMING` | 1,5 detik pertama: menunggu frame pertama | otomatis |
| `WATCHING` | Memantau; irisan hanya dikirim bila perlu | — |
| `ANALYZING` / `ASKING` | Irisan / pertanyaan sedang di server | jawaban atau galat |
| `DARK` | Gambar gelap atau lensa tertutup (≥2 sampel berturut-turut); tidak ada yang dikirim | gambar kembali terang |
| `BACKOFF` | Galat sementara (jaringan, 5xx, pembatas per menit); jeda 5, 10, 20, 40, 60 dtk | otomatis; galat ke-6 berturut-turut → `ERROR` |
| `SESSION_LIMIT` | Batas waktu atau jumlah irisan sesi (lihat profil); kamera tetap terpasang tetapi tidak ada yang dikirim | tombol *Lanjutkan sesi* |
| `DAILY_LIMIT` | Kuota harian (server) habis | berhenti; coba lagi nanti |
| `DEVICE_STOP` | Ponsel terlalu panas (termal berat), baterai < 10% (tidak mengisi), atau Camera/Cloud dimatikan | berhenti |
| `ERROR` | Galat yang tidak akan membaik dengan mencoba lagi (belum masuk, consent mati, server belum dikonfigurasi, permintaan ditolak) atau koneksi gagal terus | berhenti |

Slice yang gagal atau dibatalkan tidak "menghabiskan" perubahan adegan: penanda "sudah dikirim" dikembalikan sehingga adegan yang sama
dikirim ulang begitu memungkinkan.

## Server

`POST /v1/xnai/vision/live` (hanya akun yang sudah memberi consent cloud; Enterprise mengikuti kebijakan `vision_enabled`).

```json
{ "frames": ["<base64 JPEG>", "..."], "memory": "ringkasan singkat sebelumnya", "question": "opsional" }
```

Balasan: `{ "reply", "model", "crisis", "frames", "nextInMs" }`. Tanpa `question` balasan adalah catatan singkat (≤ 160 token) atau
`Tidak ada perubahan berarti.`; dengan `question` balasan adalah jawaban (≤ 400 token).

| Pengaturan | Variabel | Bawaan |
|---|---|---|
| Batas permintaan live per menit per pengguna | `XNAI_LIVE_PER_MIN` (1–120) | 8 (pembatas memberi tambahan 4 untuk pertanyaan) |
| Batas harian live (akun Personal) | `XNVA_PERSONAL_DAILY_LIVE_LIMIT` | 400 |

Kuota live terpisah dari kuota chat harian (`XNVA_PERSONAL_DAILY_AI_LIMIT`), supaya sesi kamera tidak menghabiskan jatah chat.
Perhitungan kasar: profil HEMAT mengirim paling banyak 3 irisan per menit; sesi 10 menit paling banyak 30 irisan. Dengan 400 per
hari ada ruang ±13 sesi HEMAT penuh. Kuota gratis penyedia model berbeda-beda dan berubah; periksa kuota penyedia Anda sendiri.

## Pertanyaan lewat suara

Saat sesi aktif, ucapan yang bernada pertanyaan visual ("ini apa?", "tulisannya apa?", "ada apa di depan saya?") dialihkan ke
`LiveVisionRepository.ask()` oleh perencana giliran suara (`TurnPlanner`), bukan ke chat biasa. Ucapan perintah ("buka kamera
live", "tutup kamera live") ditangani router perintah. Jawaban pertanyaan yang diucapkan ikut dibacakan; pertanyaan yang diketik
hanya ditampilkan. Detail di [ASSISTANT_FEATURES.md](ASSISTANT_FEATURES.md).

## Daftar uji di perangkat

Belum pernah dijalankan; harap dicoba dan dilaporkan:

1. Mulai sesi HEMAT di ruangan terang: status berubah WARMING → WATCHING, keterangan "Yang kulihat" muncul dalam ±20–30 detik.
2. Gerakkan kamera ke objek lain: irisan baru dalam ≤ 20 detik; arahkan ke objek yang sama: tidak ada irisan baru sampai heartbeat.
3. Tutup lensa: status `DARK` dalam 2–3 detik, tidak ada permintaan jaringan (periksa log server: tidak ada baris `live` baru).
4. Tanya "ini apa?" saat irisan sedang berjalan: irisan batal, jawaban datang, keterangan berikutnya memuat konteks pertanyaan.
5. Matikan Camera atau Cloud Processing di tengah sesi: sesi berhenti seketika dengan alasan tampil.
6. Putus jaringan: `BACKOFF` dengan hitung mundur; sambungkan lagi: pulih tanpa menekan apa pun.
7. Tinggalkan layar / tekan Home: kamera berhenti, titik REC padam, sesi dikosongkan.
8. Sesi 10 menit selesai: `SESSION_LIMIT`; *Lanjutkan sesi* meneruskan.
9. Ukur: waktu dari ucapan pertanyaan sampai jawaban, suhu, dan penurunan baterai per 10 menit untuk tiap profil.

## Peta kode

- Murni (diuji unit): `data/live/` — `LiveEngine`, `LiveConfig`, `SceneChangeDetector`, `FrameRing`, `ShortTermMemory`,
  `VisualQuestion`, `FrameGeometry`, `LiveFailures`.
- Perekat Android: `data/live/LiveVisionRepository.kt` (jaringan, coroutine, kondisi baterai/termal),
  `ui/screens/vision/LiveFrameAnalyzer.kt` (CameraX), `ui/screens/vision/LiveVisionScreen.kt` (layar).
- Server: `backend/xnva/xnai/service.py` (`live`), `backend/xnva/api/xnai_api.py`, prompt di `backend/xnva/xnai/prompts.py`,
  tes di `backend/tests/test_live.py`.
