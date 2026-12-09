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
5. **ONNX fallback**: bila Tier-0 `UNKNOWN`, model IndoBERT INT8 mengklasifikasi (6 label, gerbang ganda confidence 0.78 dan margin 0.25).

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
| `NARA_AI_ONNX_CONFIDENCE_THRESHOLD` | `0.78` | Gerbang confidence model |
| `NARA_AI_ONNX_MARGIN_THRESHOLD` | `0.25` | Gerbang margin top-1 vs top-2 |

## 10. Perubahan kontrak API

- `intent: DISAMBIGUATION` kini juga dipakai untuk saran nama penerima yang mirip.
- `selectedOptionId` dapat dikirim untuk memilih kandidat saat konfirmasi.
- `sessionId` yang stabil diperlukan agar revisi draft dan konfirmasi bekerja.
- Tidak ada field respons baru; klien lama tetap kompatibel.
