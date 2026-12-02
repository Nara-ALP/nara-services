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
```

*(Skrip `train_and_export_onnx.py` akan ditambahkan pada **Fase 6B**.)*
