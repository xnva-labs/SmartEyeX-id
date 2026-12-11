# Educational Mode — integrasi dan validasi

## Arsitektur

Educational Mode menggunakan API Personal `/v1/education/*`. Guru memiliki kelas dan sesi; siswa harus terdaftar pada roster kelas sebelum dapat membaca sesi atau mengirim progres. Semua operasi membaca/menulis diperiksa terhadap pemilik kelas, keanggotaan kelas, status sesi, dan kebijakan sesi di server.

Fitur yang tersedia di source:

- Kelas dan roster: create/list kelas, tambahkan siswa berdasarkan akun Personal aktif, lihat dan keluarkan siswa.
- Sesi: materi, durasi 1–360 menit, kebijakan lockdown/tutor/quiz/translation, akhir sesi dan expiry yang dipersistenkan pada akses API.
- Progres: siswa mengirim status penyelesaian materi; guru membaca agregat per siswa.
- Kuis: guru membuat soal pilihan ganda; judul, soal, serta answer key disimpan terenkripsi dengan kunci guru; siswa tidak pernah menerima answer key; backend memvalidasi jawaban dan menghitung nilai.
- Tutor privat: memeriksa policy sesi dan consent Cloud Processing siswa; prompt adaptif menggunakan status penyelesaian materi serta skor kuis terakhir; percakapan tidak disimpan sebagai riwayat oleh Education API.
- Terjemahan: tunduk pada policy translation + lockdown, dan XNAI service menegakkan Cloud Processing consent.
- Audit: create class, roster change, start/end/expiry session, policy change, progress, quiz create/submit, tutor usage, dan device policy acknowledgement.

## Lockdown Android

Server menyimpan policy lockdown sebagai instruksi kelas, bukan bukti bahwa Android sudah terkunci. System-wide kiosk/Lock Task Mode hanya dapat diaktifkan ketika aplikasi benar-benar diprovisikan sebagai Android Device Owner. Device Admin biasa tidak cukup. Pada perangkat non-Device Owner, aplikasi hanya membatasi navigasi di dalam aplikasi; pengguna masih dapat memakai Home/Settings/launcher sesuai kemampuan OS.

### Provisioning untuk perangkat uji khusus

> Peringatan: perintah Device Owner umumnya hanya berhasil pada perangkat belum diprovisikan / setelah factory reset. Jangan jalankan pada ponsel utama berisi data pribadi. Proses ini dapat mengharuskan wipe perangkat.

1. Build dan install APK debug/release kandidat yang sudah ditandatangani sesuai rencana uji.
2. Pada perangkat uji kosong, aktifkan USB debugging dan pastikan tidak ada akun/profil yang membuat provisioning tidak memenuhi syarat.
3. Jalankan dari host:

   ```bash
   adb shell dpm set-device-owner com.xnvalabs.smarteyex/.data.education.EducationDeviceAdminReceiver
   ```

4. Verifikasi status Device Owner lewat `adb shell dumpsys device_policy`.
5. Login sebagai siswa, bergabung dengan kelas, lalu minta guru memulai sesi dengan lockdown aktif. Pastikan aplikasi masuk Lock Task Mode; uji tombol Home, overview, status bar, notifikasi, dan Settings sesuai kebijakan OS.
6. Akhiri sesi dari akun guru dan pastikan Lock Task Mode dilepas. Uji juga expiry ketika aplikasi berada di foreground dan ketika koneksi terputus.
7. Catat hasil, versi Android, build fingerprint, model perangkat, dan log sistem. Penghapusan Device Owner/rollback harus mengikuti prosedur provisioning perangkat uji; factory reset mungkin diperlukan.

## Tes API dan keamanan

Jalankan pada environment yang memiliki dependency dari `backend/requirements-dev.txt`:

```bash
cd backend
python -m unittest tests.test_education tests.test_personal tests.test_openapi
```

Uji wajib sebelum rilis:

- akun di luar kelas tidak dapat membaca sesi, mengirim progress, submit quiz, atau memakai tutor;
- guru lain tidak dapat mengubah kelas/sesi;
- quiz endpoint tidak mengembalikan `answer_key` atau `correct_index` kepada siswa;
- quiz policy OFF menolak pembuatan/pengiriman;
- tutor menolak policy OFF atau Cloud Processing consent OFF;
- translation menolak policy OFF, lockdown OFF, atau Cloud Processing consent OFF;
- durasi mengakhiri sesi dan tidak membiarkan sesi lama memblokir sesi baru;
- klaim Device Owner dari klien tidak pernah diperlakukan server sebagai bukti lockdown OS.

Status saat audit: source/backend tests sudah didefinisikan, tetapi runtime Flask, Android build, dan pengujian perangkat belum dapat dijalankan dalam lingkungan audit yang tersedia. Jangan mengklaim Educational Mode siap produksi sebelum seluruh tes ini lulus.
