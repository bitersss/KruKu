# Verifikasi Kompilasi KruKu (Android)

Tanggal: 2026-12-03

## Hasil
Seluruh 20 berkas Kotlin aplikasi terkompilasi **bersih: 0 eror, 0 peringatan**, menghasilkan 202 berkas `.class`.

## Metode (dan kenapa bukan Gradle)
Gradle tidak dapat berjalan di lingkungan kerja Muse: koneksi TCP loopback antar-proses Java dicegat oleh sandbox (terbukti dengan uji byte mentah — klien Java yang menghubungi port tertutup pun "berhasil" tersambung dan menerima byte asing `109`, dan uji server/klien Java di 127.0.0.1 gagal sementara Python berhasil). Akibatnya daemon Gradle tidak pernah bisa berbicara dengan kliennya (`DaemonConnectionException: Could not receive a message from the daemon` / `Unexpected type tag 109`). Ini murni batasan lingkungan sandbox, bukan cacat proyek — di mesin pengembang/Android Studio biasa, Gradle berjalan normal.

Sebagai gantinya, verifikasi dilakukan dengan jalur manual satu-proses:
1. JDK Temurin 17 + Android SDK (platform android-35, build-tools 35.0.0) dipasang manual dari tarball/zip resmi (apt & sdkmanager Java sama-sama gagal karena intersepsi jaringan Java; unduhan dilakukan dengan curl).
2. 109 dependensi (sesuai `app/build.gradle.kts`, BOM Compose 2024.12.01) diunduh dengan resolver POM berbasis curl (`~/workspace/kruku/toolchain/resolve/resolve.py`) karena transport Java Maven juga terinterceptasi.
3. Kompilasi dengan compiler Kotlin embeddable 2.0.21 (satu proses JVM) + plugin Compose embeddable 2.0.21, classpath = `android.jar` + `classes.jar` dari semua AAR + semua JAR, target JVM 17.

Satu peringatan deprecation yang ditemukan (`Icons.Outlined.Send`) sudah diperbaiki menjadi `Icons.AutoMirrored.Outlined.Send` dan kompilasi ulang tetap bersih.

## Yang belum dibuktikan jalur ini
Pengemasan APK penuh (proses sumber daya AAPT2, dexing, penandatanganan) dan pemasangan di HP — itu tetap langkah pertama saat proyek dibuka di Android Studio / mesin build biasa, termasuk membangkitkan `gradle-wrapper.jar` yang memang belum ada di repo.
