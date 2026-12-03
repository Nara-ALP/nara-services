# Menjalankan Database Lokal (Docker Compose)

Database: **Oracle Database 23ai Free** (`gvenzl/oracle-free:23.26.4`), PDB `FREEPDB1`, user aplikasi `NARA_APP`.
Skema dibuat oleh **Flyway** saat backend start (`V1`–`V3`, plus seed demo di profile `dev`), jadi tidak ada init script SQL di container.

## 1. Setup pertama kali

```bash
cd nara-services
cp .env.example .env          # ganti ORACLE_SYS_PASSWORD (dan ORACLE_PASSWORD bila perlu)
docker compose up -d
docker compose ps             # tunggu STATUS = healthy (pertama kali ±1–3 menit)
```

Pastikan `.env` ada di `.gitignore`. Hanya `.env.example` yang di-commit.

## 2. Jalankan backend

```bash
./mvnw spring-boot:run
```

Spring Boot **tidak** membaca `.env` otomatis. Jika `ORACLE_PASSWORD` / `ORACLE_PORT` di `.env` diubah dari default, ekspor dulu:

```bash
# bash / zsh
set -a; source .env; set +a
# PowerShell
Get-Content .env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $k,$v = $_ -split '=',2; Set-Item "env:$k" $v }
```

## 3. Koneksi manual (DBeaver / SQL Developer / IntelliJ)

| Field | Nilai |
|---|---|
| Host | `localhost` |
| Port | `1521` (atau `ORACLE_PORT`) |
| Service name | `FREEPDB1` |
| User / Password | `NARA_APP` / nilai `ORACLE_PASSWORD` |
| JDBC URL | `jdbc:oracle:thin:@//localhost:1521/FREEPDB1` |

SQL*Plus dari dalam container:

```bash
docker compose exec oracle-db sqlplus NARA_APP/"<password>"@FREEPDB1
```

## 4. Perintah harian

| Tujuan | Perintah |
|---|---|
| Stop (data tetap) | `docker compose stop` |
| Lihat log | `docker compose logs -f oracle-db` |
| Reset total (hapus semua data, skema dibuat ulang oleh Flyway) | `docker compose down -v` |
| Upgrade versi image | ubah `ORACLE_IMAGE_TAG` di `.env`, lalu `docker compose pull && docker compose up -d` |

## Catatan best practice yang diterapkan

- Tag image di-pin ke versi patch (`23.26.4`), bukan `latest`.
- Data di named volume `nara-oracle-data` (aman dari `docker compose down` tanpa `-v`).
- Kredensial dari `.env` (wajib diisi; compose gagal dengan pesan jelas bila kosong), tidak hard-code.
- Port hanya di-bind ke `127.0.0.1`, tidak terbuka ke jaringan.
- Healthcheck bawaan image + `start_period` untuk inisialisasi pertama.
- Batas resource sesuai limit Oracle Free (2 CPU, 2 GB RAM DB), rotasi log, `restart: unless-stopped`, dan `stop_grace_period` agar shutdown bersih.
- Password `ORACLE_*`/`APP_USER*` hanya dibaca saat inisialisasi pertama. Untuk mengganti password setelahnya, pakai `ALTER USER` atau reset volume.
