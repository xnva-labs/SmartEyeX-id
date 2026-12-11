# Tanda tangan APK di CI

## Masalah

`app/build.gradle.kts` hanya mendefinisikan penandatanganan untuk build **release** (dan hanya bila `KEYSTORE_PATH` diisi).
Build **debug** memakai debug keystore bawaan Android (`~/.android/debug.keystore`). Runner GitHub adalah mesin baru di setiap
run, sehingga keystore itu dibuat ulang dan setiap APK debug punya tanda tangan berbeda.

Akibatnya:

- APK dari run berikutnya tidak bisa dipasang sebagai update di atas yang sebelumnya (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
- Uninstall menghapus data lokal aplikasi (memori, pengingat, data biometrik lokal). Kunci Keystore ikut hilang.

## Perbaikan

`.github/workflows/android.yml` memulihkan debug keystore tetap dari GitHub Secret `DEBUG_KEYSTORE_BASE64` sebelum build.
Keystore **tidak** disimpan di repo (aturan repo: tidak ada keystore atau kata sandi di repo).

### Langkah satu kali

1. Buat keystore (di Termux perlu `pkg install openjdk-17`):

   ```bash
   keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
     -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
     -dname "CN=Android Debug,O=Android,C=US"
   base64 -w0 debug.keystore
   ```

   Kata sandi `android` dan alias `androiddebugkey` adalah nilai bawaan yang diharapkan Android Gradle Plugin untuk debug keystore.
2. Di GitHub: Settings, Secrets and variables, Actions, New repository secret.
   Nama: `DEBUG_KEYSTORE_BASE64`. Isi: keluaran `base64 -w0` di atas.
3. Simpan `debug.keystore` di tempat aman di luar repo. Jangan commit.
4. **Pindah ke kunci tetap butuh satu kali uninstall** aplikasi lama. Pastikan data penting sudah tersinkron ke server atau
   diekspor dulu (`GET /v1/personal/export`).

### Cara memeriksa

Run CI mencetak sidik jari sertifikat (`SHA256`) di langkah "Show signing certificate fingerprint". Dua run berurutan harus
menampilkan sidik jari yang sama. Jika berbeda, secret belum terbaca (lihat peringatan di langkah "Restore fixed debug keystore").

## Rilis

`release.yml` memakai keystore rilis sendiri (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). Jangan memakai
debug keystore untuk rilis.
