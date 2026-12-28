# Dokumentasi Audit & Pembenahan Prinsip S-O-L-I-D Fase 1 (`nara-services`)

> Dokumen ini merangkum temuan audit, alasan arsitektural, dan solusi **Before vs After** untuk seluruh 5 prinsip **S-O-L-I-D** pada backend `nara-services` mengacu pada [CLEAN_CODE_SOLID_AUDIT_HANDOFF.md](CLEAN_CODE_SOLID_AUDIT_HANDOFF.md) dan konvensi anti-hardcode tim (`model/constants/*Enum.java`, `*ErrorEnum.toException()`, `model/dto/internal/` Java `record`, dan Lombok `@RequiredArgsConstructor`).
>
> **Jaminan Kontrak:** **0 migrasi database (Flyway)**, **0 breaking changes API/mobile**, dan **100% menjaga guardrail perbankan** (HITL PIN, `PESSIMISTIC_WRITE`, `@Version`, idempotency, `REQUIRES_NEW`, dan eksekusi NLU di luar transaksi DB).

---

## 1. Scorecard S-O-L-I-D (Before vs After Fase 1)

| Prinsip SOLID | Skor Sebelum | Skor Sesudah | Pembenahan Nyata yang Sudah Dikerjakan di Fase 1 |
|---|:---:|:---:|---|
| **S — Single Responsibility** | 6,5 / 10 | **8,0 / 10** | ✅ Pecah `AdminCatalogService` (421 LOC, 4 domain) → 4 service kecil; ✅ Keluarkan raw SQL `JdbcTemplate` dari `RecipientSlotResolver` (`parser/`) ke `RecipientCandidateRepository`; ✅ Pisahkan provider NLU vs Voice STT. |
| **O — Open/Closed** | 7,0 / 10 | **8,2 / 10** | ✅ Ubah `AiProviderRouter` dari hardcoded `switch` string + 4 concrete class → *Strategy Registry* (`List<LlmNluProvider>`, `List<VoiceSttProvider>`, `Optional<LocalNluAnalyzer>`) + `AiProviderTypeEnum`. |
| **L — Liskov Substitution** | 8,0 / 10 | **9,2 / 10** | ✅ Selesaikan pelanggaran kontrak `VoiceSttProvider.isEnabled()` vs `LlmNluProvider.isEnabled()` (kasus `onnx-local` + Groq STT); ✅ Polimorfisme analisis lokal via `LocalNluAnalyzer`. |
| **I — Interface Segregation** | 7,8 / 10 | **9,0 / 10** | ✅ Hapus workaround non-interface `isSttEnabled()`; ✅ Pisahkan 3 kontrak ramping non-tumpang-tindih: `LlmNluProvider`, `VoiceSttProvider`, `LocalNluAnalyzer`. |
| **D — Dependency Inversion** | 6,2 / 10 | **8,2 / 10** | ✅ Balik arah `common -> module.auth` via `SessionValidationPort` (`0` import `module.*` di `common/`); ✅ Enkapsulasi mutasi saldo (`Account.debit` + `@Setter(AccessLevel.NONE)` + `AccountBalanceService`) & ledger (`LedgerPostingService` + `DebitLedgerPostingCommand`); ✅ Hapus concrete provider di `AiProviderRouter`. |
| **Total Skor Backend** | **7,4 / 10** | **8,5 / 10** | **Seluruh 5 huruf S-O-L-I-D memiliki pembenahan nyata & terverifikasi.** |

---

## 2. Bedah Per Prinsip: S — O — L — I — D (Temuan → Alasan → Solusi)

### S — Single Responsibility Principle (SRP)

#### 1) Temuan
- **S1 — God-Service `AdminCatalogService` (421 LOC, 7 deps, 11 public methods):** Menggabungkan CRUD 4 domain master data berbeda (Bank, Transfer Method, E-Wallet Provider, Badge) + audit diff dalam 1 kelas, padahal controllernya sudah terpisah (`AdminBankController`, `AdminEwalletProviderController`, `AdminBadgeController`). ✅ **Dibenahi di Fase 1**
- **S2 — Raw SQL `JdbcTemplate` di `parser/RecipientSlotResolver.java`:** Kelas parser fuzzy nama penerima langsung menginjeksi `JdbcTemplate` dan mengeksekusi query SQL `SELECT ... FROM RECIPIENTS`. ✅ **Dibenahi di Fase 1**
- **S3 — Campur aduk NLU Chat & Voice STT di `OpenAiCompatibleAiProvider` & `GeminiNativeAiProvider`:** Satu kelas menangani ekstraksi intent JSON sekaligus transkripsi audio multipart dengan 2 konfigurasi API key berbeda. ✅ **Dibenahi di Fase 1**
- **S4 — Backlog Fase 2:** `AdminService` (494 LOC), `Tier0IndonesianParser` (815 LOC), `AssistantIntentResolver` (791 LOC), `AssistantTransferService` (656 LOC), `AssistantMapper` (537 LOC), dan pemindahan settlement e-wallet dari `assistant`. ⏳ **Fase 2**

#### 2) Alasan
- Perubahan aturan bisnis di salah satu katalog admin (mis. validasi alias e-wallet atau sinkronisasi badge) tidak boleh menyentuh logika bank/biaya transfer.
- Layer `parser/` seharusnya pure logic tanpa ketergantungan I/O database (`JdbcTemplate`), konsisten dengan pemisahan repository di `insights`, `privacy`, dan `wrapped`.

#### 3) Solusi (Before vs After)

```mermaid
flowchart LR
    subgraph Before["BEFORE (SRP Violated)"]
        C1["AdminBankController"] --> GOD["AdminCatalogService<br/>(421 LOC, 7 deps, 4 domain)"]
        C2["AdminEwalletProviderController"] --> GOD
        C3["AdminBadgeController"] --> GOD
        P1["parser.RecipientSlotResolver"] -->|"raw SQL"| JDBC["JdbcTemplate"]
    end
    subgraph After["AFTER (1 Class = 1 Responsibility)"]
        C1B["AdminBankController"] --> SB["AdminBankService"]
        C1B --> SM["AdminTransferMethodService"]
        C2B["AdminEwalletProviderController"] --> SE["AdminEwalletProviderService"]
        C3B["AdminBadgeController"] --> SG["AdminBadgeService"]
        P2["parser.RecipientSlotResolver<br/>(pure matching logic)"] --> REPO["repository.RecipientCandidateRepository"]
    end
```

- **Before:** 1 kelas `AdminCatalogService` (421 LOC, 7 deps) + raw string audit event (`"ADMIN_BANK_CREATED"`, dst.); `RecipientSlotResolver` menginjeksi `JdbcTemplate` langsung.
- **After:**
  - `AdminCatalogService.java` **dihapus** dan dipecah menjadi 4 service fokus: `AdminBankService`, `AdminTransferMethodService`, `AdminEwalletProviderService`, `AdminBadgeService` + enum anti-hardcode `AdminCatalogAuditEventEnum`.
  - Query SQL dipindahkan ke `RecipientCandidateRepository` (`module/assistant/repository/`), sehingga `RecipientSlotResolver` 100% pure logic (**0 `JdbcTemplate` di `parser/`**).

---

### O — Open/Closed Principle (OCP)

#### 1) Temuan
- **O1 — Hardcoded `switch` & Concrete Provider di `AiProviderRouter.java`:** Menggunakan `switch (p)` pada raw string (`"onnx-local"`, `"openai-compatible"`, `"gemini"`, `"disabled"`) dan menyuntikkan 4 implementasi konkret langsung. ✅ **Dibenahi di Fase 1**
- **O2 — Backlog Fase 2:** `AssistantService.dispatchIntent()` (`switch` `ParsedAction`), `RateLimitFilter.limitForPath()` (hardcoded kuota), dan `AdminService.EVENT_SUMMARIES`. ⏳ **Fase 2**

#### 2) Alasan
- Menambah vendor AI/STT baru (mis. AWS Bedrock, Azure OpenAI, local Whisper) sebelumnya mewajibkan modifikasi constructor dan 2 blok `switch` di `AiProviderRouter`.

#### 3) Solusi (Before vs After)
- **Before:** `switch (p) { case "onnx-local" -> ... case "openai-compatible" -> ... case "gemini" -> ... }` dengan 4 field konkret.
- **After:** `AiProviderRouter` menggunakan `List<LlmNluProvider>`, `List<VoiceSttProvider>`, `Optional<LocalNluAnalyzer>` (diurutkan dengan `fallbackPriority()`), serta enum `AiProviderTypeEnum` & `AiProviderDefaultEnum`. Menambah provider baru kini cukup menambah 1 bean `@Component` tanpa memodifikasi `AiProviderRouter`.

---

### L — Liskov Substitution Principle (LSP)

#### 1) Temuan
- **L1 — Kontrak `VoiceSttProvider.isEnabled()` tidak konsisten:** Pada `OpenAiCompatibleAiProvider` & `GeminiNativeAiProvider`, `isEnabled()` mengecek status NLU chat, bukan STT. Saat `provider=onnx-local`, `cloudFallbackEnabled=false`, dan Groq STT aktif, `((VoiceSttProvider) provider).isEnabled()` mengembalikan `false` padahal `transcribe()` aktif. ✅ **Dibenahi di Fase 1**
- **L2 — Analisis routing lokal tidak polimorfik:** `AiProviderRouter` memanggil `onnxLocal.analyze()` & `onnxLocal.routingMode()` dari kelas konkret `OnnxLocalNluProvider`. ✅ **Dibenahi di Fase 1**

#### 2) Alasan
- Subtype `VoiceSttProvider` tidak dapat disubstitusi secara aman lewat kontrak interfacenya sendiri, memaksa router memanggil method konkret `isSttEnabled()`.

#### 3) Solusi (Before vs After)
- **Before:** `openAiCompatible.isSttEnabled()` dipanggil langsung di router.
- **After:** `OpenAiCompatibleSttProvider` & `GeminiNativeSttProvider` dipisah dari NLU sehingga `VoiceSttProvider.isEnabled()` 100% jujur mengecek STT; `LocalNluAnalyzer` mengekspose `analyze()` & `routingMode()` secara polimorfik. Terverifikasi oleh `PluggableAiProviderTest.segregatedSttProviderReportsEnabledHonestlyWhenOnnxLocalHasNoCloudFallback`.

---

### I — Interface Segregation Principle (ISP)

#### 1) Temuan
- **I1 — Tabrakan `isEnabled()` & method non-interface `isSttEnabled()`** akibat implementasi ganda `LlmNluProvider` + `VoiceSttProvider`. ✅ **Dibenahi di Fase 1**
- **I2 — Tidak ada interface khusus untuk analisis lokal (`LocalNluAnalyzer`),** sehingga kemampuan routing lokal tidak terpisah dari kontrak NLU umum. ✅ **Dibenahi di Fase 1**
- **I3 — Backlog Fase 2:** `AccountLedgerEntryRepository` (228 LOC) dipakai 5 consumer berbeda. ⏳ **Fase 2**

#### 2) Alasan & Solusi
- Memisahkan 3 kontrak ramping (`LlmNluProvider`, `VoiceSttProvider`, `LocalNluAnalyzer`) menghilangkan 100% referensi `isSttEnabled()` dan mencegah provider cloud dipaksa mengenal kontrak routing lokal ONNX.

---

### D — Dependency Inversion Principle (DIP)

#### 1) Temuan
- **D1 — Arah dependensi terbalik `common -> module.auth` (`JwtAuthenticationFilter.java`):** Shared kernel `common` mengimpor langsung 5 kelas internal `module.auth`. ✅ **Dibenahi di Fase 1**
- **D2 — Cross-module direct repository & entity mutation (`TransfersService`, `TransferLedgerService`, `AssistantEwalletTopupService`):** Modul `transfers` dan `assistant` langsung mengakses `AccountRepository`, memanggil `Account.setEffectiveBalance(...)`, serta langsung menulis ke `AccountLedgerEntryRepository` milik `transactions`. ✅ **Dibenahi di Fase 1**
- **D3 — `AiProviderRouter` bergantung pada 4 kelas konkret provider AI.** ✅ **Dibenahi di Fase 1**
- **D4 — Backlog Fase 2:** Akses baca repository lintas-modul di `admin` & read-query `assistant`. ⏳ **Fase 2**

#### 2) Alasan
- `common` tidak boleh bergantung pada modul fitur (menghindari *cyclic dependency* dan memudahkan migrasi validasi session ke Redis/cache).
- Mutasi saldo rekening dari luar modul `accounts` lewat setter publik berisiko membobol invariant finansial (`effectiveBalance >= 0`).

#### 3) Solusi (Before vs After)

```mermaid
flowchart LR
    subgraph D1_After["D1 AFTER: Port & Adapter"]
        JF["common.security<br/>JwtAuthenticationFilter"] --> SVP["common.security<br/>«interface» SessionValidationPort"]
        ASV["module.auth<br/>AuthSessionValidationAdapter"] -.->|"implements"| SVP
    end
    subgraph D2_After["D2 AFTER: Domain Invariant + Facades"]
        TS["transfers.TransfersService"] --> ABS["accounts.AccountBalanceService"]
        ET["assistant.AssistantEwalletTopupService"] --> ABS
        ABS -->|"account.debit()"| ACC["accounts.Account<br/>(@Setter NONE + AccountErrorEnum)"]
        TL["transfers.TransferLedgerService"] -->|"DebitLedgerPostingCommand"| LPS["transactions.LedgerPostingService"]
        ET -->|"DebitLedgerPostingCommand"| LPS
    end
```

- **D1:** Menambahkan `SessionValidationPort` di `common.security` dan `AuthSessionValidationAdapter` di `module.auth` → **0 import `module.*` di `common/`**.
- **D2:** Mengunci `Account.effectiveBalance` dengan `@Setter(AccessLevel.NONE)`, menambahkan domain method `debit()`/`credit()`/`initializeBalance()` berbasis `AccountErrorEnum`, serta membungkus persistence lewat `AccountBalanceService` (`module.accounts`) dan `LedgerPostingService` + `DebitLedgerPostingCommand` (`module.transactions`) → **0 pemanggilan `setEffectiveBalance` di seluruh codebase**.
- **D3:** `AiProviderRouter` hanya menginjeksi `List<LlmNluProvider>`, `List<VoiceSttProvider>`, dan `Optional<LocalNluAnalyzer>`.

---

## 3. Daftar Lengkap File Baru, Dimodifikasi & Dihapus

- **`[NEW]` (17 file):**
  - **S:** `AdminCatalogAuditEventEnum.java`, `AdminBankService.java`, `AdminTransferMethodService.java`, `AdminEwalletProviderService.java`, `AdminBadgeService.java`, `RecipientCandidateRepository.java`
  - **O/L/I:** `AiProviderTypeEnum.java`, `AiProviderDefaultEnum.java`, `LocalNluAnalyzer.java`, `OpenAiCompatibleSttProvider.java`, `GeminiNativeSttProvider.java`
  - **D:** `SessionValidationPort.java`, `AuthSessionValidationAdapter.java`, `AccountErrorEnum.java`, `AccountBalanceService.java`, `DebitLedgerPostingCommand.java`, `LedgerPostingService.java`
  - **Test:** `SolidPhase1RefactoringUnitTest.java`
- **`[DELETE]` (1 file):** `AdminCatalogService.java`
- **`[MODIFY]`:** `JwtAuthenticationFilter.java`, `Account.java`, `TransfersService.java`, `TransferLedgerService.java`, `AssistantEwalletTopupService.java`, `AdminBankController.java`, `AdminEwalletProviderController.java`, `AdminBadgeController.java`, `RecipientSlotResolver.java`, `LlmNluProvider.java`, `VoiceSttProvider.java`, `OpenAiCompatibleAiProvider.java`, `GeminiNativeAiProvider.java`, `OnnxLocalNluProvider.java`, `DisabledAiProvider.java`, `AiProviderRouter.java`, dan 9 file unit test terkait.

---

## 4. Hasil Verifikasi Aktual

```bash
./mvnw -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false test
```

- **Full Backend Unit Tests:** **488 / 488 PASSED** (`Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`).
- **Static Checks (7/7 PASS):**
  1. `common -> module.*` imports: **0**
  2. `setEffectiveBalance` di `src/`: **0**
  3. `isSttEnabled` di `src/`: **0**
  4. Concrete cloud providers di `AiProviderRouter`: **0**
  5. Raw provider strings di `AiProviderRouter`: **0**
  6. `JdbcTemplate` di `module/assistant/parser/`: **0**
  7. `AdminCatalogService.java`: **Dihapus & 0 pemakaian kode**
