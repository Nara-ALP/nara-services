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

Artefak output disimpan di `nara-backend/models/nara-intent-onnx/` (`model.quant.onnx`, `tokenizer.json`, `labels.json`, `eval_report.json`). File biner `*.onnx` di-gitignore secara otomatis agar repositori tetap ringan.
