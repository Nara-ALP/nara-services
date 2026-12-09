"""Export the whole words of the IndoBERT vocabulary as a "known words" list for Tier0IndonesianParser.

The Tier-0 typo normalizer must never rewrite a real word ("tabungan" is not a typo of "patungan"). The
tokenizer vocabulary is a ready-made dictionary of ~19k Indonesian words, so words found in it are left alone.

Usage (from nlp-training/):  uv run python export_known_words.py
Output: ../src/main/resources/nlu/known-words.txt (one lowercase word per line, sorted)
"""

from __future__ import annotations

import re
from pathlib import Path

# Intent keywords the normalizer corrects *towards*; they must stay correctable targets, not "known words" to skip.
INTENT_LEXICON = {
    "transfer", "transferin", "transferkan", "kirim", "kirimin", "kirimkan", "topup", "gopay", "linkaja", "ewallet",
    "bayar", "mutasi", "pengeluaran", "pemasukan", "riwayat", "transaksi", "berapa", "quest", "tantangan", "progres",
    "lencana", "voucher", "reward", "hadiah", "bengkak", "boros", "lonjakan", "melonjak", "anomali", "kebocoran",
    "patungan", "jadwalkan", "ingatkan",
}


def main() -> int:
    base = Path(__file__).resolve().parent
    vocab = base.parent / "models" / "nara-intent-onnx" / "vocab.txt"
    out = base.parent / "src" / "main" / "resources" / "nlu" / "known-words.txt"
    if not vocab.is_file():
        print(f"vocab.txt not found at {vocab}")
        return 1

    words = sorted(
        {w for w in (line.strip() for line in vocab.read_text(encoding="utf-8").splitlines())
         if re.fullmatch(r"[a-z]{4,}", w) and w not in INTENT_LEXICON}
    )
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text("\n".join(words) + "\n", encoding="utf-8")
    print(f"wrote {len(words)} words to {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
