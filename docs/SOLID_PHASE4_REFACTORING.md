# Dokumentasi Pembenahan Prinsip S-O-L-I-D Fase 4 (`nara-services`)

> Dokumen ini melanjutkan [SOLID_PHASE1_REFACTORING.md](SOLID_PHASE1_REFACTORING.md), [SOLID_PHASE2_REFACTORING.md](SOLID_PHASE2_REFACTORING.md), dan [SOLID_PHASE3_REFACTORING.md](SOLID_PHASE3_REFACTORING.md) dengan **5 quick-win hardening & standarisasi akhir** lengkap dengan **Temuan → Alasan → Solusi (Before vs After)** tanpa mengubah satu pun flow bisnis, kontrak API/mobile, error code, maupun skema database.

---

## 1. Evolusi Skor SOLID Lengkap (Awal → Fase 1 → Fase 2 → Fase 3 → Fase 4)

| Prinsip SOLID | Awal | Fase 1 | Fase 2 | Fase 3 | **Fase 4 (Final)** |
|---|:---:|:---:|:---:|:---:|:---:|
| **S — Single Responsibility** | 6,5 | 8,0 | 8,8 | 9,3 | **9,5 / 10** |
| **O — Open/Closed** | 7,0 | 8,2 | 9,2 | 9,2 | **9,2 / 10** |
| **L — Liskov Substitution** | 8,0 | 9,2 | 9,2 | 9,2 | **9,2 / 10** |
| **I — Interface Segregation** | 7,8 | 9,0 | 9,0 | 9,0 | **9,0 / 10** |
| **D — Dependency Inversion & Governance** | 6,2 | 8,2 | 9,0 | 9,2 | **9,4 / 10** |
| **Total Skor Backend** | **7,4** | **8,5** | **9,0** | **9,2** | **9,3 / 10** |

---

## 2. Detail 5 Pembenahan Fase 4 (Temuan → Alasan → Solusi Before/After)

### 1) S (SRP) — Ekstrak `SecurityEventRepository` dari `SecurityEventService`

- **Temuan:** `SecurityEventService` adalah **satu-satunya service tersisa di seluruh repo** yang masih memakai raw `JdbcTemplate` langsung di layer `service/`.
- **Alasan:** Satu kelas mencampur dua tanggung jawab berbeda: (a) orkestrasi transaksi `REQUIRES_NEW` + serialisasi `Map -> JSON`, dan (b) query SQL mentah `INSERT INTO SECURITY_EVENTS ...`. Dengan memindahkannya ke `@Repository`, 100% seluruh `module/*/service/` dan `parser/` kini konsisten bebas `JdbcTemplate`.

**BEFORE (`module/auth/service/SecurityEventService.java`):**
```java
@Service
@RequiredArgsConstructor
public class SecurityEventService {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(String userId, String sessionId, String draftId,
                                    String eventType, String ipAddress, Map<String, Object> detail) {
        jdbcTemplate.update(
                """
                INSERT INTO SECURITY_EVENTS (user_id, session_id, draft_id, event_type, ip_address, detail_json)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                userId, sessionId, draftId, eventType, ipAddress, serializeDetail(detail)
        );
    }
}
```

**AFTER (`SecurityEventRepository` + `SecurityEventService`):**
```java
// [NEW] module/auth/repository/SecurityEventRepository.java
@Repository
@RequiredArgsConstructor
public class SecurityEventRepository {
    private final JdbcTemplate jdbcTemplate;

    public void insert(String userId, String sessionId, String draftId,
                       String eventType, String ipAddress, String detailJson) {
        jdbcTemplate.update(
                """
                INSERT INTO SECURITY_EVENTS (user_id, session_id, draft_id, event_type, ip_address, detail_json)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                userId, sessionId, draftId, eventType, ipAddress, detailJson
        );
    }
}

// [MODIFY] module/auth/service/SecurityEventService.java (0 JdbcTemplate!)
@Service
@RequiredArgsConstructor
public class SecurityEventService {
    private final SecurityEventRepository securityEventRepository;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSecurityEvent(String userId, String sessionId, String draftId,
                                    String eventType, String ipAddress, Map<String, Object> detail) {
        securityEventRepository.insert(userId, sessionId, draftId, eventType, ipAddress, serializeDetail(detail));
    }
}
```

---

### 2) S (SRP) + Anti-Hardcode — Standarisasi Modul `gamification`

- **Temuan:** `GamificationService` (408 LOC) menyimpan banyak magic string & magic number (`"OFFERED"`, `"ACTIVE"`, `"CLAIMED"`, `"SPEND_CAP"`, `"AVAILABLE"`, `"USED"`, `"vch_"`, `150`, `25`, `60`, `30`, `3`) serta melakukan mapping DTO langsung di dalam service.
- **Alasan:** Menyeragamkan gaya kode dengan modul `transactions`/`transfers`/`assistant`, mengurangi risiko typo status/policy, dan memisahkan logika bisnis quest/voucher dari transformasi DTO.

**BEFORE (`GamificationService.java` — 408 LOC, magic strings + inline DTO mapping):**
```java
private static final int QUEST_CLAIM_XP = 150;
private static final String SPEND_CAP = "SPEND_CAP";

if ("OFFERED".equals(quest.getStatus())) {
    quest.setStatus("ACTIVE");
    if (SPEND_CAP.equals(quest.getQuestType())) { ... }
}
voucher.setId("vch_" + CryptoHashUtil.newUuid().substring(0, 8));
voucher.setStatus("AVAILABLE");
// ... + 100 baris inline mapping QuestItemDto / BadgeItemDto / VoucherItemDto / AssistantRpgProfileDto
```

**AFTER (`*Enum` + `GamificationMapper` + `GamificationService` — 330 LOC):**
```java
// [NEW] QuestStatusEnum, QuestTypeEnum, VoucherStatusEnum, GamificationPolicyEnum
// [NEW] GamificationMapper (152 LOC) -> toQuestDto(), toBadgeDto(), toVoucherDto(), toRpgProfileDto()

if (QuestStatusEnum.OFFERED.name().equals(quest.getStatus())) {
    quest.setStatus(QuestStatusEnum.ACTIVE.name());
    if (QuestTypeEnum.SPEND_CAP.name().equals(quest.getQuestType())) { ... }
}
voucher.setId(GamificationPolicyEnum.VOUCHER_ID_PREFIX + CryptoHashUtil.newUuid().substring(0, 8));
voucher.setStatus(VoucherStatusEnum.AVAILABLE.name());
return gamificationMapper.toVoucherDto(voucher);
```

---

### 3) DRY & Konsistensi Audit IP — `ClientIpResolver`

- **Temuan:** `TransfersController` memakai `httpServletRequest.getRemoteAddr()` langsung, sedangkan `RateLimitFilter` membaca header `X-Forwarded-For` terlebih dahulu.
- **Alasan:** Saat berjalan di belakang reverse proxy / AWS ALB / Nginx, `getRemoteAddr()` hanya mencatat IP internal load balancer sehingga audit keamanan transfer tidak akurat.

**BEFORE (`TransfersController.java` & `RateLimitFilter.java`):**
```java
// TransfersController.java
String clientIpAddress = httpServletRequest.getRemoteAddr();

// RateLimitFilter.java (logika duplikat berbeda)
String forwarded = request.getHeader("X-Forwarded-For");
if (forwarded != null && !forwarded.isBlank()) {
    return forwarded.split(",")[0].trim();
}
return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
```

**AFTER (`common/util/ClientIpResolver.java`):**
```java
// [NEW] common/util/ClientIpResolver.java
public final class ClientIpResolver {
    public static String resolve(HttpServletRequest request) {
        if (request == null) return "unknown";
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}

// Dipakai seragam di TransfersController.java & RateLimitFilter.java:
String clientIpAddress = ClientIpResolver.resolve(httpServletRequest);
```

---

### 4) Production Security Hardening — CORS & `ProductionSecurityGuard`

- **Temuan:** `SecurityConfig` memanggil `corsConfig.setAllowedOriginPatterns(List.of("*"))` sebagai fallback bersama `allowCredentials(true)`, dan `ProductionSecurityGuard` belum menolak wildcard `*` pada `NARA_CORS_ALLOWED_ORIGINS` di luar profile `dev`/`test`.
- **Alasan:** Kombinasi wildcard origin + `allowCredentials(true)` membuka risiko CORS misconfiguration di production (AWS). Fail-fast saat startup lebih aman daripada berjalan dengan konfigurasi terbuka.

**BEFORE (`SecurityConfig.java` & `ProductionSecurityGuard.java`):**
```java
// SecurityConfig.java
corsConfig.setAllowedOriginPatterns(List.of("*"));
if (!props.allowedOriginList().isEmpty()) {
    corsConfig.setAllowedOriginPatterns(props.allowedOriginList());
}

// ProductionSecurityGuard.java — hanya cek placeholder "change-this" di JWT secret
```

**AFTER (`SecurityConfig.java` & `ProductionSecurityGuard.java`):**
```java
// SecurityConfig.java — tidak ada fallback wildcard "*"
corsConfig.setAllowedOriginPatterns(props.allowedOriginList());

// ProductionSecurityGuard.java — fail-fast jika CORS mengandung "*" di luar dev/test
boolean hasWildcardOrigin = props.allowedOriginList().stream()
        .anyMatch(origin -> "*".equals(origin) || origin.contains("*"));
if (hasWildcardOrigin) {
    throw new IllegalStateException(
            "NARA_CORS_ALLOWED_ORIGINS must not contain wildcard '*' outside dev/test profiles."
    );
}
```

---

### 5) Memory Safety — Bounded `InsightsService.highlightFeedbackStore`

- **Temuan:** `highlightFeedbackStore` memakai `ConcurrentHashMap` tanpa batas jumlah entri.
- **Alasan:** Mencegah *unbounded memory growth* / *memory leak* pada proses backend jangka panjang tanpa harus menambah tabel DB baru.

**BEFORE (`InsightsService.java`):**
```java
public InsightFeedbackDataDto submitFeedback(String userId, String highlightId, String feedback) {
    highlightFeedbackStore.put(feedbackKey(userId, highlightId), feedback);
    return new InsightFeedbackDataDto(highlightId, feedback);
}
```

**AFTER (`InsightsService.java`):**
```java
private static final int MAX_FEEDBACK_ENTRIES = 5_000;

public InsightFeedbackDataDto submitFeedback(String userId, String highlightId, String feedback) {
    String key = feedbackKey(userId, highlightId);
    if (highlightFeedbackStore.size() >= MAX_FEEDBACK_ENTRIES && !highlightFeedbackStore.containsKey(key)) {
        highlightFeedbackStore.clear();
    }
    highlightFeedbackStore.put(key, feedback);
    return new InsightFeedbackDataDto(highlightId, feedback);
}
```

---

## 3. Hasil Verifikasi Aktual

```bash
./mvnw -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false test
```

- **Full Backend Unit Tests:** **502 / 502 PASSED** (`Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` dalam 46,6 s).
- **Automated Architecture Guards:** **10 / 10 PASS** (`SolidArchitectureBoundaryUnitTest`), termasuk:
  - `parsersAndAllServicesNeverUseJdbcTemplateDirectly` (diperluas ke **seluruh `module/*/service/` dan `parser/`**)
  - `gamificationServiceUsesEnumsAndMapperWithoutRawStatusLiterals`
- **Flow Parity:** 0 endpoint berubah, 0 skema DB berubah, 0 error code berubah.
