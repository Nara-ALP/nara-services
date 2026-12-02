"""Validate, analyze, and stratify-split NARA 6-class NLU dataset for Tier-1 BERT."""

from __future__ import annotations

import json
import re
import sys
from collections import Counter
from pathlib import Path

from sklearn.model_selection import train_test_split

ALLOWED_LABELS = (
    "TRANSFER",
    "TOPUP_EWALLET",
    "MUTATION_QUERY",
    "SPENDING_ANOMALY",
    "QUEST_PROGRESS",
    "OUT_OF_SCOPE",
)

# Mirrors Tier0IndonesianParser.java regexes purely for dataset coverage diagnostics.
TIER0_PATTERNS = {
    "QUEST_PROGRESS": re.compile(r"\b(quest|tantangan|progres|badge|lencana|voucher|reward|hadiah)\b"),
    "SPENDING_ANOMALY": re.compile(r"\b(bengkak|boros|lonjakan|melonjak|anomali|kenapa.*naik|kenapa.*banyak|kebocoran)\b"),
    "MUTATION_QUERY": re.compile(r"\b(habis berapa|berapa|pengeluaran|pemasukan|mutasi|transaksi|jajan|riwayat|cek)\b"),
    "TX_VERB": re.compile(r"\b(transfer|kirim|tf|isi|topup|top-up|bayar)\b"),
    "TOPUP_EWALLET": re.compile(r"\b(isi|topup|top-up|top up|bayar|gopay|ovo|linkaja|ewallet|e-wallet)\b"),
    "TRANSFER": re.compile(r"\b(transfer|kirim|tf)\b"),
}


def simulate_tier0(text: str) -> str:
    lower = text.lower()
    if TIER0_PATTERNS["QUEST_PROGRESS"].search(lower):
        return "QUEST_PROGRESS"
    if TIER0_PATTERNS["SPENDING_ANOMALY"].search(lower):
        return "SPENDING_ANOMALY"
    if TIER0_PATTERNS["MUTATION_QUERY"].search(lower) and not TIER0_PATTERNS["TX_VERB"].search(lower):
        return "MUTATION_QUERY"
    if TIER0_PATTERNS["TOPUP_EWALLET"].search(lower):
        return "TOPUP_EWALLET"
    if TIER0_PATTERNS["TRANSFER"].search(lower):
        return "TRANSFER"
    return "UNKNOWN"


def normalize_text(text: str) -> str:
    return " ".join(text.lower().strip().split())


def main() -> int:
    base_dir = Path(__file__).resolve().parent
    dataset_path = base_dir / "dataset_nara_nlu.jsonl"
    data_dir = base_dir / "data"
    data_dir.mkdir(parents=True, exist_ok=True)

    if not dataset_path.exists():
        print(f"ERROR: Dataset not found at {dataset_path}", file=sys.stderr)
        return 1

    records: list[dict] = []
    seen_norm: dict[str, int] = {}
    duplicates: list[tuple[int, str]] = []

    with dataset_path.open("r", encoding="utf-8") as fh:
        for line_no, raw_line in enumerate(fh, start=1):
            stripped = raw_line.strip()
            if not stripped:
                continue
            item = json.loads(stripped)
            text = str(item.get("text", "")).strip()
            label = str(item.get("label", "")).strip()
            subgroup = str(item.get("subgroup", "general")).strip()

            if not text:
                print(f"ERROR: Blank text at line {line_no}", file=sys.stderr)
                return 1
            if label not in ALLOWED_LABELS:
                print(f"ERROR: Invalid label '{label}' at line {line_no}", file=sys.stderr)
                return 1

            norm = normalize_text(text)
            if norm in seen_norm:
                duplicates.append((line_no, text))
            else:
                seen_norm[norm] = line_no
                records.append({"text": text, "label": label, "subgroup": subgroup})

    if duplicates:
        print(f"ERROR: Found {len(duplicates)} duplicate utterance(s):", file=sys.stderr)
        for line_no, dup_text in duplicates[:10]:
            print(f"  line {line_no}: {dup_text}", file=sys.stderr)
        return 1

    label_counts = Counter(r["label"] for r in records)
    oos_subgroups = Counter(r["subgroup"] for r in records if r["label"] == "OUT_OF_SCOPE")

    labels = [r["label"] for r in records]
    train_records, val_records = train_test_split(
        records,
        test_size=0.20,
        random_state=42,
        stratify=labels,
    )

    train_norms = {normalize_text(r["text"]) for r in train_records}
    val_norms = {normalize_text(r["text"]) for r in val_records}
    overlap = train_norms & val_norms
    if overlap:
        print(f"ERROR: Train/Val leakage detected ({len(overlap)} rows)", file=sys.stderr)
        return 1

    tier0_unknown_count = sum(1 for r in records if simulate_tier0(r["text"]) == "UNKNOWN")
    tier0_oos_false_positive = sum(
        1 for r in records if r["label"] == "OUT_OF_SCOPE" and simulate_tier0(r["text"]) != "UNKNOWN"
    )

    train_path = data_dir / "train.jsonl"
    val_path = data_dir / "val.jsonl"
    summary_path = data_dir / "dataset_summary.json"

    for out_path, rows in ((train_path, train_records), (val_path, val_records)):
        with out_path.open("w", encoding="utf-8") as fh:
            for row in rows:
                fh.write(json.dumps(row, ensure_ascii=False) + "\n")

    train_counts = Counter(r["label"] for r in train_records)
    val_counts = Counter(r["label"] for r in val_records)
    total = len(records)
    oos_ratio = round(label_counts["OUT_OF_SCOPE"] / total, 4)

    summary = {
        "total_samples": total,
        "train_samples": len(train_records),
        "val_samples": len(val_records),
        "train_val_overlap": len(overlap),
        "oos_ratio": oos_ratio,
        "class_distribution": {
            lbl: {
                "total": label_counts[lbl],
                "train": train_counts[lbl],
                "val": val_counts[lbl],
            }
            for lbl in ALLOWED_LABELS
        },
        "oos_subgroups": dict(sorted(oos_subgroups.items())),
        "diagnostics": {
            "tier0_unknown_count": tier0_unknown_count,
            "tier0_oos_keyword_false_positives": tier0_oos_false_positive,
        },
    }

    summary_path.write_text(json.dumps(summary, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print("=== NARA NLU Dataset Validation & Stratified Split Report ===")
    print(f"Total unique samples : {total}")
    print(f"Train / Val split    : {len(train_records)} / {len(val_records)} (overlap: {len(overlap)})")
    print(f"OUT_OF_SCOPE ratio   : {oos_ratio * 100:.2f}% ({label_counts['OUT_OF_SCOPE']}/{total})")
    print("\nPer-class distribution:")
    for lbl in ALLOWED_LABELS:
        print(f"  - {lbl:<18}: total={label_counts[lbl]:>3} | train={train_counts[lbl]:>3} | val={val_counts[lbl]:>3}")
    print("\nOUT_OF_SCOPE subgroups:")
    for sg, cnt in sorted(oos_subgroups.items()):
        print(f"  - {sg:<24}: {cnt}")
    print(
        f"\nTier-0 Regex Diagnostics: {tier0_unknown_count}/{total} fall through to Tier-1; "
        f"{tier0_oos_false_positive} OOS hard-negatives contain banking keywords (proves why Tier-1 BERT + Guardrails are required)."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
