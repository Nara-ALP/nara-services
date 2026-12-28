# Handoff Sesi: Audit Clean Code, SOLID & Enterprise Readiness (`nara-services`)

> Dokumen ini merangkum seluruh konteks, metrik codebase, temuan audit arsitektur, dan roadmap refactoring dari sesi audit **read-only** terhadap repository `nara-services`. Gunakan file ini sebagai konteks awal ketika melanjutkan pekerjaan di AI/sesi lain agar tidak perlu melakukan audit ulang dari nol.

---

## 1. Ringkasan Sesi & Status Repository

- **Tujuan Sesi:** Memeriksa apakah struktur project `nara-services` sudah mengikuti standar *best practice* Clean Code, prinsip SOLID, dan kesiapan level enterprise.
- **Status Perubahan Kode:** **Tidak ada file kode yang diubah** pada sesi audit ini (read-only). `README.md` root tidak dimodifikasi.
- **Penilaian Umum:** **~7.5 / 10 — *Solid Modular Monolith***. Struktur modul dan disiplin API/transaksi sudah jauh di atas rata-rata aplikasi CRUD/prototype, tetapi masih terdapat pelanggaran penting pada **Dependency Inversion (DIP)**, **Single Responsibility (SRP)**, **Open/Closed (OCP)**, **ISP/LSP** di layer AI, serta kesiapan **horizontal scaling & governance**.
- **Tech Stack Utama:**
  - **Runtime & Framework:** Java 25, Spring Boot 4.2.0 (`webmvc`, `restclient`, `validation`, `security`, `data-jpa`, `jdbc`, `flyway`, `actuator`)
  - **Database & Migration:** Oracle 23ai Free (`ojdbc17`), Flyway (`flyway-database-oracle`, `V1`–`V6` + `R__demo_seed.sql`)
  - **Security & Rate Limit:** `jjwt` 0.13.0, BCrypt (cost 10), `bucket4j_jdk17-core` 8.23.0 (in-memory)
  - **API Docs & JSON:** `springdoc-openapi-starter-webmvc-ui` 3.2.1, Jackson 3 (`tools.jackson.databind`), Lombok
  - **AI / NLU:** ONNX Runtime 1.20.0 + DJL HuggingFace Tokenizers 0.31.1 (IndoBERT lokal), opsional OpenAI-compatible (Sumopod / Groq Whisper) & Gemini Native
- **Entry Point:** `src/main/java/id/bni/nara/NaraBackendApplication.java` (`@SpringBootApplication` + `@ConfigurationPropertiesScan`)

---

## 2. Peta Struktur & Metrik Kunci Codebase

### 2.1 Daftar Package Utama (`src/main/java/id/bni/nara/`)

- **`common/`:** `api/`, `config/`, `constants/`, `exception/` (beserta `error/`), `security/`, `util/`
- **`module/` (11 modul domain):**
  1. `accounts` — Rekening, e-wallet summary, promo, growth overview
  2. `admin` — Back-office analytics, AI routing metrics, audit security events, manajemen user & master data (`bank`, `transfer-method`, `ewallet-provider`, `badge`, `quest`)
  3. `assistant` — Chat/voice NLU (Tier-0 + ONNX + LLM opsional), draft transfer & top-up e-wallet, eksekusi top-up, analitik mutasi/anomali/quest
  4. `auth` — Login PIN/biometric, refresh rotation, logout, verifikasi PIN (`PinVerificationService`), security event (`SecurityEventService`)
  5. `compat` — Stub fitur prototype di luar MVP (`503 NARA-5001` / `[]`)
  6. `gamification` — RPG profile, quest, badge, voucher, `QuestSyncService`
  7. `insights` — Highlight, financial recap, category drill-down, recap settings
  8. `privacy` — Consent UU-PDP & clear AI memory
  9. `transactions` — Riwayat mutasi ledger (`AccountLedgerEntry`)
  10. `transfers` — Bank, recipient CRUD, inquiry draft 5 menit, execute transfer atomik
  11. `wrapped` — Rekap bulanan *wondr Wrapped* dengan snapshot cache

### 2.2 File Java Terbesar (Kandidat Refactoring)

| Baris | Path Relatif |
| ---: | --- |
| 554 | `src/main/java/id/bni/nara/module/assistant/parser/Tier0IndonesianParser.java` |
| 536 | `src/main/java/id/bni/nara/module/assistant/mapper/AssistantMapper.java` |
| 531 | `src/main/java/id/bni/nara/module/assistant/service/AssistantTransferService.java` |
| 522 | `src/main/java/id/bni/nara/module/assistant/service/AssistantIntentResolver.java` |
| 499 | `src/main/java/id/bni/nara/module/transfers/service/TransfersService.java` |
| 494 | `src/main/java/id/bni/nara/module/admin/service/AdminService.java` |
| 421 | `src/main/java/id/bni/nara/module/admin/service/AdminCatalogService.java` |
| 414 | `src/main/java/id/bni/nara/module/assistant/ai/OnnxLocalNluProvider.java` |
| 359 | `src/main/java/id/bni/nara/module/assistant/parser/TransferFollowUpParser.java` |
| 356 | `src/main/java/id/bni/nara/module/transfers/service/TransferRecipientService.java` |
| 320 | `src/main/java/id/bni/nara/module/gamification/service/GamificationService.java` |

### 2.3 Matriks Ketergantungan Lintas-Modul Aktual (Jumlah Statement `import`)

| Sumber -> Tujuan | `model` | `repository` | `service` | `mapper` |
| --- | ---: | ---: | ---: | ---: |
| `common -> auth` | 3 | 2 | - | - |
| `admin -> accounts` | 1 | 3 | - | - |
| `admin -> auth` | 2 | 3 | 3 | - |
| `admin -> gamification` | 2 | 8 | - | - |
| `admin -> transfers` | 2 | 3 | - | - |
| `assistant -> accounts` | 22 | 8 | - | 1 |
| `assistant -> auth` | - | - | 1 | - |
| `assistant -> gamification` | 6 | - | 2 | - |
| `assistant -> insights` | 3 | - | - | - |
| `assistant -> privacy` | - | - | 1 | - |
| `assistant -> transactions` | 14 | 6 | - | - |
| `assistant -> transfers` | 10 | 7 | 1 | - |
| `privacy -> auth` | - | - | 1 | - |
| `transactions -> accounts` | 1 | 1 | - | - |
| `transfers -> accounts` | 5 | 2 | - | - |
| `transfers -> auth` | 2 | 1 | 1 | - |
| `transfers -> gamification` | - | - | 1 | - |
| `transfers -> transactions` | 7 | 1 | - | - |
| `wrapped -> gamification` | 4 | - | 1 | - |
| `wrapped -> privacy` | - | - | 1 | - |

### 2.4 Cakupan Test Saat Ini

- **Unit Tests (`src/test/java/id/bni/nara/unit/`):** 22 file (accounts, assistant, auth hardening, audit fixes, edge cases, parser, routing policy, ONNX, PII filter, pluggable AI provider, recipient slot resolver, transactions, transfers, util/JWT).
- **Integration Tests (`src/test/java/id/bni/nara/integration/`):** 4 file (`AssistantGamificationWrappedIntegrationTest`, `AuthAndRbacIntegrationTest`, `SchemaMigrationIntegrationTest`, `TransferAndEwalletIntegrationTest`).

---

## 3. Fondasi Baik yang Sudah Ada (Wajib Dipertahankan)

Jangan merusak *best practice* berikut saat melakukan refactoring:

1. **Package-by-Feature (Modular Monolith):** Struktur `common/` + `module/<domain>` konsisten dan mudah dinavigasi.
2. **Disiplin Layer Controller:** **0** controller yang mengimpor `repository` atau `entity`.
3. **Kontrak API & Redaksi Error:**
   - Envelope seragam (`ApiResponse`, `ErrorResponse`, `Pagination`).
   - DTO menggunakan Java `record` dan payload asisten memakai `sealed interface AssistantPayload` (`src/main/java/id/bni/nara/module/assistant/model/dto/response/AssistantPayload.java`).
   - `GlobalExceptionHandler` menyensor `rejectedValue` untuk field sensitif (`pin`, `password`, `refreshtoken`, `biometrictoken`, `authorization`).
4. **Constructor Injection Konsisten:** Tidak ada field injection `@Autowired` (hanya `@Autowired` pada constructor overload di `AiProviderRouter.java:18`).
5. **Disiplin JPA & Transaksi Perbankan:**
   - `open-in-view: false`, `ddl-auto: validate`, Flyway aktif (`src/main/resources/application.yml:27-38`).
   - **0** entity JPA memakai `@Data`; seluruh 26 entity menghindari `equals/hashCode` berbasis field mutable.
   - Optimistic lock (`@Version`) pada `Account.java:65-67`, `PESSIMISTIC_WRITE` untuk saldo & PIN.
   - `AssistantService.java:44-52` menjalankan resolusi NLU/AI **di luar transaksi DB** dan membuka transaksi pendek dengan `TransactionOperations` hanya untuk penulisan draft & audit log (mencegah koneksi HikariCP tertahan).
   - `PinVerificationService` & `SecurityEventService` memakai `Propagation.REQUIRES_NEW` agar counter gagal PIN dan audit log tetap tersimpan meski transaksi utama rollback.

---

## 4. Temuan Lengkap Audit SOLID & Clean Code Enterprise

### 4.1 S — Single Responsibility Principle (SRP)

1. **God Services (Multi-Responsibility):**
   - `src/main/java/id/bni/nara/module/admin/service/AdminService.java` (L103–L489, 494 LOC, 10 dependencies) menangani 4 area berbeda: analytics overview (`getOverview`), metrik routing AI (`getAiMetrics`), query audit log dinamis + parsing JSON (`getSecurityEvents`), dan update status user + unlock PIN (`updateUserStatus`).
   - `src/main/java/id/bni/nara/module/admin/service/AdminCatalogService.java` (L44–L76, 421 LOC, 7 dependencies) menggabungkan CRUD 4 master data (`Bank`, `TransferMethod`, `EwalletProvider`, `Badge`), mapping DTO, dan diff audit.
   - Modul `assistant` memiliki 4 class >500 LOC dengan terlalu banyak alasan berubah: `Tier0IndonesianParser.java` (554 LOC), `AssistantMapper.java` (536 LOC), `AssistantTransferService.java` (531 LOC), dan `AssistantIntentResolver.java` (522 LOC).
2. **Query SQL Mentah (`JdbcTemplate`) di Layer `service/` & `parser/`:**
   - `AdminService.java` (L147–L391), `AdminUserQueryService.java`, dan `SecurityEventService.java` (L28–L39) menaruh SQL mentah langsung di layer `service/` (tidak konsisten dengan `insights`, `privacy`, dan `wrapped` yang memisahkannya ke `repository/`).
   - `src/main/java/id/bni/nara/module/assistant/parser/RecipientSlotResolver.java` (L46–L70) berada di `parser/` tetapi menginjeksi `JdbcTemplate` dan meng-query tabel `RECIPIENTS` langsung. Parser seharusnya pure logic tanpa I/O database.
3. **Batas Domain Bocor (`assistant` melakukan settlement finansial):**
   - `src/main/java/id/bni/nara/module/assistant/service/AssistantEwalletTopupService.java` (L45–L99) melakukan lock rekening, debit saldo, insert ledger, dan kredit e-wallet langsung di modul `assistant`. Eksekusi finansial seharusnya dimiliki modul finansial khusus (mis. `ewallet` / `payments`), sementara `assistant` hanya menjadi *conversational channel*.

### 4.2 O — Open/Closed Principle (OCP)

- **AI Provider Routing Hardcoded:** `src/main/java/id/bni/nara/module/assistant/ai/AiProviderRouter.java` (L41–L92) memakai `switch` pada string provider dan menginjeksi setiap implementasi konkret. Menambah provider baru memaksa modifikasi router.
- **Intent Dispatch Hardcoded:** `src/main/java/id/bni/nara/module/assistant/service/AssistantService.java` (`dispatchIntent`, L146–L157) memakai `switch` besar pada `ParsedAction`. Menambah intent baru memerlukan perubahan lintas class (`Tier0IndonesianParser`, `AssistantIntentResolver`, `AssistantService`, `AssistantMapper`).
- **Rate Limit & Katalog Bisnis Hardcoded:** Batas kuota di `src/main/java/id/bni/nara/common/config/RateLimitFilter.java` (`limitForPath`, L78–L86) di-hardcode di dalam `switch` (bukan `@ConfigurationProperties`). Katalog bisnis promo/growth/highlight disimpan dalam enum statis (`PromoCatalogEnum`, `GrowthProductCatalogEnum`, `InsightHighlightCatalogEnum`).

### 4.3 L — Liskov Substitution Principle (LSP)

- `src/main/java/id/bni/nara/module/assistant/ai/DisabledAiProvider.java` (L21–L29) mengimplementasikan `LlmNluProvider` dan `VoiceSttProvider`, namun `extractIntent()` mengembalikan `Optional.empty()` sedangkan `transcribe()` melempar exception `STT_PROVIDER_DISABLED` — kontrak perilakunya asimetris.
- `AiProviderRouter.java` (L65–L76) tidak bisa memperlakukan `OnnxLocalNluProvider` secara polimorfik melalui `LlmNluProvider` karena harus memanggil method konkret `onnxLocal.analyze()` dan `onnxLocal.routingMode()`.

### 4.4 I — Interface Segregation Principle (ISP)

- `LlmNluProvider.java` (L5–L9) dan `VoiceSttProvider.java` (L3–L7) sama-sama mendeklarasikan `boolean isEnabled()`.
- Karena `OpenAiCompatibleAiProvider.java` (L67–L93) dan `GeminiNativeAiProvider.java` (L51–L65) mengimplementasikan kedua interface sekaligus, semantik `isEnabled()` bertabrakan dan memaksa penambahan method konkret `isSttEnabled()` di luar kontrak interface.

### 4.5 D — Dependency Inversion Principle (DIP) — *Paling Kritikal*

1. **Arah Dependensi Terbalik (`common -> module.auth`):**
   - `src/main/java/id/bni/nara/common/security/JwtAuthenticationFilter.java` (L8–L12) mengimpor `UserStatusEnum`, `AppUser`, `AuthSession`, `AppUserRepository`, dan `AuthSessionRepository` langsung dari `module.auth`. Shared kernel (`common`) seharusnya mendefinisikan interface port (mis. `ActiveSessionValidator`) yang diimplementasikan oleh `module.auth`.
2. **Cross-Module Direct Repository & Entity Mutation:**
   - `assistant` mengimpor langsung repository dari `accounts` (8), `transfers` (7), dan `transactions` (6).
   - `TransfersService.java` (L219–L227) dan `AssistantEwalletTopupService.java` (L86–L96) sama-sama memanggil `AccountRepository`, memodifikasi `effectiveBalance` via `setEffectiveBalance(...)`, dan memanggil `save()` secara langsung. Mutasi saldo dan ledger seharusnya hanya melalui public service/port milik `accounts` dan `transactions`.
   - `admin` juga langsung mengakses repository milik `accounts`, `auth`, `gamification`, dan `transfers`.
3. **Dependensi ke Class Konkret:** Constructor `AiProviderRouter.java` (L11–L39) bergantung pada 4 class konkret (`OnnxLocalNluProvider`, `OpenAiCompatibleAiProvider`, `GeminiNativeAiProvider`, `DisabledAiProvider`), bukan abstraksi/koleksi interface.

### 4.6 Clean Code & Kesiapan Level Enterprise

| Area | Temuan Konkret (Path & Baris) | Dampak Enterprise |
| --- | --- | --- |
| **Anemic Domain Model** | Semua 26 JPA entity memakai `@Setter` publik di level class, termasuk `module/accounts/model/entity/Account.java:19` (`effectiveBalance`). | Invariant finansial (mis. saldo ≥ 0) tidak dijaga oleh entitas domain, melainkan tersebar di service caller. |
| **In-Memory Mutable State** | `common/config/RateLimitFilter.java:29` (`buckets`) dan `module/insights/service/InsightsService.java:45` (`highlightFeedbackStore`) memakai `ConcurrentHashMap` tanpa TTL/eviction. | Tidak aman untuk horizontal scaling (multi-instance tidak sinkron) dan berpotensi *memory leak*. |
| **DB Lookup per Request** | `common/security/JwtAuthenticationFilter.java:76-96` menjalankan 2 query DB (`AUTH_SESSIONS` + `USERS`) pada setiap request terautentikasi. | Bottleneck di trafik tinggi; idealnya gunakan cache/Redis revocation store atau minimal 1 query ter-cache. |
| **Inkonsistensi Antar-Modul** | `module/gamification/service/GamificationService.java:73-157` penuh magic string (`"OFFERED"`, `"ACTIVE"`, `"CLAIMED"`, `"SPEND_CAP"`, `"AVAILABLE"`, `"USED"`, `"vch_"`) dan belum punya `constants/` atau `mapper/`. Gaya constructor campur (`@RequiredArgsConstructor` vs manual). | Meningkatkan risiko typo & *cognitive load* tim. |
| **Error Code Kurang Tepat** | `GamificationService.java:154` (voucher tidak ditemukan) dan `AdminService.java:456` (user tidak ditemukan) melempar `ErrorCodeEnum.RECIPIENT_NOT_FOUND` padahal `RESOURCE_NOT_FOUND` (`NARA-4019`) tersedia. | Membingungkan client & observability/alerting. |
| **Security Edge Cases** | `common/config/SecurityConfig.java:105-108` fallback ke `allowedOriginPatterns("*")` + `allowCredentials(true)` jika properti kosong. `common/security/ProductionSecurityGuard.java:13-25` hanya cek substring `"change-this"` (belum cek panjang/entropi JWT secret ≥ 32 byte atau larang CORS wildcard). `module/transfers/controller/TransfersController.java:93` memakai `getRemoteAddr()` langsung (berbeda dengan `RateLimitFilter` yang membaca `X-Forwarded-For`). | Risiko misconfiguration production & inkonsistensi audit IP di belakang reverse proxy. |
| **Quality & Observability Gates** | `pom.xml` belum menyertakan **ArchUnit / Spring Modulith**, **Checkstyle / Spotless / SpotBugs**, **JaCoCo**, maupun **Micrometer Tracing / OpenTelemetry** (`traceId` masih dibuat acak per error, belum berkorelasi lewat MDC). | Batas arsitektur mudah tererosi & sulit melakukan distributed tracing di production. |
| **Dokumentasi Drift** | `README.md:125` menyebut modul `assistant` tidak memiliki entity sendiri dan memakai `JdbcTemplate`, padahal sudah ada 4 JPA entity di `module/assistant/model/entity/`. | Dokumentasi tidak sinkron dengan kondisi aktual kode. |

---

## 5. Roadmap Refactoring Prioritas

### P0 — Batas Arsitektur & Production Safety
1. **Balik arah dependensi `common -> module.auth`:**
   - Buat interface port (mis. `ActiveSessionValidator` / `SessionValidationPort`) di `common.security`.
   - Implementasikan di `module.auth` (mis. `AuthSessionValidatorAdapter`).
   - Pastikan `JwtAuthenticationFilter` hanya bergantung pada port tersebut.
2. **Enkapsulasi mutasi saldo & ledger:**
   - Tambahkan behavior domain di `Account` (mis. `debit(BigDecimal)`, `credit(BigDecimal)`) dan batasi penggunaan `@Setter` publik pada field finansial.
   - Sediakan public service di `accounts` (mis. `AccountBalanceService`) dan `transactions` (mis. `LedgerPostingService`) agar `transfers` & `assistant` tidak langsung memanggil `AccountRepository.save()` dan `setEffectiveBalance()`.
3. **Hilangkan `ConcurrentHashMap` tanpa batas:**
   - Untuk `RateLimitFilter`: gunakan store terdistribusi (Redis + Bucket4j) atau minimal cache bounded/TTL (Caffeine) sebagai langkah antara single-instance.
   - Untuk `InsightsService.highlightFeedbackStore`: persist ke tabel DB atau beri bounded TTL cache bila masih sementara.
4. **Perketat `SecurityConfig` & `ProductionSecurityGuard`:**
   - Hapus fallback wildcard `*` ketika `allowCredentials(true)` aktif.
   - Fail-fast di non-dev/test bila JWT secret < 32 byte / placeholder atau CORS kosong/wildcard.
   - Seragamkan ekstraksi client IP lewat helper bersama (dengan kepercayaan proxy yang terkonfigurasi).

### P1 — SOLID Refactoring
1. **Pecah God Services & pindahkan SQL ke `repository/`:**
   - Pecah `AdminService` menjadi `AdminAnalyticsService`, `AdminAuditService`, dan `AdminUserManagementService`.
   - Pecah `AdminCatalogService` per domain master data (`AdminBankService`, `AdminTransferMethodService`, `AdminEwalletProviderService`, `AdminBadgeService`).
   - Pindahkan seluruh pemanggilan `JdbcTemplate` dari `service/` (`AdminService`, `AdminUserQueryService`, `SecurityEventService`) dan `parser/` (`RecipientSlotResolver`) ke layer `repository/`.
2. **Pisahkan kontrak NLU & STT + Strategy Pattern di AI/Assistant:**
   - Pisahkan bean `LlmNluProvider` dan `VoiceSttProvider` sehingga konflik `isEnabled()` vs `isSttEnabled()` hilang.
   - Refactor `AiProviderRouter` menggunakan `List<LlmNluProvider>` / `List<VoiceSttProvider>` (tanpa `switch` string dan tanpa injeksi class konkret).
   - Pertimbangkan interface khusus untuk routing/analisis lokal (mis. `LocalNluAnalyzer`).
   - Refactor `AssistantService.dispatchIntent` ke *Strategy Pattern* (`AssistantIntentHandler`).
   - Pecah class `assistant` yang >500 LOC (`Tier0IndonesianParser`, `AssistantMapper`, `AssistantTransferService`, `AssistantIntentResolver`) berdasarkan sub-tanggung jawab.
3. **Pisahkan settlement e-wallet dari `assistant`:**
   - Pindahkan `AssistantEwalletTopupService` ke modul finansial tersendiri (mis. `module/ewallet` atau `module/payments`).

### P2 — Standarisasi Enterprise & Governance
1. **Seragamkan modul `gamification`:** tambah `constants/` enum status, `mapper/`, seragamkan constructor injection, dan ganti `ErrorCodeEnum.RECIPIENT_NOT_FOUND` yang tidak tepat menjadi `RESOURCE_NOT_FOUND` (`NARA-4019`).
2. **Tambahkan ArchUnit Test Suite:** verifikasi otomatis bahwa:
   - `common` tidak pernah mengimpor `module.*`.
   - `controller` tidak mengimpor `repository` / `entity`.
   - Antar modul hanya berkomunikasi lewat `service` / port publik, bukan `repository` internal.
   - Tidak ada cyclic dependency antar modul.
3. **Quality & Observability:** tambahkan Spotless/Checkstyle, JaCoCo, serta Micrometer Tracing + MDC `traceId`.
4. **Sinkronisasi `README.md`:** perbarui catatan modul `assistant` di `README.md:125`.

---

## 6. Kriteria Verifikasi & Cara Menjalankan Test

Setelah setiap perubahan refactoring (usahakan per PR/commit kecil per item P0/P1/P2):

```bash
# Jalankan unit test (Windows: .\mvnw.cmd test)
./mvnw test -Dtest="id.bni.nara.unit.*"

# Jalankan seluruh test (membutuhkan Oracle 23ai / konfigurasi DB untuk integration test)
./mvnw test
```

Pastikan:
- Seluruh test unit yang relevan tetap hijau (tidak mengubah kontrak API / envelope `ApiResponse`).
- Tidak ada regression pada transaksi atomik (`REQUIRES_NEW` pada `PinVerificationService` & `SecurityEventService`, lock `PESSIMISTIC_WRITE`, idempotency key, dan eksekusi AI di luar transaksi DB).

---

## 7. Prompt Siap Pakai untuk AI Berikutnya

Salin salah satu prompt berikut saat memulai sesi baru di AI lain:

> **Opsi A — Mulai P0 (ArchUnit + DIP `common.security`):**
> *"Baca `docs/CLEAN_CODE_SOLID_AUDIT_HANDOFF.md`. Kita akan mulai dari P0 langkah 1: buat ArchUnit test dasar (opsional jika dependency disetujui) dan balik arah dependensi `common -> module.auth` dengan membuat port `SessionValidationPort` di `common.security` yang diimplementasikan di `module.auth`. Pertahankan semua perilaku runtime dan kontrak API yang ada, lalu jalankan unit test terkait."*

> **Opsi B — Mulai P0 (Enkapsulasi saldo & ledger):**
> *"Baca `docs/CLEAN_CODE_SOLID_AUDIT_HANDOFF.md`. Fokus pada P0 langkah 2: buat domain method di `Account` dan public service di `accounts` / `transactions` sehingga `TransfersService` dan `AssistantEwalletTopupService` tidak memanggil `Account.setEffectiveBalance()` atau `AccountRepository.save()` secara langsung. Pertahankan pessimistic locking & idempotency."*

> **Opsi C — Mulai P1 (Refactor `AiProviderRouter` & kontrak ISP/OCP):**
> *"Baca `docs/CLEAN_CODE_SOLID_AUDIT_HANDOFF.md`. Refactor layer AI (`AiProviderRouter`, `LlmNluProvider`, `VoiceSttProvider`, `DisabledAiProvider`, `OpenAiCompatibleAiProvider`, `GeminiNativeAiProvider`, `OnnxLocalNluProvider`) agar memenuhi OCP/ISP/LSP tanpa menghilangkan fitur ONNX routing, cloud fallback, atau Groq STT. Pastikan `PluggableAiProviderTest` dan test AI lainnya tetap lulus."*
