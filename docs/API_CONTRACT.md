# NARA (*Sahabat Wondr*) — API Contract

Kontrak API resmi untuk backend **NARA (*Sahabat Wondr*)** berbasis Java 25, Spring Boot `4.2.0`, dan Oracle Database 23ai Free.

> **Artefak Terkait:**
> - Spesifikasi OpenAPI 3.0.3 (YAML): [openapi.yaml](./openapi.yaml)
> - Live Swagger UI: `http://localhost:8080/swagger-ui.html`
> - Live OpenAPI JSON: `http://localhost:8080/v3/api-docs`
> - Postman Collection & Environment: [NARA_ALP_Postman_Collection.json](./NARA_ALP_Postman_Collection.json) · [NARA_ALP_Local.postman_environment.json](./NARA_ALP_Local.postman_environment.json)
> - Panduan Database Lokal: [DATABASE_DOCKER.md](./DATABASE_DOCKER.md)

---

## 1. Konvensi Umum

| Item | Nilai / Aturan |
|---|---|
| **Base URL (Local)** | `http://localhost:8080/api/v1` |
| **Content-Type** | `application/json; charset=UTF-8` (kecuali endpoint Voice menggunakan `multipart/form-data`) |
| **Timezone & Timestamp** | `Asia/Jakarta` (`WIB` / `UTC+07:00`) untuk waktu bisnis; field `ApiResponse.timestamp` & `ErrorResponse.timestamp` menggunakan ISO-8601 UTC (`Instant`) |
| **Mata Uang** | `IDR` dalam bilangan bulat (`long`, tanpa desimal sen di DTO API) |
| **Upload Audio Maksimal** | `5 MB` per file (`6 MB` total multipart request) |

---

## 2. Standar Response Envelope

Seluruh endpoint `/api/v1/**` mengembalikan struktur pembungkus seragam `ApiResponse<T>` (`@JsonInclude(NON_NULL)`).

### Sukses
```json
{
  "success": true,
  "data": { },
  "pagination": {
    "page": 0,
    "size": 20,
    "totalElements": 42,
    "totalPages": 3,
    "hasNext": true,
    "hasPrevious": false
  },
  "timestamp": "2026-12-04T09:00:00Z"
}
```

### Error
```json
{
  "success": false,
  "error": {
    "errorCode": "NARA-4003",
    "message": "The PIN you entered is incorrect.",
    "path": "/api/v1/auth/login",
    "timestamp": "2026-12-04T09:00:00Z",
    "traceId": "trc_9a8b7c6d5e4f",
    "validationErrors": [
      {
        "field": "pin",
        "message": "PIN must be 6 digits.",
        "rejectedValue": null
      }
    ],
    "details": {
      "remainingAttempts": 2
    }
  },
  "timestamp": "2026-12-04T09:00:00Z"
}
```
> **Keamanan Validasi:** Field sensitif (`pin`, `password`, `refreshToken`, `biometricToken`, `authorization`) selalu memiliki `rejectedValue: null` pada `validationErrors` dan diredaksi pada log server.

---

## 3. Autentikasi, Siklus Sesi & RBAC

### A. Jenis Endpoint
- **Publik (`permitAll`):** `POST /auth/login`, `POST /auth/biometric`, `POST /auth/refresh`, `GET /promos`, serta `/swagger-ui/**`, `/v3/api-docs/**`, `/actuator/health`.
- **Terautentikasi (`CUSTOMER` / `ADMIN`):** Seluruh endpoint `/api/v1/**` lainnya wajib mengirim header `Authorization: Bearer <accessToken>`.
- **Khusus Admin (`ROLE_ADMIN`):** Seluruh endpoint `/api/v1/admin/**`. Role `CUSTOMER` mendapat `403 FORBIDDEN` (`NARA-4004`).

### B. Siklus Access & Refresh Token
1. Login (`/auth/login` atau `/auth/biometric`) menghasilkan `accessToken` (JWT, default `900s` / 15 menit) berisi klaim `sub` (`userId`), `email`, `role`, dan `sid` (`sessionId`), serta `refreshToken` acak (opaque, default 7 hari) yang hash SHA-256-nya disimpan di `AUTH_SESSIONS`.
2. **Validasi Per-Request di `JwtAuthenticationFilter`:** Setiap request terautentikasi memverifikasi tanda tangan JWT **sekaligus** mengecek ke DB bahwa sesi `sid` ada, belum `revoked_at`, belum `expires_at`, dan `USERS.status = 'ACTIVE'`. Setelah logout, replay detection, atau penguncian akun oleh admin, access token langsung tertolak seketika (`401 NARA-4017` atau `403 NARA-4011`).
3. **Refresh Token Rotation & Anti-Replay (`/auth/refresh`):** Menggunakan *row-level lock* (`SELECT ... FOR UPDATE`), mengecek `USERS.status = 'ACTIVE'`, mencabut token lama, lalu menerbitkan pasangan `accessToken` + `refreshToken` baru. Pemakaian ulang token lama langsung mencabut **seluruh sesi aktif** milik user dan mencatat event `REFRESH_REPLAY_DETECTED`.
4. **PIN Lockout:** Salah PIN 3× berturut-turut memblokir akun sementara selama **15 menit** (`423 NARA-4008`), mencabut semua sesi aktif, dan juga memblokir `POST /auth/biometric`.

---

## 4. Header Khusus, Idempotency & Rate Limiting

### Header Wajib Eksekusi Finansial
| Header | Wajib pada | Fungsi |
|---|---|---|
| `Authorization` | Semua endpoint non-publik | `Bearer <accessToken>` |
| `Idempotency-Key` | `POST /transfers/execute`, `POST /assistant/topup-bill/execute` | Mencegah debit ganda saat retry jaringan (unik per user + transaksi) |

### Kebijakan Rate Limiting (`RateLimitFilter` — Token Bucket per Menit)
Subjek rate limit dihitung berdasarkan `userId` (jika sudah terautentikasi) atau IP client (`X-Forwarded-For` / `remoteAddr`). Melebihi batas mengembalikan `429 Too Many Requests` (`NARA-4009`, `details.retryAfterSeconds = 60`).

| Method & Path | Batas |
|---|---|
| `POST /api/v1/auth/login` | `20 req / menit` |
| `POST /api/v1/auth/biometric` | `20 req / menit` |
| `POST /api/v1/transfers/inquiry` | `40 req / menit` |
| `POST /api/v1/transfers/execute` | `15 req / menit` |
| `POST /api/v1/assistant/topup-bill/execute` | `15 req / menit` |

---

## 5. Katalog Kode Error (`ErrorCodeEnum`)

| Error Code | HTTP Status | Pesan Standar | Keterangan / Penanganan Client |
|---|---|---|---|
| `NARA-4000` | `400 Bad Request` | `Invalid request data.` | Periksa `validationErrors` atau format JSON/multipart |
| `NARA-4001` | `401 Unauthorized` | `Invalid or expired session. Please log in again.` | Token rusak / tidak ada otorisasi — arahkan ke login |
| `NARA-4002` | `401 Unauthorized` | `Session has expired. Refreshing token...` | Access token habis — panggil `POST /auth/refresh` |
| `NARA-4003` | `401 Unauthorized` | `The PIN you entered is incorrect.` | Tampilkan `details.remainingAttempts` ke pengguna |
| `NARA-4004` | `403 Forbidden` | `Access denied. You do not have permission for this resource.` | Role tidak mencukupi (mis. akses `/admin/**`) |
| `NARA-4005` | `404 Not Found` | `Data not found.` | Target/rekening/penerima/draft tidak ditemukan |
| `NARA-4006` | `409 Conflict` | `Transaction has already been processed.` | Idempotency/draft/quest sudah pernah dieksekusi/diklaim |
| `NARA-4007` | `422 Unprocessable Content` | `Insufficient account balance.` | Saldo efektif rekening sumber tidak cukup |
| `NARA-4008` | `423 Locked` | `Your PIN is temporarily locked.` | Tampilkan waktu buka blokir dari `details.lockedUntil` |
| `NARA-4009` | `429 Too Many Requests` | `Too many requests. Please wait a moment before trying again.` | Tahan request selama `details.retryAfterSeconds` |
| `NARA-4010` | `401 Unauthorized` | `Invalid email or PIN.` | Email tidak terdaftar |
| `NARA-4011` | `403 Forbidden` | `Account is inactive or locked. Please contact BNI support.` | Akun berstatus `LOCKED` atau `CLOSED` |
| `NARA-4012` | `401 Unauthorized` | `Invalid biometric token.` | Format token biometrik tidak valid (`<12` karakter / dummy) |
| `NARA-4013` | `401 Unauthorized` | `Device is not enrolled for biometric login. Please log in with PIN.` | Perangkat belum enroll biometrik |
| `NARA-4014` | `401 Unauthorized` | `User not found.` | Data user tidak ditemukan saat login/refresh |
| `NARA-4015` | `401 Unauthorized` | `User credentials not found.` | Kredensial user tidak ditemukan |
| `NARA-4016` | `401 Unauthorized` | `Invalid refresh token.` | Refresh token tidak cocok di DB |
| `NARA-4017` | `401 Unauthorized` | `Invalid session. Please log in again.` | Sesi revoked/replay/tidak valid — hapus token lokal & login ulang |
| `NARA-4018` | `401 Unauthorized` | `Refresh token has expired. Please log in again.` | Refresh token melewati 7 hari — login ulang |
| `NARA-4019` | `404 Not Found` | `Resource or endpoint not found.` | Path endpoint tidak tersedia |
| `NARA-4020` | `405 Method Not Allowed` | `HTTP method is not allowed for this endpoint.` | Method HTTP tidak didukung pada endpoint ini |
| `NARA-4021` | `400 Bad Request` | `Invalid request format or missing required header.` | Body JSON rusak, tipe argumen salah, atau header/param wajib kosong |
| `NARA-4022` | `400 Bad Request` | `Invalid date or period format. Use YYYY-MM-DD or YYYY-MM.` | Format parameter `startDate`, `endDate`, `month`, atau `period` tidak valid |
| `NARA-4023` | `400 Bad Request` | `Uploaded audio file exceeds the maximum limit of 5MB.` | Ukuran file audio melebihi batas maksimal 5MB |
| `NARA-5000` | `500 Internal Server Error` | `An internal system error occurred. Please try again later.` | Catat `traceId` untuk investigasi server |
| `NARA-5001` | `503 Service Unavailable` | `Feature is currently unavailable.` | Endpoint prototype compat di luar MVP produksi |

---

## 6. Spesifikasi Endpoint per Modul (44 Endpoint)

### A. Authentication (5 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `POST` | `/api/v1/auth/login` | Publik | Login email + PIN 6-digit (20 req/m) |
| `POST` | `/api/v1/auth/biometric` | Publik | Login dengan `deviceId` + `biometricToken` (20 req/m) |
| `POST` | `/api/v1/auth/biometric/enroll` | Bearer | Daftarkan token biometrik perangkat |
| `POST` | `/api/v1/auth/refresh` | Publik | Rotasi single-use refresh token |
| `POST` | `/api/v1/auth/logout` | Bearer | Cabut sesi aktif saat ini |

**Contoh `POST /api/v1/auth/login`:**
```json
// Request
{
  "email": "nara.demo@example.com",
  "pin": "123456",
  "deviceId": "wondr-rn-device-001"
}

// Response 200 OK
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "refreshToken": "f7c2b1...",
    "expiresIn": 900,
    "user": {
      "id": "usr_01",
      "fullName": "Nara Pratama",
      "displayName": "Nara",
      "initials": "NP",
      "poin": 1250,
      "role": "CUSTOMER"
    }
  },
  "timestamp": "2026-12-04T09:00:00Z"
}
```

---

### B. Accounts, Promos & Growth (4 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/accounts` | Bearer | Daftar rekening nasabah (`id`, `maskedAccountNumber`, `effectiveBalance`, `cardTheme`) |
| `GET` | `/api/v1/ewallets/summary` | Bearer | Ringkasan e-wallet tertaut (`providerCode`, `isLinked`, `balance`) |
| `GET` | `/api/v1/promos?placement=prelogin\|dashboard` | Publik | Daftar promo |
| `GET` | `/api/v1/growth/overview` | Bearer | Portofolio & katalog produk tabungan/investasi Growth |

---

### C. Transfers & Recipients (6 Endpoint — HITL 2-Tahap)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/transfers/banks` | Bearer | Daftar bank tujuan yang didukung |
| `GET` | `/api/v1/transfers/recipients?tab=saved\|recent&q=...` | Bearer | Buku kontak penerima (`savedLimit`, `savedCount`, `items`) |
| `POST` | `/api/v1/transfers/recipients` | Bearer | Simpan penerima baru (`201 Created`) |
| `DELETE` | `/api/v1/transfers/recipients/{recipientId}` | Bearer | Soft delete penerima tersimpan |
| `POST` | `/api/v1/transfers/inquiry` | Bearer | Inquiry tujuan (`ACCOUNT` / `PROXY`) & buat draft 5 menit (40 req/m) |
| `POST` | `/api/v1/transfers/execute` | Bearer + `Idempotency-Key` | Eksekusi transfer atomik dengan `inquiryToken` & PIN (15 req/m) |

**Contoh Alur `POST /api/v1/transfers/inquiry` → `POST /api/v1/transfers/execute`:**
```json
// Inquiry Request
{
  "type": "ACCOUNT",
  "bankCode": "009",
  "accountNumber": "2000000001",
  "transferMethod": "INTERNAL"
}

// Execute Request (Header: Idempotency-Key: idem-20261204-0001)
{
  "inquiryToken": "inq_8f7e6d5c...",
  "sourceAccountId": "acc_01",
  "amount": 100000,
  "transferMethod": "INTERNAL",
  "purposeCode": "OTHERS",
  "note": "Bayar makan",
  "pin": "123456"
}
```

---

### D. Transaction History (1 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/transactions/history` | Bearer | Mutasi terfilter via query `month`, `sourceIds`, `periodPreset`, `startDate`, `endDate`, `methods`, `statuses` |

---

### E. Insight & Financial Recap (6 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/insights/highlight` | Bearer | Highlight insight keuangan aktif |
| `POST` | `/api/v1/insights/highlight/{id}/feedback` | Bearer | Kirim feedback (`{"feedback": "LIKE" \| "DISLIKE"}`) |
| `GET` | `/api/v1/insights/recap?period=YYYY-MM&accountIds=ALL&type=EXPENSE\|INCOME` | Bearer | Rekap keuangan deterministik |
| `GET` | `/api/v1/insights/recap/categories/{categoryCode}` | Bearer | Drill-down transaksi per kategori |
| `GET` | `/api/v1/insights/recap/settings` | Bearer | Ambil pengaturan tanggal mulai siklus (1–28) & notifikasi |
| `PUT` | `/api/v1/insights/recap/settings` | Bearer | Simpan pengaturan siklus Rekap Keuanganmu |

---

### F. Sahabat Wondr Assistant (4 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `POST` | `/api/v1/assistant/chat` | Bearer | Chat NLU (`sessionId`, `message`, opsional `preferredSourceAccountId`, `selectedOptionId`, `intentHint`) |
| `POST` | `/api/v1/assistant/voice/transcribe` | Bearer (`multipart/form-data`) | Transkripsi audio stateless di RAM (`audio`, `sessionId`, `durationSec`) |
| `POST` | `/api/v1/assistant/voice` | Bearer (`multipart/form-data`) | One-step STT + NLU (`audio`, `sessionId`, `durationSec`, `preferredSourceAccountId`) |
| `POST` | `/api/v1/assistant/topup-bill/execute` | Bearer + `Idempotency-Key` | Eksekusi top-up e-wallet atomik (`intentId`, `inquiryToken`, `optionId`, `sourceAccountId`, `amount`, `pin`) (15 req/m) |

**Daftar `payload.kind` pada `AssistantChatResponse`:**
`TRANSFER_INTENT`, `DISAMBIGUATION`, `NOT_FOUND`, `INSUFFICIENT_BALANCE`, `TOPUP_BILL_INTENT`, `TOPUP_BILL_MULTI`, `MUTATION_QUERY`, `SPENDING_ANOMALY`, `QUEST_PROGRESS` (atau `null` untuk jawaban chat informasional).

---

### G. wondr Wrapped (1 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/assistant/wrapped?period=YYYY-MM` | Bearer | Ringkasan 6-slide deterministik (`topCategory`, `topMerchant`, `peakHourPattern`, `topPartner`, `rpgSummary`, `personalityTagline`) |

---

### H. Gamification & Rewards (5 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/assistant/rewards` | Bearer | RPG Profile, daftar quests, badges, dan vouchers |
| `POST` | `/api/v1/assistant/quests/{questId}/accept` | Bearer | Aktifkan quest (`OFFERED` → `ACTIVE`) |
| `POST` | `/api/v1/assistant/quests/{questId}/claim` | Bearer | Klaim reward quest yang sudah memenuhi target |
| `POST` | `/api/v1/assistant/vouchers/{voucherId}/redeem` | Bearer | Tandai voucher sebagai `USED` |
| `PUT` | `/api/v1/assistant/profile/badges` | Bearer | Update maksimal 3 `pinnedBadgeIds` |

---

### I. AI Privacy Vault — UU PDP (3 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/assistant/privacy` | Bearer | Status izin pemrosesan data AI (`allowAnomalyAnalysis`, `allowWrappedAnalytics`, `allowQuestPersonalization`) & audit trail |
| `PUT` | `/api/v1/assistant/privacy` | Bearer | Perbarui preferensi persetujuan privasi AI |
| `POST` | `/api/v1/assistant/privacy/clear-memory` | Bearer | Hapus memori percakapan asisten & catat audit |

---

### J. Admin Analytics & RBAC (4 Endpoint — Khusus `ROLE_ADMIN`)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/admin/analytics/overview` | Bearer (`ADMIN`) | Statistik user, volume transaksi, quest, & top 5 kategori |
| `GET` | `/api/v1/admin/ai/routing-metrics` | Bearer (`ADMIN`) | Distribusi Tier-0 vs Tier-1/2 & rata-rata latensi |
| `GET` | `/api/v1/admin/audit/security-events?eventType=...&userId=...&limit=50` | Bearer (`ADMIN`) | Audit log keamanan (`limit` 1–200) |
| `PATCH` | `/api/v1/admin/users/{userId}/status` | Bearer (`ADMIN`) | Ubah `status` (`ACTIVE`/`LOCKED`/`CLOSED`) & opsional `unlockPin` |

---

### K. Prototype Compatibility (5 Endpoint)
| Method | Path | Auth | Ringkasan |
|---|---|---|---|
| `GET` | `/api/v1/assistant/recurring` | Bearer | Mengembalikan list kosong `[]` |
| `POST` | `/api/v1/assistant/recurring` | Bearer | *Deprecated stub* → `503 NARA-5001` |
| `POST` | `/api/v1/assistant/split-bill` | Bearer | *Deprecated stub* → `503 NARA-5001` |
| `POST` | `/api/v1/assistant/split-bill/scan-receipt` | Bearer | *Deprecated stub* → `503 NARA-5001` |
| `POST` | `/api/v1/qris/pay` | Bearer | *Deprecated stub* → `503 NARA-5001` |

---

## 7. Kredensial Demo & Cara Menguji

| Role | Email | PIN |
|---|---|---|
| `CUSTOMER` | `nara.demo@example.com` | `123456` |
| `ADMIN` | `admin.bni@example.com` | `654321` |

1. **Swagger UI Interaktif:** Jalankan server (`./mvnw spring-boot:run`), buka `http://localhost:8080/swagger-ui.html`, panggil `POST /api/v1/auth/login`, salin `data.accessToken`, lalu klik tombol **Authorize** dan masukkan token JWT tersebut.
2. **Import OpenAPI / Postman:** Import [openapi.yaml](./openapi.yaml) ke Swagger Editor / Insomnia / Postman, atau langsung gunakan [NARA_ALP_Postman_Collection.json](./NARA_ALP_Postman_Collection.json).
