# NARA Tier-1 BERT (`ONNX`) Training Workspace (`nlp-training/`)

Direktori ini berisi pipeline offline untuk mengkurasi dataset 6 kelas NARA, melatih model klasifikasi intent berbasis IndoBERT/MiniLM, serta mengekspor bobot terkuantisasi (`INT8`) ke format ONNX agar dapat dieksekusi langsung (*in-process*) oleh `nara-backend` Java 25 tanpa runtime Python saat produksi.

## 6 Kelas Label
1. `TRANSFER`
2. `TOPUP_EWALLET`
3. `MUTATION_QUERY`
4. `SPENDING_ANOMALY`
5. `QUEST_PROGRESS`
6. `OUT_OF_SCOPE` (pertanyaan luar domain, *hard negatives* bertema keuangan umum, *gibberish*, dan *prompt injection*)

## Penggunaan

```bash
# 1. Setup virtual environment (Fase 6A)
uv sync --python 3.13

# 2. Validasi dataset & buat stratified split 80/20 (Fase 6A)
uv run prepare_dataset.py

# 3. Fine-tuning BERT, evaluasi metrik ONNX, & export INT8 ke ../models/nara-intent-onnx/ (Fase 6B)
uv run train_and_export_onnx.py
```

Artefak output disimpan di `models/nara-intent-onnx/` (`model.quant.onnx`, `tokenizer.json`, `labels.json`, `eval_report.json`). File biner `*.onnx` di-gitignore secara otomatis agar repositori tetap ringan.

## Augmentasi typo

`prepare_dataset.py` menambahkan salinan typo (huruf tertukar, hilang, dobel, atau tetangga keyboard QWERTY) **hanya ke train split**. Set val tetap bersih sehingga tidak ada leakage. Jumlah salinan per baris diatur dengan `--typo-variants` (default 1, `0` = nonaktif). Default 2 sempat dicoba, tapi model jadi terlalu yakin dan OOS false positive naik ke 2/32, jadi default diturunkan ke 1. Baris `OUT_OF_SCOPE` juga diaugmentasi supaya model tidak belajar bahwa "ada typo berarti in-domain".

`train_and_export_onnx.py` melaporkan `typo_probe_accuracy` di `eval_report.json` dari set `TYPO_PROBES`, yang tidak pernah muncul di dataset.

## Rilis model baru

1. Jalankan pipeline di atas, lalu cek `eval_report.json`: accuracy, OOS FPR, dan typo probes tidak boleh regresi.
2. Perbarui checksum: `shasum -a 256 models/nara-intent-onnx/model.quant.onnx | sed 's|  .*|  model.quant.onnx|' > models/nara-intent-onnx/model.sha256`
3. Upload model sebagai release asset (butuh akses write ke repo), lalu commit `model.sha256`, `eval_report.json`, dan `labels.json`:
   ```bash
   gh release create nlu-model-vN models/nara-intent-onnx/model.quant.onnx --title "NLU model vN" --notes "..."
   ```
4. Ubah default `NARA_MODEL_TAG` di `scripts/fetch-model.sh` ke tag baru.

## Evaluasi lanjutan (holdout, cross-validation, kata dikenal)

- `eval/holdout.jsonl`: 178 kalimat tulisan tangan yang tidak pernah dilatih. `prepare_dataset.py` memvalidasi label/duplikat dan gagal bila holdout bocor ke train/val. Metrik masuk `eval_report.json` (`holdout_metrics`, `holdout_errors`, akurasi per `subgroup`).
- `uv run train_and_export_onnx.py --cv 5 --epochs 3`: cross-validation stratified; menulis `data/cv_report_aug<N>.json` dan `data/cv_label_audit_aug<N>.txt` (urut dari yang paling salah; tinjau label keliru). Gunakan `--typo-variants` untuk membandingkan 0/1/2.
- `uv run export_known_words.py`: menghasilkan `src/main/resources/nlu/known-words.txt` dari `vocab.txt` agar normalizer typo tidak mengubah kata sah.
- Ringkasan lengkap: [../docs/NLU_ASSISTANT.md](../docs/NLU_ASSISTANT.md).
