# Panduan Fase 1 — Lookup Geolokasi IP (`petaip`)

Panduan ini membawa aplikasi kosong dari Fase 0 menjadi REST API aktif dengan satu endpoint `GET /api/v1/lookup/{ip}` yang membaca database DB-IP City Lite (`.mmdb`) secara langsung.

Struktur akhir yang akan kamu buat di bawah `src/main/java/com/ibnumardini/petaip/`:

```text
com.ibnumardini.petaip
├── PetaipApplication.java        (sudah ada)
├── config/
│   └── GeoIpConfig.java          (Langkah 3)
├── dto/
│   └── IpLocationResponse.java   (Langkah 2)
├── service/
│   └── IpLookupService.java      (Langkah 4)
└── controller/
    └── IpLookupController.java   (Langkah 5)
```

---

## Persiapan: Ekstrak File MMDB

**Apa yang dilakukan:**

Di folder `dbip/` saat ini file masih terkompresi (`.mmdb.gz`). Ekstrak file City Lite terlebih dahulu dari root proyek:

```bash
gunzip -k dbip/dbip-city-lite-2026-12.mmdb.gz
```

Flag `-k` (`--keep`) menjaga file `.gz` aslinya tetap ada sebagai cadangan.

**Kenapa dilakukan begitu:**

Library MaxMind `DatabaseReader` ketika diberi objek `File` akan membuka file `.mmdb` mentah secara langsung (menggunakan *memory-mapped file* atau *random access*) agar pencarian IP sangat cepat dan hemat RAM. Library ini **tidak** otomatis mendekompresi file `.gz`.

**Kriteria selesai:**

- Di folder `dbip/` sekarang ada file `dbip-city-lite-2026-12.mmdb` (ukurannya jauh lebih besar daripada versi `.gz`).

---

## Langkah 1: Tambah Dependency GeoIP2 di `pom.xml`

**Apa yang dilakukan:**

1. Buka [Maven Central (`com.maxmind.geoip2:geoip2`)](https://central.sonatype.com/artifact/com.maxmind.geoip2/geoip2) untuk mencari versi stabil terbaru dari library resmi MaxMind GeoIP2 (catat nomor versi terbaru yang bukan beta/RC, misalnya seri `5.x.x`).
2. Buka `pom.xml` dan tambahkan blok `<dependency>` berikut di dalam tag `<dependencies>`:

   ```xml
   <dependency>
       <groupId>com.maxmind.geoip2</groupId>
       <artifactId>geoip2</artifactId>
       <version>GANTI_DENGAN_VERSI_TERBARU</version>
   </dependency>
   ```

3. Unduh dependency dan pastikan proyek tetap bisa dikompilasi:

   ```bash
   ./mvnw compile
   ```

**Kenapa dilakukan begitu:**

Spring Boot mengelola versi untuk library ekosistem Spring (seperti `spring-boot-starter-webmvc`, yang di Spring Boot 4.x adalah nama baru dari `spring-boot-starter-web` di versi 2/3) lewat `<parent>`. Karena `com.maxmind.geoip2:geoip2` adalah library pihak ketiga di luar manajemen Spring Boot, kamu wajib menuliskan tag `<version>` secara eksplisit.

**Kriteria selesai:**

- Perintah `./mvnw compile` berakhir dengan `BUILD SUCCESS` tanpa error resolusi dependency.

---

## Langkah 2: Buat DTO Response dengan Java `record`

**Apa yang dilakukan:**

Buat file baru `src/main/java/com/ibnumardini/petaip/dto/IpLocationResponse.java`:

```java
package com.ibnumardini.petaip.dto;

public record IpLocationResponse(
        String ip,
        String countryCode,
        String countryName,
        String city
) {
}
```

**Kenapa dilakukan begitu:**

- **DTO (Data Transfer Object)** adalah objek sederhana untuk membawa data keluar sebagai respons JSON. Kamu tidak perlu mengekspos langsung objek internal milik library MaxMind (`CityResponse`) ke klien API.
- **Java `record`** (fitur modern sejak Java 16, standar di Java 21) otomatis membuat constructor, getter (`ip()`, `countryCode()`, dll.), `equals()`, `hashCode()`, dan `toString()`, serta bersifat *immutable* (tidak bisa diubah setelah dibuat). Ini menggantikan boilerplate class biasa maupun Lombok.
- **Serialisasi JSON di Spring Boot 4.x:** Spring Boot 4 menggunakan Jackson 3 sebagai serializer default (berpindah dari Jackson 2 di Spring Boot 2/3), dan Jackson sudah mendukung Java `record` secara bawaan. Nama field di `record` otomatis menjadi key JSON (`ip`, `countryCode`, `countryName`, `city`).

**Kriteria selesai:**

- File `IpLocationResponse.java` tersimpan di package `com.ibnumardini.petaip.dto` dan `./mvnw compile` sukses.

---

## Langkah 3: Daftarkan `DatabaseReader` sebagai Spring Bean

**Apa yang dilakukan:**

Buat file baru `src/main/java/com/ibnumardini/petaip/config/GeoIpConfig.java`:

```java
package com.ibnumardini.petaip.config;

import com.maxmind.geoip2.DatabaseReader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;
import java.io.IOException;

@Configuration
public class GeoIpConfig {

    @Bean
    public DatabaseReader cityDatabaseReader() throws IOException {
        File database = new File("dbip/dbip-city-lite-2026-12.mmdb");
        return new DatabaseReader.Builder(database).build();
    }
}
```

> Path file masih di-hardcode di sini sesuai lingkup Fase 1. Nanti di Fase 3 path ini akan dipindahkan ke `application.yaml`.

**Kenapa dilakukan begitu:**

- **Konsep Spring Container & Bean:** Spring mengelola objek-objek penting di dalam sebuah wadah bernama *Application Context* (IoC Container). Objek yang dikelola Spring disebut **Bean**.
- **`@Configuration` & `@Bean`:** Kita tidak bisa menempelkan anotasi Spring ke dalam class `DatabaseReader` karena class itu milik library pihak ketiga (MaxMind). Solusinya, buat class beranotasi `@Configuration` lalu buat method beranotasi `@Bean` yang mengembalikan instance `DatabaseReader`.
- **Singleton secara default:** Secara default, Spring hanya menjalankan method `cityDatabaseReader()` **satu kali** saat aplikasi menyala, lalu menyimpan instance-nya untuk dipakai bersama oleh semua request. Ini krusial karena membuka file MMDB berulang kali di setiap request akan sangat lambat dan memboroskan memori. `DatabaseReader` dari MaxMind sendiri sudah *thread-safe* (aman dipakai banyak request bersamaan).
- **Penutupan otomatis:** Karena `DatabaseReader` mengimplementasikan `java.io.Closeable`, Spring otomatis memanggil `close()` saat aplikasi dimatikan agar resource file dilepas dengan bersih.

**Kriteria selesai:**

- File `GeoIpConfig.java` tersimpan di `com.ibnumardini.petaip.config`.
- Saat kamu jalankan `./mvnw spring-boot:run`, aplikasi tetap menyala tanpa error `NoSuchFileException` atau `FileNotFoundException`. (Hentikan dengan `Ctrl+C` setelah memastikan startup sukses.)

---

## Langkah 4: Buat `IpLookupService`

**Apa yang dilakukan:**

Buat file baru `src/main/java/com/ibnumardini/petaip/service/IpLookupService.java`:

```java
package com.ibnumardini.petaip.service;

import com.ibnumardini.petaip.dto.IpLocationResponse;
import com.maxmind.geoip2.DatabaseReader;
import com.maxmind.geoip2.exception.GeoIp2Exception;
import com.maxmind.geoip2.model.CityResponse;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.InetAddress;

@Service
public class IpLookupService {

    private final DatabaseReader cityDatabaseReader;

    public IpLookupService(DatabaseReader cityDatabaseReader) {
        this.cityDatabaseReader = cityDatabaseReader;
    }

    public IpLocationResponse lookup(String ip) throws IOException, GeoIp2Exception {
        InetAddress ipAddress = InetAddress.getByName(ip);
        CityResponse response = cityDatabaseReader.city(ipAddress);

        return new IpLocationResponse(
                ip,
                response.country().isoCode(),
                response.country().name(),
                response.city().name()
        );
    }
}
```

> **Catatan versi GeoIP2:** Mulai **GeoIP2 Java 5.0+**, MaxMind mengubah model respons menjadi Java `record`, sehingga pemanggilannya memakai `response.country().isoCode()`, `response.country().name()`, dan `response.city().name()`. Jika di Maven Central kamu memasang versi **4.x**, method-nya masih memakai awalan `get` (`response.getCountry().getIsoCode()`, `response.getCountry().getName()`, `response.getCity().getName()`).

**Kenapa dilakukan begitu:**

- **`@Service`:** Memberi tahu Spring bahwa class ini adalah lapisan *business logic* sekaligus mendaftarkannya sebagai Bean secara otomatis (lewat *component scanning* yang dipicu `@SpringBootApplication` di `PetaipApplication.java`).
- **Dependency Injection lewat Constructor:** `IpLookupService` tidak membuat `new DatabaseReader(...)` sendiri, melainkan memintanya lewat parameter constructor. Spring melihat ada Bean bertipe `DatabaseReader` (dari `GeoIpConfig`) dan otomatis menyuntikkannya saat membuat `IpLookupService`.
  - Karena hanya ada **satu** constructor, Spring tidak memerlukan anotasi `@Autowired` (gaya lama dengan `@Autowired` di field sudah tidak direkomendasikan).
  - Field bisa ditandai `final` sehingga dependensi dijamin ada sejak objek dibuat dan lebih mudah diuji.
- **Error handling sementara:** `throws IOException, GeoIp2Exception` dibiarkan mengalir dulu ke atas sesuai lingkup Fase 1. Nanti di Fase 2 kita akan menangkap dan menerjemahkannya ke kode status HTTP yang tepat (`400`, `404`, dll.).

**Kriteria selesai:**

- File `IpLookupService.java` tersimpan di `com.ibnumardini.petaip.service` dan `./mvnw compile` menghasilkan `BUILD SUCCESS`.

---

## Langkah 5: Buat `IpLookupController`

**Apa yang dilakukan:**

Buat file baru `src/main/java/com/ibnumardini/petaip/controller/IpLookupController.java`:

```java
package com.ibnumardini.petaip.controller;

import com.ibnumardini.petaip.dto.IpLocationResponse;
import com.ibnumardini.petaip.service.IpLookupService;
import com.maxmind.geoip2.exception.GeoIp2Exception;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/lookup")
public class IpLookupController {

    private final IpLookupService ipLookupService;

    public IpLookupController(IpLookupService ipLookupService) {
        this.ipLookupService = ipLookupService;
    }

    @GetMapping("/{ip}")
    public IpLocationResponse lookup(@PathVariable String ip) throws IOException, GeoIp2Exception {
        return ipLookupService.lookup(ip);
    }
}
```

**Kenapa dilakukan begitu:**

- **`@RestController`:** Gabungan dari `@Controller` + `@ResponseBody`. Artinya class ini menangani request HTTP, dan nilai kembalian method-nya (`IpLocationResponse`) langsung diubah menjadi JSON oleh Spring (bukan mencari file tampilan HTML).
- **`@RequestMapping("/api/v1/lookup")` + `@GetMapping("/{ip}")`:** Memetakan HTTP `GET` ke path `/api/v1/lookup/{ip}`. Bagian `{ip}` adalah placeholder dinamis di URL.
- **`@PathVariable String ip`:** Mengambil nilai dari segmen `{ip}` di URL lalu memasukkannya ke parameter `ip`. Contoh: request ke `/api/v1/lookup/8.8.8.8` akan mengisi `ip` dengan `"8.8.8.8"`.
- **Pemisahan tanggung jawab (Controller vs Service):** Controller hanya mengurus urusan HTTP (URL, parameter, respons). Logika pencarian IP tetap ada di `IpLookupService`.

**Kriteria selesai:**

- File `IpLookupController.java` tersimpan di `com.ibnumardini.petaip.controller` dan `./mvnw compile` sukses.

---

## Langkah 6: Jalankan Aplikasi & Uji Endpoint

**Apa yang dilakukan:**

1. Jalankan server dari root proyek:

   ```bash
   ./mvnw spring-boot:run
   ```

   Tunggu sampai muncul log bahwa Tomcat berjalan di port `8080`.

2. Buka terminal lain dan uji dengan `curl` (atau buka langsung URL-nya di browser):

   ```bash
   # DNS Google (IPv4)
   curl -i http://localhost:8080/api/v1/lookup/8.8.8.8

   # DNS Cloudflare (IPv4)
   curl -i http://localhost:8080/api/v1/lookup/1.1.1.1

   # Contoh IP publik di Indonesia (atau cek IP publikmu sendiri via https://api.ipify.org)
   curl -i http://localhost:8080/api/v1/lookup/202.134.1.10
   ```

**Contoh output yang diharapkan:**

Status HTTP `200 OK` dengan header `Content-Type: application/json` dan body JSON seperti berikut (isi `city` bisa sedikit berbeda tergantung pembaruan data DB-IP Lite, atau `null` jika database hanya tahu negaranya):

```json
{
  "ip": "8.8.8.8",
  "countryCode": "US",
  "countryName": "United States",
  "city": "Mountain View"
}
```

**Kriteria selesai:**

- Request ke `/api/v1/lookup/8.8.8.8` dan `/api/v1/lookup/1.1.1.1` mengembalikan HTTP `200 OK` dengan JSON valid berisi 4 field: `ip`, `countryCode`, `countryName`, dan `city`.
- Tidak ada stack trace error di terminal server saat lookup IP publik valid.

---

## Coba Sendiri

Setelah semua langkah di atas berjalan, coba 3 eksperimen kecil ini sendiri:

1. **Cek IPv6:** Coba panggil endpoint dengan alamat IPv6 publik Google (`2001:4860:4860::8888`). Apakah endpoint langsung bekerja, atau ada yang aneh dengan cara URL mem-parsing tanda titik dua (`:`)?
2. **Amati respons IP yang tidak ada di database:** Coba panggil endpoint dengan `127.0.0.1` dan dengan string acak seperti `bukan-ip`. Perhatikan kode status HTTP yang dikembalikan Spring saat ini dan pesan error yang muncul di log terminal — catat keduanya sebagai bekal untuk Fase 2.
3. **Tambah satu field baru dari `CityResponse`:** Cek method apa saja yang tersedia di `response.location()` (misalnya lintang/bujur atau zona waktu) lewat auto-complete IDE, lalu coba tampilkan satu field tambahan tersebut di `IpLocationResponse`. (Kamu bisa mengembalikannya lagi ke 4 field awal setelah mencoba agar tetap sesuai spesifikasi.)

---

## Masalah Umum

| Gejala / Error | Kemungkinan Penyebab | Cara Mengecek / Mengatasi |
| :--- | :--- | :--- |
| `InvalidDatabaseException` saat startup | File yang diberikan ke `DatabaseReader` masih berupa `.mmdb.gz` (belum diekstrak) atau file rusak. | Pastikan path mengarah ke `dbip/dbip-city-lite-2026-12.mmdb`, bukan `.mmdb.gz`. |
| `NoSuchFileException: dbip/dbip-city-lite-2026-12.mmdb` | File belum diekstrak, nama file berbeda, atau aplikasi dijalankan bukan dari root folder proyek (`petaip/`). | Jalankan `./mvnw spring-boot:run` dari direktori root yang sejajar dengan folder `dbip/`, lalu cek nama persis file dengan `ls dbip/`. |
| Error kompilasi: `cannot find symbol: method country()` | Versi `geoip2` yang kamu pasang di `pom.xml` adalah versi `4.x` (bukan `5.x`). | Naikkan ke versi `5.x` terbaru di Maven Central, atau ganti ke `getCountry().getIsoCode()`, `getCountry().getName()`, `getCity().getName()`. |
| HTTP `500` dengan `AddressNotFoundException` | IP yang kamu uji adalah IP lokal/privat (`127.0.0.1`, `192.168.x.x`, `10.x.x.x`) yang memang tidak ada di database geolokasi publik. | Uji dengan IP publik seperti `8.8.8.8`. Error ini wajar di Fase 1 dan akan dirapikan jadi `404` di Fase 2. |
| HTTP `500` dengan `UnknownHostException` | String di URL bukan IP valid sehingga `InetAddress.getByName(ip)` mencoba melakukan DNS lookup dan gagal (atau malah berhasil me-resolve domain!). | Pastikan input adalah alamat IP. Validasi format IP akan dibahas di Fase 2. |
| `Port 8080 was already in use` | Sesi `./mvnw spring-boot:run` sebelumnya masih berjalan di terminal lain. | Hentikan proses sebelumnya (`Ctrl+C`) sebelum menyalakan ulang. |
