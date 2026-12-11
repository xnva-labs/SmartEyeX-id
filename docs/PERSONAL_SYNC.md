# Personal Memory and Reminder Sync

## Behavior

- Sync hanya untuk akun Personal yang sedang login dan hanya setelah `memory_sync` consent dikonfirmasi server lewat `PUT /v1/personal/privacy`.
- `cloud_processing` dan `memory_sync` adalah consent yang scope-nya per akun di server. Saat login aplikasi hanya menarik consent milik akun tersebut; toggle lokal dari sesi/perangkat/akun sebelumnya tidak pernah dikirim sebagai opt-in otomatis. Ketika masuk ke akun Personal baru, state lokal sementara diset OFF sampai GET consent server berhasil; kegagalan jaringan bersifat fail-closed. Perubahan toggle Cloud Processing dikirim setelah tindakan pengguna dan UI diselaraskan kembali dengan jawaban server jika request gagal.
- Memory dan Reminder disimpan lokal dengan AES-GCM Android Keystore dan AAD terpisah. Migrasi Reminder dari JSON plaintext lama dilakukan saat init; jika decrypt/validasi gagal, blob lama tidak ditimpa dan write/sync dihentikan sampai dipulihkan. AlarmManager `PendingIntent` hanya membawa ID lokal opaque; judul diambil dari repository terenkripsi ketika receiver berjalan.
- Reminder mendukung recurrence sekali, harian, mingguan, dan bulanan. Ketika exact-alarm access tidak tersedia, aplikasi mencoba `setAndAllowWhileIdle`; keberhasilan/failure alarm ditampilkan terpisah dari status storage.
- Sinkronisasi dua arah menggunakan endpoint `/v1/personal/memory/sync` dan `/v1/personal/reminders/sync`, cursor terpisah per akun, timestamp yang dikoreksi terhadap waktu server, dan merge last-write-wins.
- Penghapusan lokal direpresentasikan sebagai tombstone terenkripsi sampai server mengakui perubahan.
- Jika Memory lokal dimatikan, record hidup tidak diunggah; tombstone masih dapat dikirim agar permintaan penghapusan tidak tertahan.
- Perangkat diikat ke identitas Personal pertama yang menyetujui sync. Jika histori cursor dari rilis lama menunjuk lebih dari satu akun atau ID akun berbeda, sinkronisasi ditolak. Ini mencegah cache lokal perangkat tercampur lintas akun. Data lokal tidak dihapus.
- Mengubah consent ke OFF menghentikan sync baru. Data cloud yang sudah tersimpan tidak dihapus otomatis; gunakan penghapusan data akun/record dari mekanisme server untuk menghapus salinan cloud.
- Saat ini sync berjalan sesudah perubahan lokal saat aplikasi hidup, saat aplikasi kembali foreground, dan melalui tombol manual. Tidak ada periodic WorkManager job pada increment ini; jangan menjanjikan background sync jika proses aplikasi tidak berjalan.

## Validasi yang diperlukan

1. Login Personal A pada perangkat A dan B, opt-in di keduanya, buat/edit/hapus record pada masing-masing perangkat, lalu verifikasi merge pada kedua arah.
2. Uji konflik edit serentak dengan jam perangkat berbeda; server time offset harus mempertahankan timestamp yang benar.
3. Uji tombstone delete dan pastikan record tidak muncul kembali setelah sync dua arah.
4. Uji Memory OFF: live memory tidak terunggah, tombstone masih diproses; Reminder mengikuti sync consent server.
5. Uji opt-out: tidak ada panggilan sinkronisasi selanjutnya dan salinan server tetap ada.
6. Uji logout/login akun Personal B pada perangkat A: sync harus diblokir jika perangkat sudah terikat ke A; tidak boleh mengunggah cache lokal A ke B.
7. Uji migrasi instalasi sebelumnya: cursor tunggal mengikat ulang pemiliknya; beberapa cursor akun menyebabkan fail-closed.
8. Uji offline/reconnect, HTTP 401/403/429/5xx, dan kondisi server unavailable.

Status saat audit: source integration tersedia; unit/instrumentation tests Android, kompilasi Gradle, dan uji dua perangkat nyata belum dapat dijalankan dalam lingkungan audit ini.
