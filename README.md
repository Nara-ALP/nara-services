# NARA (*Sahabat Wondr*) — Backend REST API

Backend REST API resmi untuk ekosistem **NARA (*Sahabat Wondr*)** berbasis **Java 25 LTS**, **Spring Boot `4.2.0`**, **Maven Wrapper (`./mvnw`)**, dan **Oracle Database 23ai Free** (dikelola **Flyway**).

> **Dokumen Referensi Terpusat:**
> - Spesifikasi Teknis Backend (TSD): [../docs/06_BACKEND_TSD.md](../docs/06_BACKEND_TSD.md)
> - Kontrak API Mobile/Web ↔ Backend: [../docs/03_API_CONTRACT.md](../docs/03_API_CONTRACT.md)
> - Kamus Database (`24 Tabel · 43 FK`): [../docs/04_DATABASE_GUIDE.md](../docs/04_DATABASE_GUIDE.md)
> - Postman Collection: [./docs/NARA_ALP_Postman_Collection.json](./docs/NARA_ALP_Postman_Collection.json)

---

## 1. Prasyarat

- **Java 25 LTS** (`java -version`)
- **Docker** (OrbStack / Docker Desktop) untuk menjalankan Oracle Database 23ai Free
- *(Tidak perlu install Maven global karena proyek menyertakan `./mvnw`)*

---

## 2. Quick Start Lokal

### A. Jalankan Oracle Database 23ai Free
Dari folder induk (`nara-fullstack/`):
```bash
docker compose up -d oracle-db
```
Tunggu hingga status container `healthy` (`docker compose ps`).

### B. Konfigurasi `.env` (Opsional untuk API Key AI/STT)
```bash
cp .env.example .env
```
Isi `NARA_AI_API_KEY` bila ingin mengaktifkan LLM/STT **Sumopod** (atau provider lain). Jika dibiarkan kosong, backend tetap berjalan normal pada **Tier-0 Deterministic Engine** tanpa error. Anda juga dapat mengatur `NARA_EWALLET_ADMIN_FEE` (default `1500`) di `.env`.

### C. Jalankan Pengujian Otomatis (`Unit + Oracle Integration Tests`)
```bash
./mvnw clean test
```

### D. Jalankan Server Backend
```bash
./mvnw spring-boot:run
```
- **API Base URL:** `http://localhost:8080/api/v1`
- **Swagger UI Interaktif:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI Spec JSON:** `http://localhost:8080/v3/api-docs`
- **Healthcheck:** `http://localhost:8080/actuator/health`

---

## 3. Kredensial Demo Sintetis (`profile: dev`)

| Role | Identifier | PIN | Kegunaan |
|---|---|---|---|
| `CUSTOMER` | `nara.demo@example.com` | `123456` | Aplikasi Mobile, Transfer, Top-Up E-Wallet, NARA Chat, Quest, Wrapped |
| `ADMIN` | `admin.bni@example.com` | `654321` | Dashboard Analitik Admin (`/api/v1/admin/*`), AI Metrics, Audit Log |

---

## 4. Mengganti Provider AI / Voice STT Tanpa Ubah Kode

Cukup ubah environment variable di `.env`:

- **Sumopod (Default):**
  ```env
  NARA_AI_PROVIDER=openai-compatible
  NARA_AI_BASE_URL=https://ai.sumopod.com/v1
  NARA_AI_API_KEY=sk-...
  NARA_AI_CHAT_MODEL=gpt-4o-mini
  NARA_AI_STT_MODEL=whisper-1
  ```
- **OpenAI / Groq / OpenRouter / Ollama:** tetap gunakan `NARA_AI_PROVIDER=openai-compatible`, lalu ubah `NARA_AI_BASE_URL`, `NARA_AI_API_KEY`, dan nama model.
- **Google Gemini Native:** ubah `NARA_AI_PROVIDER=gemini`, `NARA_AI_BASE_URL=https://generativelanguage.googleapis.com/v1beta`, `NARA_AI_CHAT_MODEL=gemini-2.5-flash`.
- **Mode Offline / Nonaktif:** `NARA_AI_PROVIDER=disabled`.
- **Arsitektur Target *(Planned — lihat [06_BACKEND_TSD.md](../docs/06_BACKEND_TSD.md))*:** `NARA_AI_PROVIDER=onnx-local` untuk menjalankan model klasifikasi intent **IndoBERT/MiniLM ONNX INT8 + `OUT_OF_SCOPE` Guardrail** langsung di dalam JVM (`Rp0` biaya token).
