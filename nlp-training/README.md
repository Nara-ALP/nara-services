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
