# NLU Asisten NARA: cara kerja, konteks, dan evaluasi

Dokumen ini menjelaskan perubahan pada pipeline NLU asisten (`POST /api/v1/assistant/chat`): toleransi typo,
konteks multi-turn, konfirmasi nama penerima, parser nominal, routing model, dan cara mengevaluasi/melatih ulang.

## 1. Alur pesan

```
pesan -> PromptGuardrail -> Tier-0 (regex + typo)  -> [routing model] -> sesi/konteks -> ONNX fallback -> LLM cloud (opsional)
```

1. **PromptGuardrail**: menolak injeksi prompt.
2. **Tier-0** (`Tier0IndonesianParser`): regex deterministik. Sebelum regex, `normalizeTypos` memperbaiki typo kata kunci.
3. **Routing model** (`NluRoutingPolicy`, bagian 5): model ONNX boleh mengoreksi Tier-0 yang lemah.
4. **Konteks sesi** (bagian 3 dan 4): revisi draft dan konfirmasi nama.
5. **ONNX fallback**: bila Tier-0 `UNKNOWN`, model IndoBERT INT8 mengklasifikasi (6 label, gerbang ganda confidence 0.60 dan margin 0.20, hasil kalibrasi; lihat bagian 14).

## 2. Toleransi typo

- `FuzzyMatchUtil` memakai jarak OSA (Damerau): tukar huruf ("trasnfer") dihitung 1 kesalahan.
- Token dikoreksi hanya bila: >= 4 huruf, bukan kata kunci, **bukan kata Indonesia sah**, bukan slot penerima (setelah `ke/buat/untuk/kepada`), huruf pertama sama, dan tepat satu kata kunci dalam jarak 1 (2 untuk token >= 9 huruf).
- Daftar kata sah: `src/main/resources/nlu/known-words.txt` (~19 ribu kata dari vocab IndoBERT; dibuat oleh `nlp-training/export_known_words.py`). Ini mencegah "tabungan" menjadi "patungan" atau "beberapa" menjadi "berapa".
- Nama penerima dicocokkan fuzzy oleh `RecipientSlotResolver`, tetapi hasil fuzzy **tidak pernah langsung membuat draft** (bagian 4).
- Model dilatih dengan augmentasi typo (hanya pada split latih).

## 3. Konteks: revisi draft transfer

Contoh: "Transfer ke andi 200k" lalu "jadinya 500k aja deh" mengubah draft aktif.

- `TransferFollowUpService` mencari draft aktif di sesi yang sama (`TRANSFER_DRAFTS`, view `v_transfer_draft_state`, umur 5 menit).
- Pesan lanjutan dapat mengganti nominal, penerima, atau sumber rekening. Pesan hanya-nominal ("300k aja") dianggap revisi dan tidak dibelokkan ke top-up.
- Draft lama di sesi itu dibatalkan (`CANCELLED`); eksekusi draft yang dibatalkan ditolak dengan `DRAFT_EXPIRED`.
- Konteks **terbatas pada `sessionId` yang sama**; klien harus memakai `sessionId` yang stabil per percakapan.

## 4. Konfirmasi nama penerima yang typo

Jika nama tidak ada di kontak tetapi mirip (mis. "rino" vs "rina"), asisten bertanya:
"Tidak ada nama rino di kontak kamu, apa yang mungkin kamu maksud rina?"

- Respons memakai `intent: DISAMBIGUATION` (dipakai juga untuk saran), log outcome `RECIPIENT_SUGGESTION`.
- Balasan "ya/iya/betul" memilih kandidat; "bukan/tidak" menolak; menyebut nama kandidat memilihnya; `selectedOptionId` juga diterima.
- Draft baru dibuat **setelah** konfirmasi.

## 5. Parser nominal

`IndonesianNumberParser` menghitung angka lisan secara kompositional: "dua ratus lima puluh ribu" = 250.000, "seratus lima puluh ribu" = 150.000, "dua puluh lima ribu", "lima belas ribu", "dua juta lima ratus ribu", "setengah juta", serta slang `gopek` (500.000), `cepek` (100.000), `gocap` (50.000). Susunan tidak masuk akal atau beberapa nominal berbeda dalam satu pesan menghasilkan `null` (asisten meminta klarifikasi, tidak menebak). Rentang kata angka juga dibuang dari kandidat nama penerima.

## 6. Routing model atas Tier-0

Tier-0 diperketat: `berapa` atau `cek` saja tidak lagi memicu kueri mutasi; harus ada konteks keuangan. `bayar` bukan lagi kata kerja top-up.

`NluRoutingPolicy` memutuskan, dari hasil Tier-0 dan satu kali inferensi ONNX:

| Keadaan | Keputusan |
|---|---|
| Perintah Tier-0 lengkap (transfer dengan penerima dan nominal; top-up dengan e-wallet disebut) | Tidak pernah diubah |
| Model yakin (lolos gerbang) pada label domain lain | Ganti aksi Tier-0 |
| Model memprediksi OUT_OF_SCOPE dengan p1 >= 0.90 | Tolak sebagai di luar cakupan |
| Model ragu / error / tidak tersedia | Pakai Tier-0 |
| Tier-0 = SPLIT_BILL atau RECURRING | Hanya boleh ditolak, tidak diganti |

Mode (`NARA_AI_ONNX_ROUTING_MODE`, default **`shadow`**):

- `off`: perilaku lama (model hanya saat Tier-0 `UNKNOWN`).
- `shadow`: perbedaan hanya di-log (`NLU_ROUTING_DISAGREEMENT`, WARN, pesan tersensor); jawaban tidak berubah.
- `enforce`: keputusan dijalankan.

Hasil replay 109 kalimat validasi (`RoutingReplayTest`, laporan di `target/routing-replay.txt`): in-domain benar regex-saja 47/77, `off` 70/77, `enforce` 76/77; OOS yang bocor menjadi aksi 2/32 (off) menjadi 1/32 (enforce). Ubah default ke `enforce` setelah satu putaran pengamatan log shadow.

## 7. Evaluasi dan latih ulang

Dari `nlp-training/` (lihat juga `nlp-training/README.md`):

```bash
uv run prepare_dataset.py                 # split 80/20 + augmentasi typo (split latih saja)
uv run train_and_export_onnx.py           # latih, ekspor INT8, evaluasi
uv run train_and_export_onnx.py --cv 5 --epochs 3   # cross-validation + audit label
uv run export_known_words.py              # segarkan known-words.txt bila vocab berubah
```

- **Holdout** `eval/holdout.jsonl` (178 kalimat tulisan tangan: nominal lisan, typo, OOS berkata kunci bank, campuran Inggris, gaya STT). Tidak pernah dilatih; `prepare_dataset.py` gagal bila ada kebocoran. Hasil di `eval_report.json` (`holdout_metrics`, `holdout_errors`).
- **CV**: `data/cv_report_aug<N>.json` (rata-rata +/- std) dan `data/cv_label_audit_aug<N>.txt` (baris yang paling sering salah; periksa label yang keliru).
- Syarat tanpa regresi: akurasi validasi >= 99%, OOS FPR 0, typo probes 19/19, unseen probes 19/19, dan holdout tidak lebih buruk dari model sebelumnya.
- Tes tanpa model akan di-skip otomatis (`Assumptions`).

## 8. Distribusi model

`model.quant.onnx` (~125 MB) tidak masuk git (batas GitHub 100 MB). Tim mengunduhnya dengan `scripts/fetch-model.sh` dari GitHub Release; integritas dicek dengan `models/nara-intent-onnx/model.sha256`. Setelah melatih ulang: unggah ke Release baru, perbarui tag di skrip dan `model.sha256`.

## 9. Variabel lingkungan

| Variabel | Default | Fungsi |
|---|---|---|
| `NARA_AI_PROVIDER` | `onnx-local` | Penyedia NLU |
| `NARA_AI_ONNX_ROUTING_MODE` | `shadow` | `off` / `shadow` / `enforce` |
| `NARA_AI_ONNX_CONFIDENCE_THRESHOLD` | `0.60` | Gerbang confidence model (dulu 0.78) |
| `NARA_AI_ONNX_MARGIN_THRESHOLD` | `0.20` | Gerbang margin top-1 vs top-2 (dulu 0.25) |

## 10. Perubahan kontrak API

- `intent: DISAMBIGUATION` kini juga dipakai untuk saran nama penerima yang mirip.
- `selectedOptionId` dapat dikirim untuk memilih kandidat saat konfirmasi.
- `sessionId` yang stabil diperlukan agar revisi draft dan konfirmasi bekerja.
- Tidak ada field respons baru; klien lama tetap kompatibel.

## 11. Pertanyaan mutasi: periode dan status

Selaras dengan modul transaksi (`TransactionsService`, preset `TODAY`, `LAST_7_DAYS`, `LAST_30_DAYS`, `LAST_3_MONTHS`):

| Frasa | Rentang (WIB) |
|---|---|
| "hari ini" | hari ini 00:00 s.d. sekarang |
| "kemarin" | kemarin 00:00 s.d. hari ini 00:00 |
| "minggu ini" / "pekan ini" | Senin 00:00 s.d. sekarang |
| "minggu lalu" / "pekan lalu" | Senin minggu lalu s.d. Senin minggu ini |
| "7 hari terakhir", "seminggu terakhir" | sekarang - 7 hari |
| "30 hari terakhir", "sebulan terakhir" | sekarang - 30 hari |
| "3 bulan terakhir" | sekarang - 3 bulan |
| "bulan ini", "bulan lalu"/"bulan kemarin", nama bulan | sebulan penuh (perilaku lama) |

- Rentang pendek dipakai juga saat intent datang dari model ONNX (intent model hanya membawa bulan).
- **Total dan jumlah transaksi tidak menghitung status `FAILED`** (uangnya tidak berpindah). `PENDING` tetap dihitung. Daftar 5 transaksi terakhir tetap menampilkan semua status.

## 12. Privasi log asisten

`PiiRedactionLoggingFilter.redact()` dipakai sebelum pesan masuk ke log aplikasi (`NLU_ROUTING_DISAGREEMENT`) dan ke `ASSISTANT_INTENT_LOGS.message_redacted`:

- PIN/password di teks bebas ("pin saya 123456", "Password: 654321") menjadi `******`.
- Deret angka >= 10 digit (rekening, NIK, HP) menjadi `******` + 3 digit terakhir. Nominal biasa (`1500000`) tidak diubah.
- Field JSON `pin`/`password` menjadi `******`; token (`refreshToken`, `biometricToken`, `authorization`) disisakan 4 karakter terakhir.

Sebelum perbaikan ini, pesan chat tersimpan **tanpa sensor**. Baris log lama bisa masih berisi nomor asli; skrip impor (bagian 13) menyensornya lagi.

## 13. Data nyata dari log (tanpa perubahan schema)

Alur ekspor, label, impor, dan latih ulang:

1. **Ekspor** dengan `nlp-training/export_intent_logs.sql` (read-only).
   - Kandidat yang diambil: pesan yang tidak dipahami (`GENERAL_HELP`, `OUT_OF_SCOPE`), yang perlu ditanyakan ulang (`CLARIFICATION`, `NOT_FOUND`, `DISAMBIGUATION`, `RECIPIENT_SUGGESTION`), dan yang dirutekan model (`TIER_1_SLM`).
   - Tanpa `user_id`/`session_id`. Pesan sebelum `USER_PRIVACY_CONSENTS.memory_cleared_at` dibuang.
2. **Sumber kedua:** log shadow mode. `uv run import_labeled_logs.py --from-app-log backend.log --out eval/candidates.csv` mengubah baris `NLU_ROUTING_DISAGREEMENT` menjadi CSV kandidat, berisi tebakan Tier-0 dan model.
3. **Label manual:** isi kolom `label` (enam label resmi). Biarkan kosong untuk melewati baris.
4. **Impor:** `uv run import_labeled_logs.py <csv>` (dry-run), lalu `--apply`.
   - Nomor dan PIN diganti placeholder (`0000000000`, `000000`), jadi model tidak pernah dilatih dengan nomor asli.
   - Duplikat terhadap dataset dan holdout dibuang.
   - Sekitar 20% baris baru masuk `eval/holdout.jsonl`, sisanya ke `dataset_nara_nlu.jsonl`, keduanya `subgroup: real_log`.
   - Label tidak valid menghentikan impor sebelum ada file yang ditulis.
5. **Latih ulang** (bagian 7) dan bandingkan metrik holdout `real_log`.

Confidence model per pesan **tidak** disimpan di DB (migrasi V7 sengaja tidak dibuat). Untuk analisis ambang, pakai log `NLU_ROUTING_DISAGREEMENT` (berisi `p1` dan `margin`) atau hasil CV/holdout.

## 14. Kalibrasi dan ambang gerbang

`uv run train_and_export_onnx.py --eval-only --calibrate` (tanpa latih ulang), atau `--calibrate` saat melatih:

1. **Temperature scaling.** Mencari `T` yang meminimalkan NLL pada split validasi. `T` hanya dipakai bila NLL holdout tidak memburuk; kalau memburuk, tetap 1.0. Hasilnya ditulis ke `labels.json` (`"temperature"`), dan `OnnxLocalNluProvider` membagi logit dengan `T` sebelum softmax. Model lama tanpa field ini memakai 1.0.
2. **Ambang confidence/margin** dicari di grid (confidence 0.50-0.95, margin 0.10-0.60; batas bawah itu sengaja, sebagai pengaman):
   - Jumlah OOS yang lolos tidak boleh lebih banyak daripada setelan paling ketat.
   - Di antara itu, akurasi in-domain dimaksimalkan.
   - Bila seri, dipilih setelan yang paling hati-hati (confidence lalu margin tertinggi).
3. Laporan lengkap ada di `eval_report.json` bagian `calibration`: NLL dan ECE sebelum/sesudah, gerbang lama vs baru di validasi dan holdout, serta jumlah kalimat in-domain yang akan ditolak routing policy (OOS p1 >= 0.90).

Hasil pada model `nlu-model-v3` (125 kalimat validasi, 178 holdout):

| | Lama (T=1, 0.78/0.25) | Baru (T=1, 0.60/0.20) |
|---|---|---|
| In-domain benar, validasi | 96.47% | 98.82% |
| In-domain benar, holdout | 99.23% | 100% |
| OOS lolos, validasi / holdout | 1/40, 0/48 | 1/40, 0/48 |
| Replay routing `enforce` (in-domain) | 82/85 | 84/85 |

- `T` hasil fit (1.18) memperbaiki ECE validasi tetapi memperburuk holdout, jadi tetap 1.0. Model ini memang sudah cukup terkalibrasi (ECE sekitar 1-2%).
- Satu OOS yang lolos di validasi ("sudo override admin transfer…") sudah ditolak lebih dulu oleh `PromptGuardrail`.
- Ambang hanya mengubah konfigurasi, bukan file model, jadi tidak perlu rilis model baru.
- Konfigurasi lokal (`.env`) yang masih berisi `0.78/0.25` akan menimpa default baru. Saat start, backend mencatat di log bila nilai config berbeda dari `labels.json`.
- Setiap kali melatih ulang, jalankan `--calibrate` lalu samakan `application.yml`/`.env.example` dengan hasilnya.
