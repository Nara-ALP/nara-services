"""Tests for import_labeled_logs.py. Run from nlp-training/:  uv run python -m unittest discover tests"""

from __future__ import annotations

import io
import json
import sys
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

import import_labeled_logs as imp  # noqa: E402

SAMPLE = Path(__file__).resolve().parent.parent / "eval" / "sample_labeled_logs.csv"


class ScrubTest(unittest.TestCase):
    def test_masks_pin_and_long_numbers_with_neutral_placeholders(self):
        self.assertEqual(imp.scrub("pin saya 123456 transfer ke ibu"), "pin saya 000000 transfer ke ibu")
        self.assertEqual(imp.scrub("Password: 654321 ya"), "Password: 000000 ya")
        self.assertEqual(imp.scrub("kirim ke 1234567890 100rb"), "kirim ke 0000000000 100rb")
        self.assertEqual(imp.scrub("NIK 3174012345678901, hp 081234567890"), "NIK 0000000000, hp 0000000000")

    def test_understands_backend_masks(self):
        self.assertEqual(imp.scrub("kirim ke rekening ******890 seratus ribu"), "kirim ke rekening 0000000000 seratus ribu")
        self.assertEqual(imp.scrub("pin saya ******"), "pin saya 000000")

    def test_leaves_amounts_and_words_alone(self):
        text = "transfer 1500000 ke Siti buat bayar pinjaman, topup gopay 50000"
        self.assertEqual(imp.scrub(text), text)


class PlanImportTest(unittest.TestCase):
    def test_sample_csv(self):
        rows = imp.read_labeled_csv(SAMPLE)
        existing = {"isi gopay 75rb"}
        result = imp.plan_import(rows, existing, holdout_fraction=0.2)
        self.assertEqual(result.invalid, [])
        self.assertEqual(result.unlabeled, 1)
        # "isi gopay 75rb" exists already; the two account-number rows become the same text after scrubbing.
        self.assertEqual(result.duplicates, 2)
        added = result.to_dataset + result.to_holdout
        self.assertEqual(len(added), 6)
        texts = " ".join(r["text"] for r in added)
        self.assertNotIn("1234567890", texts)
        self.assertNotIn("123456 ", texts)
        self.assertNotIn("*", texts)
        self.assertTrue(all(r["subgroup"] == "real_log" for r in added))

    def test_invalid_label_is_reported(self):
        result = imp.plan_import([(2, "isi ovo 50rb", "TOPUP")], set(), 0.2)
        self.assertEqual(len(result.invalid), 1)
        self.assertIn("line 2", result.invalid[0])

    def test_holdout_split_is_deterministic(self):
        rows = [(i, f"kirim ke teman nomor {i} 50rb", "TRANSFER") for i in range(200)]
        first = imp.plan_import(rows, set(), 0.2)
        second = imp.plan_import(rows, set(), 0.2)
        self.assertEqual(first.to_holdout, second.to_holdout)
        self.assertTrue(20 <= len(first.to_holdout) <= 60, len(first.to_holdout))


class MainTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        tmp = Path(self.tmp.name)
        self.dataset = tmp / "dataset.jsonl"
        self.holdout = tmp / "holdout.jsonl"
        self.dataset.write_text(json.dumps({"text": "isi gopay 75rb", "label": "TOPUP_EWALLET"}) + "\n", encoding="utf-8")
        self.holdout.write_text("", encoding="utf-8")

    def tearDown(self):
        self.tmp.cleanup()

    def run_main(self, *extra):
        out, err = io.StringIO(), io.StringIO()
        with redirect_stdout(out), redirect_stderr(err):
            code = imp.main([str(SAMPLE), "--dataset", str(self.dataset), "--holdout", str(self.holdout), *extra])
        return code, out.getvalue(), err.getvalue()

    def test_dry_run_writes_nothing(self):
        before = self.dataset.read_bytes()
        code, out, _ = self.run_main()
        self.assertEqual(code, 0)
        self.assertIn("dry run", out)
        self.assertEqual(self.dataset.read_bytes(), before)
        self.assertEqual(self.holdout.read_text(encoding="utf-8"), "")

    def test_apply_appends_and_is_idempotent(self):
        self.assertEqual(self.run_main("--apply")[0], 0)
        lines = self.dataset.read_text(encoding="utf-8").splitlines() + self.holdout.read_text(encoding="utf-8").splitlines()
        self.assertEqual(len([l for l in lines if l.strip()]), 1 + 6)
        # A second run finds only duplicates.
        code, out, _ = self.run_main("--apply")
        self.assertEqual(code, 0)
        self.assertIn("new rows -> dataset : 0", out)
        self.assertIn("new rows -> holdout : 0", out)

    def test_invalid_label_stops_before_writing(self):
        bad = Path(self.tmp.name) / "bad.csv"
        bad.write_text("text,label\nisi ovo 50rb,TOPUP\n", encoding="utf-8")
        before = self.dataset.read_bytes()
        out, err = io.StringIO(), io.StringIO()
        with redirect_stdout(out), redirect_stderr(err):
            code = imp.main([str(bad), "--dataset", str(self.dataset), "--holdout", str(self.holdout), "--apply"])
        self.assertEqual(code, 1)
        self.assertIn("invalid label", err.getvalue())
        self.assertEqual(self.dataset.read_bytes(), before)


class AppLogTest(unittest.TestCase):
    def test_disagreement_lines_become_unlabelled_candidates(self):
        with tempfile.TemporaryDirectory() as tmp:
            log = Path(tmp) / "backend.log"
            log.write_text(
                "2026-12-09 WARN AssistantService : NLU_ROUTING_DISAGREEMENT mode=shadow tier0=MUTATION_QUERY "
                "model=OUT_OF_SCOPE p1=0.970 margin=0.950 decision=MODEL_OOS msg=\"berapa jarak bumi ke bulan\"\n"
                "2026-12-09 INFO something else\n"
                "2026-12-09 WARN AssistantService : NLU_ROUTING_DISAGREEMENT mode=shadow tier0=TRANSFER "
                "model=OUT_OF_SCOPE p1=0.950 margin=0.900 decision=MODEL_OOS msg=\"kirim otp ke 081234567890\"\n"
                "2026-12-09 WARN AssistantService : NLU_ROUTING_DISAGREEMENT mode=shadow tier0=MUTATION_QUERY "
                "model=OUT_OF_SCOPE p1=0.970 margin=0.950 decision=MODEL_OOS msg=\"berapa jarak bumi ke bulan\"\n",
                encoding="utf-8",
            )
            out_csv = Path(tmp) / "candidates.csv"
            with redirect_stdout(io.StringIO()):
                self.assertEqual(imp.main(["--from-app-log", str(log), "--out", str(out_csv)]), 0)
            rows = imp.read_labeled_csv(out_csv)
            self.assertEqual([r[1] for r in rows], ["berapa jarak bumi ke bulan", "kirim otp ke 0000000000"])
            self.assertTrue(all(r[2] == "" for r in rows))


if __name__ == "__main__":
    unittest.main()
