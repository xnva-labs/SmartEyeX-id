"""Teks krisis dan balasan standar di aplikasi Android (Kotlin) harus persis sama dengan backend.

Ponsel menyusun teks krisis untuk kontak WhatsApp sendiri (tanpa model) dan backend punya salinan untuk jalur server; kalau keduanya
menyimpang, kontak yang sedang berat menerima teks yang berbeda-beda tergantung jalur. Tes ini membaca berkas Kotlin apa adanya.
Dilewati bila backend dipakai tanpa folder aplikasi di sebelahnya.
"""
import re
import unittest
from pathlib import Path

from xnva.xnai import autoreply as ar
from xnva.xnai import safety

KOTLIN = Path(__file__).resolve().parents[2] / "app/src/main/java/com/xnvalabs/smarteyex/data/autoreply/AutoReplyTexts.kt"


def kotlin_const(source: str, name: str) -> str:
    """Nilai literal string `const val NAME = "..."` (hanya literal satu baris tanpa templat, supaya perbandingannya jujur)."""
    m = re.search(r'const val %s = "((?:[^"\\]|\\.)*)"' % re.escape(name), source)
    if not m:
        raise AssertionError("const val %s tidak ditemukan sebagai literal string di %s" % (name, KOTLIN.name))
    raw = m.group(1)
    if "$" in raw:
        raise AssertionError("%s memakai templat $ sehingga tidak bisa dibandingkan apa adanya" % name)
    return raw.replace('\\"', '"').replace("\\\\", "\\").replace("\\n", "\n")


@unittest.skipUnless(KOTLIN.exists(), "folder aplikasi Android tidak ada di sebelah backend")
class AndroidTextsSyncTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.src = KOTLIN.read_text(encoding="utf-8")

    def test_high_crisis_text_is_identical(self):
        self.assertEqual(kotlin_const(self.src, "CRISIS_HIGH"), safety.THIRD_PARTY_HIGH)

    def test_watch_crisis_text_is_identical(self):
        self.assertEqual(kotlin_const(self.src, "CRISIS_WATCH"), safety.THIRD_PARTY_WATCH)

    def test_fallback_text_is_identical(self):
        # Kotlin: "Saat ini $name tidak bisa membalas langsung. Pesanmu sudah diterima dan akan dibaca nanti."
        m = re.search(r'return "(Saat ini \$name tidak bisa membalas langsung\.[^"]*)"', self.src)
        self.assertIsNotNone(m, "kalimat balasan standar tidak ditemukan di AutoReplyTexts.kt")
        self.assertEqual(m.group(1).replace("$name", "Budi"), ar.fallback_text("Budi"))
        self.assertIn('ifBlank { "pemilik ponsel ini" }', self.src)
        self.assertEqual(ar.fallback_text("   ").split()[2:5], ["pemilik", "ponsel", "ini"])

    def test_texts_are_not_empty_placeholders(self):
        self.assertGreater(len(safety.THIRD_PARTY_HIGH), 300)
        self.assertGreater(len(safety.THIRD_PARTY_WATCH), 300)
        self.assertNotEqual(safety.THIRD_PARTY_HIGH, safety.THIRD_PARTY_WATCH)


class ParserSelfTests(unittest.TestCase):
    """Penguji harus benar-benar bisa gagal: perbandingan tidak boleh lolos karena kegagalan membaca."""

    def test_parser_reads_escapes_and_rejects_templates(self):
        self.assertEqual(kotlin_const('const val A = "satu \\"dua\\" tiga"', "A"), 'satu "dua" tiga')
        with self.assertRaises(AssertionError):
            kotlin_const('const val A = "halo $nama"', "A")
        with self.assertRaises(AssertionError):
            kotlin_const('const val B = "x"', "A")

    def test_a_changed_kotlin_text_would_be_detected(self):
        changed = (KOTLIN.read_text(encoding="utf-8") if KOTLIN.exists() else 'const val CRISIS_HIGH = "x"').replace("119", "118", 1)
        if KOTLIN.exists():
            self.assertNotEqual(kotlin_const(changed, "CRISIS_HIGH"), safety.THIRD_PARTY_HIGH)


if __name__ == "__main__":
    unittest.main()
