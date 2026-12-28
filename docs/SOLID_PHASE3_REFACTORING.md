# Dokumentasi Pembenahan Prinsip S-O-L-I-D Fase 3 (`nara-services`)

> Dokumen ini melanjutkan [SOLID_PHASE1_REFACTORING.md](SOLID_PHASE1_REFACTORING.md) dan [SOLID_PHASE2_REFACTORING.md](SOLID_PHASE2_REFACTORING.md) dengan dekomposisi **SRP (S)** pada dua kelas terbesar di jantung `module/assistant`: `Tier0IndonesianParser` (815 LOC) dan `AssistantIntentResolver` (791 LOC), disertai 2 automated architecture guard baru.
>
> **Jaminan Flow:** **0 migrasi DB**, **0 perubahan endpoint/kontrak API/mobile**, **0 perubahan urutan resolusi NLU**, dan seluruh **500 / 500 unit test PASS**.

---

## 1. Evolusi Skor SOLID Lengkap (Awal → Fase 1 → Fase 2 → Fase 3)

| Prinsip SOLID | Awal | Fase 1 | Fase 2 | **Fase 3 (Final)** | Status |
|---|:---:|:---:|:---:|:---:|:---:|
| **S — Single Responsibility** | 6,5 | 8,0 | 8,8 | **9,3 / 10** | Sangat Baik |
| **O — Open/Closed** | 7,0 | 8,2 | 9,2 | **9,2 / 10** | Sangat Baik |
| **L — Liskov Substitution** | 8,0 | 9,2 | 9,2 | **9,2 / 10** | Sangat Baik |
| **I — Interface Segregation** | 7,8 | 9,0 | 9,0 | **9,0 / 10** | Sangat Baik |
| **D — Dependency Inversion & Governance** | 6,2 | 8,2 | 9,0 | **9,2 / 10** | Sangat Baik |
| **Total Skor Backend** | **7,4** | **8,5** | **9,0** | **9,2 / 10** | **Production / Enterprise Grade** |

---

## 2. Detail Pembenahan Fase 3 (Temuan → Alasan → Solusi Before/After)

### S — Dekomposisi `Tier0IndonesianParser` (815 LOC → 423 LOC, −48%)

#### 1) Temuan
- `Tier0IndonesianParser.java` sebelumnya berukuran **815 LOC** dan menumpuk 4 tanggung jawab berbeda dalam 1 kelas:
  1. Normalisasi teks chat Indonesia (kamus `/nlu/known-words.txt`, 20 singkatan chat, *elongation collapse*, typo lexicon edit-distance 1–2).
  2. Parsing kriteria query mutasi (12 nama bulan, `hari ini`/`kemarin`/`minggu ini`/`tahun lalu`, 25+ merchant, kategori belanja, counterparty `ke`/`dari`, arah pemasukan vs pengeluaran).
  3. Parsing nominal rupiah kompleks (satuan `rb`/`jt`, kata angka, konflik nominal, revisi `"dari X jadi Y"`).
  4. Klasifikasi intent Tier-0 & ekstraksi slot penerima/e-wallet.

#### 2) Alasan
- Perubahan kamus typo/singkatan chat tidak seharusnya menyentuh logika jendela tanggal mutasi, dan penambahan merchant/kategori mutasi tidak seharusnya mengubah kode parsing nominal transfer.
- Mempertahankan `Tier0IndonesianParser` sebagai facade publik menjamin **0 breaking changes** untuk seluruh pemanggil & unit test yang ada.

#### 3) Solusi (Before vs After)

```mermaid
flowchart LR
    subgraph Before["BEFORE (1 Monolith Parser)"]
        T0_1["Tier0IndonesianParser<br/>(815 LOC: normalizer + mutation parser + amount + intent + slots)"]
    end
    subgraph After["AFTER (3 Focused Pure Components)"]
        T0_2["Tier0IndonesianParser<br/>(423 LOC: intent classifier + amount/recipient/ewallet)"]
        NORM["IndonesianTextNormalizer<br/>(167 LOC: abbreviations + elongation + typo lexicon)"]
        MUT["MutationCriteriaParser<br/>(242 LOC: date windows + months + merchants + counterparty)"]
        T0_2 --> NORM
        T0_2 --> MUT
    end
```

- **`[NEW]`** `module/assistant/parser/IndonesianTextNormalizer.java` (**167 LOC**) — menangani penuh `normalizeTypos()` & `collapseElongation()`.
- **`[NEW]`** `module/assistant/parser/MutationCriteriaParser.java` (**242 LOC**) — menangani penuh `parse(message, nowWib, exactAmount)` & `isLastTimeQuestion()`.
- **`[MODIFY]`** `module/assistant/parser/Tier0IndonesianParser.java` (**423 LOC**) — menyuntikkan kedua kolaborator via `@Autowired` (dengan constructor default no-arg untuk kompatibilitas unit test).

---

### S — Dekomposisi `AssistantIntentResolver` (791 LOC → 375 LOC, −53%, 0 Inline Regex)

#### 1) Temuan
- `AssistantIntentResolver.java` sebelumnya berukuran **791 LOC**, memiliki **10 dependencies**, dan menyimpan **12 `Pattern.compile(...)` regex inline** untuk mencampur 3 tanggung jawab:
  1. Orkestrasi pipeline NLU, Tier-0 + ONNX routing (`shadow`/`ask`/`enforce`), klarifikasi routing choice, & sanitasi fallback LLM.
  2. Seluruh resolusi *multi-turn follow-up* (konfirmasi saran penerima, revisi draf aktif, pelengkapan pending slot nominal/penerima, modifikasi mutasi lanjutan).
  3. Seluruh layanan *self-service* deterministik (info biaya/limit, kalkulator simulasi tabungan, FAQ BNI/wondr, dan tombol menu shortcut).

#### 2) Alasan
- Menambah atau menyetel regex follow-up percakapan atau logika FAQ/menu shortcut sebelumnya memaksa tim mengedit kelas inti orkestrator NLU yang sensitif terhadap guardrail & kebijakan routing ONNX.

#### 3) Solusi (Before vs After)

```mermaid
flowchart LR
    subgraph Before["BEFORE (791 LOC, 10 deps, 12 inline regex)"]
        AIR1["AssistantIntentResolver<br/>(pipeline + ONNX + LLM + 4 follow-ups + 5 self-service)"]
    end
    subgraph After["AFTER (3 Focused Resolvers, 0 regex di Orchestrator)"]
        AIR2["AssistantIntentResolver<br/>(375 LOC: pipeline + ONNX routing + LLM fallback)"]
        FUP["resolver.AssistantFollowUpResolver<br/>(345 LOC: suggestion, draft revision, pending slot, mutation follow-up)"]
        SSR["resolver.AssistantSelfServiceResolver<br/>(132 LOC: service info, calculator, FAQ, menu shortcuts)"]
        AIR2 --> FUP
        AIR2 --> SSR
    end
```

- **`[NEW]`** `module/assistant/service/resolver/AssistantFollowUpResolver.java` (**345 LOC**).
- **`[NEW]`** `module/assistant/service/resolver/AssistantSelfServiceResolver.java` (**132 LOC**).
- **`[MODIFY]`** `module/assistant/service/AssistantIntentResolver.java` (**375 LOC**, **0 `Pattern.compile`**) — mempertahankan constructor lama demi 100% kompatibilitas unit test.

---

### D & Governance — 2 Automated Architecture Guard Baru (Total 9 Guards)

Ditambahkan di [SolidArchitectureBoundaryUnitTest.java](../src/test/java/id/bni/nara/unit/SolidArchitectureBoundaryUnitTest.java):
8. `tier0ParserDelegatesNormalizationAndMutationCriteriaToFocusedComponents` — mengunci `Tier0IndonesianParser < 450 LOC` dan wajib delegasi ke `IndonesianTextNormalizer` & `MutationCriteriaParser`.
9. `assistantIntentResolverDelegatesFollowUpsAndSelfServiceWithoutInlineRegexes` — mengunci `AssistantIntentResolver < 400 LOC`, **0 `Pattern.compile(`**, dan wajib delegasi ke `AssistantFollowUpResolver` & `AssistantSelfServiceResolver`.

---

## 3. Hasil Verifikasi Aktual

```bash
./mvnw -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false test
```

- **Full Backend Unit Tests:** **500 / 500 PASSED** (`Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` dalam 47,0 s).
- Termasuk: `Tier0IndonesianParserTest`, `EdgeCaseTest` (133/133), `AssistantServiceUnitTest` (25/25), `AssistantTransferAndAnalyticsUnitTest`, `SahabatWondrFeaturesUnitTest` (8/8), `TransferFollowUpServiceTest`, `RoutingReplayTest`, `WondrFaqServiceTest` (28/28), dan `SolidArchitectureBoundaryUnitTest` (**9/9 PASS**).
