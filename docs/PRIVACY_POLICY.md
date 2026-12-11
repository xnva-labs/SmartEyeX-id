# Kebijakan Privasi SmartEyeX

*Berlaku sejak rilis 0.2.0.* Dokumen ini disusun dari perilaku nyata perangkat lunak dalam repositori ini. Operator layanan wajib meninjaunya dengan penasihat hukum dan melengkapi bagian "Penyedia model AI" dan "Kontak" sesuai kondisi layanan yang benar-benar dijalankan sebelum dipublikasikan di toko aplikasi.

## 1. Siapa yang bertanggung jawab

SmartEyeX adalah perangkat lunak dari **XNVA Labs**. Pihak yang menjalankan server tempat Anda masuk (XNVA Labs untuk layanan resmi, atau organisasi/individu lain untuk instalasi mandiri) adalah **pengendali data** atas data yang diproses di server tersebut. Aplikasi menampilkan alamat server yang Anda pakai (Akun & Server).

## 2. Data apa yang diproses, untuk apa

**Data lokal di ponsel**: profil dan preferensi aplikasi, memori, pengingat, jadwal, kebiasaan, serta isi notifikasi aplikasi lain yang Anda izinkan dibaca melalui Android Notification Access. Memori dan pengingat disimpan terenkripsi menggunakan Android Keystore. Pengingat lokal dijadwalkan dengan AlarmManager; teks pengingat tidak dimasukkan ke dalam Intent alarm. Feed notifikasi dipertahankan di memori proses aplikasi, bukan disimpan sebagai arsip permanen oleh Notification Listener.

**Biometrik dan profil suara (lokal)**: kunci sidik jari dijalankan oleh sistem Android (`BiometricPrompt`); SmartEyeX hanya menerima hasil berhasil atau gagal dan tidak melihat atau menyimpan data biometrik. Kalibrasi suara mengukur nada dan tempo bicara di ponsel dan hanya menyimpan **dua angka** (terenkripsi Android Keystore); rekaman kalibrasi tidak disimpan dan tidak dikirim ke server. Profil suara dapat dihapus di Privacy Control.

**Mode Mic ON (mikrofon ponsel)**: bila Anda menyalakan Mic, layanan latar mendengarkan terus dengan notifikasi permanen sampai dimatikan, dan tidak pernah menyala sendiri. Pendeteksi suara di ponsel memotong ucapan; hanya potongan ucapan (bukan hening) dikirim ke server untuk ditranskripsikan, dan hanya bila Microphone dan Cloud Processing ON. Kata panggil bersifat opsional dan baru dikenali setelah transkripsi, jadi ucapan orang lain, suara televisi, atau musik di dekat ponsel yang terdeteksi sebagai ucapan tetap ikut terkirim untuk ditranskripsikan. Beri tahu orang di sekitar Anda dan matikan Mic di tempat yang membutuhkan privasi.

**Perintah suara dan musik (lokal)**: perintah yang dikenali (putar lagu, volume, balas otomatis, kamera live, jam) dijalankan di ponsel. Judul atau artis lagu yang Anda ucapkan diteruskan ke aplikasi musik pilihan Anda, atau dipakai sebagai kata kunci pada halaman pencarian web (YouTube) yang dibuka di peramban. SmartEyeX tidak mengunduh dan tidak memutar audio sendiri.

**Kamera Live (kamera ponsel)**: bila Anda menyalakannya, kamera diambil sampelnya sekitar sekali per detik, hanya selama layar Kamera Live tampil (tidak ada kamera di latar belakang). Frame disimpan hanya di memori (RAM) ponsel dan dibuang begitu tergeser atau saat berhenti; tidak ada gambar atau video yang ditulis ke penyimpanan ponsel. Hanya saat adegan berubah (atau berkala), 1 sampai 3 gambar kecil dikirim ke server dan diteruskan ke penyedia model, lalu dibuang; server tidak menyimpannya dan hanya mencatat metadata aktivitas (jenis, ukuran, waktu, model). Ringkasan teks dari tiap irisan disimpan di memori ponsel paling lama 10 menit dan dikirim ulang sebagai konteks pada irisan berikutnya. Berlaku hanya bila Camera dan Cloud Processing ON. Orang di sekitar Anda dapat ikut tertangkap; lihat bagian 9.

**Balas otomatis WhatsApp (opsional, mati bawaan)**: hanya bila Anda menyetujui penjelasannya, memilih kontak, dan menyalakannya, SmartEyeX membaca notifikasi WhatsApp dari kontak pilihan Anda saat layar mati dan membalas atas nama Anda, dengan penanda bahwa itu balasan otomatis dari asisten AI. Untuk menyusun balasan, nama kontak, nama Anda, gaya bicara dan catatan yang Anda tulis, serta paling banyak 6 baris terakhir percakapan dengan kontak itu dikirim ke server dan diteruskan ke penyedia model; server tidak menyimpan isinya. Pesan kontak yang bernada krisis dijawab dengan teks bantuan tetap tanpa memanggil model, dan Anda diberi tahu lewat notifikasi. Riwayat di ponsel (paling banyak 50 baris) berisi waktu, nama kontak, dan hasil, tanpa isi pesan; catatan batas menyimpan ID kontak ber-hash dan waktu. Pesan yang ditulis orang lain itu diproses atas nama Anda: pertimbangkan memberi tahu kontak yang Anda pilih, dan periksa aturan setempat.

**Pemeriksa keselamatan dan sapaan (lokal)**: ponsel memeriksa pesan Anda untuk tanda krisis sebelum mengirim apa pun ke jaringan; hasilnya hanya menampilkan balasan bantuan dan nomor layanan. Sapaan setelah lama tidak membuka aplikasi adalah notifikasi lokal; keputusannya memakai waktu terakhir aplikasi dibuka yang disimpan di ponsel, tidak ada data yang dikirim ke server, dan bisa dimatikan di Privacy Control.

**Sinkronisasi Personal (opsional)**: memori dan pengingat hanya dikirim ke server Personal setelah Anda mengaktifkan *Memory Sync* dan server mengonfirmasi persetujuan akun. Sinkronisasi menggunakan HTTPS; isi memori/pengingat dienkripsi saat tersimpan di server. Menonaktifkan persetujuan menghentikan sinkronisasi berikutnya, tetapi tidak otomatis menghapus salinan yang sudah tersimpan di server. Gunakan penghapusan record atau penghapusan akun untuk menghapus salinan server.

**Notifikasi dan balasan**: secara lokal, SmartEyeX dapat membaca nama aplikasi/pengirim/teks notifikasi saat Notification Access aktif dan menjalankan mode Getar/Speak/Dering/Senyap yang Anda pilih. Getar memakai vibrator ponsel; Speak mengubah teks menjadi audio lewat mesin Text-to-Speech Android yang dipilih pengguna lalu mengirim audio ke speaker kacamata; Dering mengirim nada singkat ke speaker kacamata; Senyap tidak menambah sinyal. SmartEyeX tidak mengunggah teks untuk langkah TTS itu sendiri, tetapi mesin TTS Android yang dipilih dapat melakukan pemrosesan jaringan sesuai konfigurasi dan kebijakan penyedianya. Isi notifikasi tidak dikirim ke server hanya karena izin Notification Access aktif. Jika Anda secara eksplisit menekan tombol untuk meminta saran balasan XNAI, nama aplikasi, pengirim, dan isi pesan terpilih dikirim ke server hanya ketika Cloud Processing diaktifkan; server meneruskan permintaan ke penyedia model yang dikonfigurasi operator. Saran hanya ditampilkan sebagai draft. Pengiriman pesan ke aplikasi asal memerlukan konfirmasi terpisah (kecuali balas otomatis yang Anda nyalakan sendiri, lihat di atas) dan menggunakan tindakan `RemoteInput` yang disediakan notifikasi asal; fitur ini hanya berlaku untuk notifikasi yang masih aktif dan menyediakan free-form reply action. Dikte suara menggunakan layanan pengenalan suara Android yang tersedia pada perangkat; penyedia dan kebijakan pemrosesannya mengikuti konfigurasi Android/layanan tersebut, bukan dikendalikan SmartEyeX.

**Saat Anda masuk ke server**

| Data | Tujuan | Catatan |
|---|---|---|
| Email, nama, hash password (scrypt), waktu pembuatan | Akun dan autentikasi | password tidak pernah disimpan dalam bentuk asli |
| Sesi: label perangkat, waktu | Menjaga Anda tetap masuk, pencabutan sesi | |
| Peristiwa keamanan (masuk, ganti password, perubahan privasi, ekspor) | Keamanan akun, transparansi | Personal: alamat IP dipotong (/24 atau /48) |
| Pengaturan privasi sisi server (Cloud Processing, retensi) | Menegakkan izin Anda di server | default: mati |
| Pesan ke XNAI, riwayat singkat percakapan, ringkasan profil/preferensi | Menjawab pertanyaan | **hanya bila Cloud Processing ON**; tidak disimpan di server |
| Foto dari kamera (ponsel atau kacamata) | Deskripsi/pembacaan teks | **hanya bila Camera dan Cloud Processing ON**; EXIF dibuang; tidak disimpan |
| Gambar dari Kamera Live (1–3 gambar kecil per irisan) dan ringkasan teks sebelumnya | Analisis berkelanjutan atas apa yang terlihat | **hanya bila Camera dan Cloud Processing ON dan layar Kamera Live tampil**; diteruskan ke penyedia model lalu dibuang; tidak disimpan di server; hanya metadata aktivitas yang dicatat |
| Pesan WhatsApp dari kontak pilihan Anda (nama kontak, paling banyak 6 baris terakhir), serta nama, gaya, dan catatan yang Anda tulis | Membuat balasan otomatis | **hanya bila balas otomatis dinyalakan oleh Anda dan Cloud Processing ON**; diteruskan ke penyedia model; tidak disimpan di server; pesan bernada krisis dijawab tanpa model |
| Rekaman suara dari kacamata atau mikrofon ponsel (mode Mic ON: potongan ucapan, bukan hening) | Transkripsi | **hanya bila Microphone dan Cloud Processing ON**; tidak disimpan oleh server; dapat memuat ucapan orang di sekitar |
| Pesan yang mengandung tanda krisis | Balasan bantuan | server menjawab dengan teks tetap tanpa memanggil model dan tanpa mencatat aktivitas AI; isi pesan tidak disimpan oleh modul keselamatan |
| Teks untuk diterjemahkan | Terjemahan | hanya bila Translation diizinkan oleh kebijakan sesi (Education) dan Cloud Processing ON; tidak disimpan oleh Education API |
| Memori/pengingat Personal | Sinkronisasi lintas perangkat | hanya setelah Memory Sync ON; dienkripsi saat tersimpan di server; opt-out menghentikan sinkronisasi berikutnya tetapi bukan penghapusan data yang sudah tersimpan |
| Isi notifikasi terpilih (aplikasi, pengirim, pesan) | Saran balasan | hanya setelah tindakan eksplisit pengguna dan Cloud Processing ON; diteruskan ke penyedia XNAI; draft tidak dikirim otomatis |
| Metadata penggunaan AI (waktu, jenis, ukuran, nama model) | Kuota, transparansi aktivitas AI, pencegahan penyalahgunaan | Personal: dapat Anda lihat di aplikasi/API; masa simpan dapat Anda atur (bawaan 90 hari) |
| Data kacamata: ID perangkat, nama, versi firmware, level baterai, terakhir terlihat; secret pairing (terenkripsi) | Pairing, status | |
| Log server standar (waktu, alamat IP, jalur, kode status) | Keamanan dan operasional | dikelola operator; periode simpan ditetapkan operator |

**Akun Enterprise** menambahkan: nama, email kerja, peran, divisi; data kerja yang Anda atau tim masukkan (tugas, komentar, pengumuman, catatan rapat, dokumen knowledge base — terenkripsi di server); catatan audit tindakan administratif (siapa, apa, kapan, alamat IP); jumlah permintaan AI per divisi per hari (tanpa isi dan tanpa nama). Organisasi **tidak** menerima isi percakapan AI Anda, gambar, atau suara. Halaman *Wawasan → Transparansi data* di aplikasi menyatakan apa yang dikumpulkan dan tidak dikumpulkan; administrator organisasi dapat melihat data kerja organisasi sesuai peran.

## 3. Penyedia model AI

Untuk menjawab, server meneruskan teks, gambar yang sudah dibersihkan metadata-nya, atau audio yang diperlukan ke **penyedia model yang dikonfigurasi operator** (variabel `XNAI_PROVIDER`). Penyedia memproses data sesuai kebijakannya sendiri dan dapat berada di luar Indonesia. *Operator mencantumkan nama penyedia, lokasi pemrosesan, dan tautan kebijakannya di halaman informasi layanan.* Server tidak menyimpan isi permintaan tersebut.

## 4. Dasar dan izin

Pemrosesan untuk AI di cloud berdasar **persetujuan Anda** (tombol Cloud Processing, Camera, Microphone, dan Memory Sync; dapat dimatikan kapan saja. Cloud Processing dan Memory Sync diverifikasi dan ditegakkan lagi oleh server). Akses Notification Listener sendiri harus diaktifkan pengguna di Settings Android; isi notifikasi tidak dikirim ke XNAI sebelum pengguna secara khusus meminta saran balasan. Pengecualiannya adalah balas otomatis, yang hanya berjalan setelah Anda menyetujui penjelasannya, memilih kontak, dan menyalakannya (mati sendiri sesuai durasi). Pemrosesan akun Enterprise berdasar hubungan kerja/perjanjian dengan organisasi Anda.

## 5. Masa simpan

Sesi: sampai kedaluwarsa (30 hari sejak aktivitas terakhir) atau dicabut. Peristiwa keamanan akun Personal: 365 hari. Metadata aktivitas AI Personal: 90 hari atau sesuai pengaturan Anda. Notifikasi: 90 hari. Riwayat balas otomatis di ponsel: 50 baris terakhir atau sampai Anda menghapusnya. Ingatan jangka pendek Kamera Live: di RAM ponsel, paling lama 10 menit, hilang saat sesi berhenti. Catatan audit organisasi: menurut kebijakan organisasi (bawaan 365 hari, minimum 90). Penghapusan akun menghapus datanya dan kunci enkripsinya seketika; salinan di cadangan operator hilang saat cadangan itu dihapus sesuai kebijakan operator.

## 6. Hak Anda

Akses dan salinan data (**Ekspor**: `GET /v1/personal/export`), perbaikan profil, **penghapusan akun** (Akun & Server → Hapus akun), menarik persetujuan (matikan Cloud Processing/Camera/Microphone/Memory Sync), mencabut Notification Access melalui Settings Android, keberatan, dan mengajukan keluhan ke lembaga pelindung data pribadi yang berwenang. Untuk akun Enterprise, hubungi administrator organisasi Anda.

## 7. Keamanan

Enkripsi saat transit (HTTPS) dan saat tersimpan (AES-256-GCM); kunci per pengguna/organisasi; kontrol akses berbasis peran; pemisahan Personal dan Enterprise; jejak audit antipemalsuan; token di ponsel terenkripsi Android Keystore. Tidak ada sistem yang sepenuhnya kebal; lihat [SECURITY.md](../SECURITY.md).

## 8. Anak-anak

Pengguna di bawah 18 tahun memerlukan persetujuan orang tua/wali. SmartEyeX tidak sengaja mengumpulkan data anak tanpa persetujuan tersebut; hubungi kami untuk menghapusnya.

## 9. Merekam orang lain

Kacamata dapat mengambil gambar dan suara di sekitar Anda. LED kamera menyala saat gambar diambil dan **tidak boleh ditutup**. Kamera Live pada ponsel juga menganalisis apa yang tertangkap kamera, termasuk orang di sekitar Anda, dan balas otomatis memproses pesan orang lain yang menulis kepada Anda. Jangan menyalakan Kamera Live di tempat pribadi atau di depan orang yang berhak menolak. Anda bertanggung jawab mematuhi hukum setempat dan menghormati privasi orang lain (lihat Ketentuan Layanan).

## 10. Perubahan dan kontak

Perubahan material diumumkan di aplikasi/repositori. Pertanyaan privasi: buka *Issue* di repositori proyek (tanpa data pribadi) atau gunakan kontak resmi XNVA Labs yang tercantum pada halaman toko aplikasi dan situs resmi.
