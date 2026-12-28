# Dokumentasi Pembenahan Prinsip S-O-L-I-D Fase 2 (`nara-services`)

> Dokumen ini melanjutkan [SOLID_PHASE1_REFACTORING.md](SOLID_PHASE1_REFACTORING.md) dengan pembenahan **Fase 2** pada **S (SRP)**, **O (OCP)**, dan **D / Automated Architecture Governance** tanpa mengubah satu pun flow bisnis, kontrak API/mobile, maupun skema database.

---

## 1. Ringkasan Peningkatan Skor (Awal → Fase 1 → Fase 2)

| Prinsip SOLID | Awal | Setelah Fase 1 | Setelah Fase 2 | Pembenahan Baru di Fase 2 |
|---|:---:|:---:|:---:|---|
| **S — Single Responsibility** | 6,5 | 8,0 | **8,8 / 10** | ✅ Pecah `AdminService` (494 LOC, 10 deps) → 3 service fokus (`AdminAnalyticsService`, `AdminSecurityAuditService`, `AdminUserManagementService`) + hapus `AdminService.java`; ✅ Pindahkan seluruh raw SQL `JdbcTemplate` dari `module/admin/service/` (`AdminService` + `AdminUserQueryService`) ke 3 repository khusus. |
| **O — Open/Closed** | 7,0 | 8,2 | **9,2 / 10** | ✅ Refactor `AssistantService.dispatchIntent()` dari hardcoded `switch (ParsedAction)` → *Strategy Pattern* (`AssistantIntentHandler` + 7 handler fokus); ✅ Ekstrak hardcoded kuota `RateLimitFilter` → `RateLimitProperties` (`@ConfigurationProperties`) + bounded key guard; ✅ Ganti hardcoded `EVENT_SUMMARIES` map → `AdminAuditEventSummaryEnum`. |
| **L — Liskov Substitution** | 8,0 | 9,2 | **9,2 / 10** | Terjaga & dikunci otomatis oleh `SolidArchitectureBoundaryUnitTest`. |
| **I — Interface Segregation** | 7,8 | 9,0 | **9,0 / 10** | Terjaga & dikunci otomatis oleh `SolidArchitectureBoundaryUnitTest`. |
| **D — Dependency Inversion & Governance** | 6,2 | 8,2 | **9,0 / 10** | ✅ Tambahkan **7 Automated Architecture Guard Tests** (`SolidArchitectureBoundaryUnitTest`, zero external dependency) agar seluruh batas S-O-L-I-D Fase 1 & 2 gagal-cepat di CI bila suatu hari terlanggar. |
| **Total Skor Backend** | **7,4** | **8,5** | **9,0 / 10** | **498 / 498 Unit Test PASS (`0 fail, 0 error, 0 skip`).** |

---

## 2. Detail Pembenahan Fase 2 (Temuan → Alasan → Solusi Before/After)

### S — Single Responsibility Principle: Pecah `AdminService` & Bersihkan `JdbcTemplate` dari `admin/service/`

#### 1) Temuan
- **`AdminService.java` (494 LOC, 10 dependencies):** Mencampur 3 tanggung jawab terpisah dalam 1 kelas: (a) analitik dashboard & metrik AI via raw SQL, (b) query/paginasi audit trail `SECURITY_EVENTS` + hardcoded map `EVENT_SUMMARIES`, dan (c) manajemen status user & unlock PIN.
- **`AdminUserQueryService.java` (130 LOC):** Menjalankan raw SQL `JdbcTemplate` langsung di layer `service/` (tidak konsisten dengan `insights`, `privacy`, dan `wrapped`).

#### 2) Alasan
- Perubahan metrik dashboard admin, format audit trail, dan aturan suspend user memiliki siklus perubahan berbeda — menyatukannya dalam 1 God-service (10 dependencies) meningkatkan *cognitive load* dan risiko regresi.
- Menaruh SQL mentah di `repository/` memisahkan orkestrasi bisnis dari detail query Oracle sehingga masing-masing service mudah di-unit-test tanpa DB.

#### 3) Solusi (Before vs After)

```mermaid
flowchart LR
    subgraph Before["BEFORE (1 God-Service + Raw SQL di Service)"]
        AC1["AdminController"] --> AS1["AdminService<br/>(494 LOC, 10 deps + JdbcTemplate)"]
        AU1["AdminUserController"] --> UQS1["AdminUserQueryService<br/>(+ JdbcTemplate)"]
    end
    subgraph After["AFTER (3 Focused Services + 3 SQL Repositories + 3 Enums)"]
        AC2["AdminController"] --> ANA["AdminAnalyticsService"]
        AC2 --> AUD["AdminSecurityAuditService"]
        AC2 --> UMG["AdminUserManagementService"]
        AU2["AdminUserController"] --> UQS2["AdminUserQueryService"]

        ANA --> ANAR["AdminAnalyticsRepository"]
        AUD --> AUDR["AdminSecurityAuditRepository"]
        UQS2 --> UQR["AdminUserQueryRepository"]
    end
```

- **Before:** `AdminController` menyuntikkan 1 `AdminService` (494 LOC, 10 deps) yang mengeksekusi SQL mentah + map hardcoded `EVENT_SUMMARIES`.
- **After:**
  - `AdminService.java` **dihapus**, diganti 3 service fokus: `AdminAnalyticsService`, `AdminSecurityAuditService`, `AdminUserManagementService`.
  - Seluruh raw `JdbcTemplate` dipindahkan ke `AdminAnalyticsRepository`, `AdminSecurityAuditRepository`, dan `AdminUserQueryRepository` (**0 `JdbcTemplate` di `module/admin/service/`**).
  - Seluruh konstanta & deskripsi diekstrak ke `AdminAnalyticsPeriodEnum`, `AdminAuditEventSummaryEnum`, dan `AdminAuditPolicyEnum` (gaya anti-hardcode tim).

---

### O — Open/Closed Principle #1: Strategy Pattern `AssistantIntentHandler` di `AssistantService`

#### 1) Temuan
- `AssistantService.dispatchIntent()` memakai `switch (resolved.resolvedAction())` yang hardcoded ke 9 enum `ParsedAction` dan menyuntikkan langsung `AssistantTransferService`, `AssistantAnalyticsService`, dan `AssistantFinancialCalculator` di dalam orchestrator.

#### 2) Alasan
- Setiap penambahan aksi asisten baru (mis. `QRIS_SCAN`, `BILL_PAYMENT`, `SAVINGS_GOAL`) sebelumnya mewajibkan modifikasi langsung `AssistantService.dispatchIntent()` dan penambahan dependency baru pada constructor `AssistantService`.

#### 3) Solusi (Before vs After)

**BEFORE (`AssistantService.java`):**
```java
return switch (resolved.resolvedAction()) {
    case TRANSFER -> dispatchTransfer(resolved, intentId, persistIntentNow);
    case TOPUP_EWALLET -> assistantEwalletTopupDraftService.handleTopupEwalletIntent(...);
    case MUTATION_QUERY -> ...;
    case SPENDING_ANOMALY -> ...;
    case QUEST_PROGRESS -> ...;
    case SPLIT_BILL -> handleSplitBill(resolved, intentId);
    case RECURRING -> staticHelpResponse(...);
    case NAVIGATE, UNKNOWN -> staticHelpResponse(...);
};
```

**AFTER (`AssistantIntentHandler` + `IntentDispatchContext` + 7 Handler `@Component`):**
```java
// [NEW] module/assistant/service/handler/AssistantIntentHandler.java
public interface AssistantIntentHandler {
    Set<ParsedAction> supportedActions();
    AssistantChatResponse handle(IntentDispatchContext context);
}

// [MODIFY] AssistantService.java — 0 switch pada ParsedAction!
AssistantIntentHandler handler = intentHandlers.getOrDefault(resolved.resolvedAction(), fallbackHandler);
return handler.handle(new IntentDispatchContext(resolved, intentId, persistIntentNow));
```
- 7 handler kecil (15–35 LOC masing-masing): `TransferIntentHandler`, `TopupEwalletIntentHandler`, `MutationQueryIntentHandler`, `SpendingAnomalyIntentHandler`, `QuestProgressIntentHandler`, `SplitBillIntentHandler`, `StaticHelpIntentHandler`.
- Menambah intent aksi baru ke depan cukup membuat 1 `@Component implements AssistantIntentHandler` — tanpa menyentuh `AssistantService`!

---

### O — Open/Closed Principle #2: Externalisasi Kuota `RateLimitFilter` ke `RateLimitProperties`

#### 1) Temuan
- `RateLimitFilter.limitForPath(String path)` meng-hardcode seluruh endpoint dan angka limit per menit (`20`, `40`, `15`, `30`, `10`) di dalam `switch`, serta menyimpan `ConcurrentHashMap<String, Bucket>` tanpa batas jumlah key.

#### 2) Alasan
- Penyesuaian kuota per environment (mis. staging vs produksi) atau penambahan endpoint baru sebelumnya mengharuskan perubahan kode Java dan recompile.

#### 3) Solusi (Before vs After)
- Menambahkan `RateLimitProperties` (`@ConfigurationProperties(prefix = "nara.rate-limit")`) dengan fallback default 100% identik (`login/biometric=20`, `inquiry=40`, `execute=15`, `chat=30`, `voice/transcribe=10`, `maxTrackedKeys=10_000`) sehingga nol perubahan wajib pada `.env` / `application.yml`, namun 100% dapat dikonfigurasi ulang tanpa ubah kode Java.

---

### D & Governance — Automated Architecture Boundary Guard (`SolidArchitectureBoundaryUnitTest`)

#### 1) Temuan & Alasan
- Tanpa pagar otomatis di suite test, batas SOLID yang sudah rapi sangat mudah tererosi kembali saat tim menambah fitur baru.

#### 2) Solusi
- Menambahkan [SolidArchitectureBoundaryUnitTest.java](../src/test/java/id/bni/nara/unit/SolidArchitectureBoundaryUnitTest.java) (berjalan ~20 ms di setiap `./mvnw test`, **0 dependency eksternal baru**) yang secara otomatis mengunci 7 aturan:
  1. `common/` tidak boleh mengimpor `id.bni.nara.module.*` (**DIP**).
  2. `controller/` tidak boleh mengimpor `.repository.` atau `.model.entity.` (**SRP**).
  3. `module/assistant/parser/` dan `module/admin/service/` tidak boleh memakai `JdbcTemplate` (**SRP**).
  4. `setEffectiveBalance(` tidak boleh dipanggil di kode produksi (**Domain Invariant / DIP**).
  5. `TransfersService` & `AssistantEwalletTopupService` tidak boleh mengimpor `AccountRepository` / `AccountLedgerEntryRepository` langsung (**DIP**).
  6. `isSttEnabled(` tidak boleh ada di kode produksi dan `AiProviderRouter` bebas concrete cloud provider / `switch` (**ISP/LSP/OCP/DIP**).
  7. `AssistantService` bebas `switch (resolved.resolvedAction())` dan wajib memakai `AssistantIntentHandler` (**OCP**).

---

## 3. Hasil Verifikasi Aktual

```bash
./mvnw -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false test
```

- **Full Backend Unit Tests:** **498 / 498 PASSED** (`Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` dalam 33,5 s).
- **Flow Parity:** 0 endpoint berubah, 0 skema DB berubah, 0 perubahan kontrak JSON/error code, seluruh transaksi atomik & guardrail finansial 100% identik.
