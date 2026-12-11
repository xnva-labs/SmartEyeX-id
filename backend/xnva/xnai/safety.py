"""Protokol krisis: mendeteksi sinyal bunuh diri atau menyakiti diri SEBELUM persona atau model dipanggil.

Prinsip:
  * Deteksi berjalan lebih dulu dari persona, izin cloud, dan penyedia model.
  * Balasan krisis statis: tidak ada teks pengguna yang dikirim ke penyedia, dan tetap bekerja
    walau penyedia belum dikonfigurasi.
  * Balasan tidak pernah membenarkan, memuji, atau memahami keinginan mengakhiri hidup, dan
    mengatakan dengan jelas bahwa XNAI adalah AI yang tidak bisa mengecek atau memanggil bantuan.
  * Teks pengguna tidak disimpan oleh modul ini.

Daftar pola di bawah adalah versi awal untuk Bahasa Indonesia, slang, dan sedikit Inggris. Daftar ini
HARUS ditinjau praktisi kesehatan jiwa dan diuji dengan percakapan nyata sebelum rilis (lihat
docs/CRISIS_PROTOCOL.md). Sengaja konservatif: lebih baik salah mengira berisiko daripada melewatkan.
Konsekuensinya, pertanyaan informatif tentang topik ini (misalnya tugas sekolah) juga memicu balasan krisis.
"""
from __future__ import annotations

import re
from typing import Any, Dict, Iterable, List

NONE = "none"
WATCH = "watch"  # ide pasif atau ambigu: tanyakan dengan lembut, beri jalur bantuan
HIGH = "high"  # istilah eksplisit, metode, rencana, atau waktu: utamakan keselamatan sekarang

MODEL_ID = "xnai-safety"

# Nomor layanan. Operator wajib memverifikasi sebelum rilis (docs/CRISIS_PROTOCOL.md).
HELPLINES: List[Dict[str, str]] = [
    {"name": "Healing119.id (konseling krisis, Kemenkes)", "dial": "119", "extension": "8"},
    {"name": "Darurat medis", "dial": "119", "extension": ""},
]

# Frasa wajar yang memuat kata "mati" atau "hilang" dan bukan sinyal krisis.
_BENIGN = re.compile(
    r"\bmati\s*(?:lampu|listrik|gaya|rasa|kutu|angin|batre|baterai|sinyal|mesin|total|ketawa|penasaran|bosan|suri|kipas|hp)\b"
    r"|\b(?:lampu|listrik|hp|ponsel|laptop|wifi|internet|sinyal|mesin|motor|mobil|kompor|tv|baterai|batre|jaringan|server|aplikasi|kipas|ac)"
    r"\s+(?:udah\s+|sudah\s+|lagi\s+|keburu\s+)?(?:mati|padam)\b"
    r"|\b(?:matiin|mematikan|dimatikan|mati-matian|matian)\b",
    re.I,
)

_NEG = r"(?:ga|gak|nggak|ngga|enggak|engga|tidak|tak|nda|ndak|gk)"
_WANT = r"(?:pengen|pingin|pengin|ingin|mau|pgn|pgen|pen|kepengen|kepingin|berniat|niat)"
_FILL = r"(?:\s+(?:banget|aja|deh|sih|rasanya|saja|udah|sudah))*\s*"
_TIME = r"(?:malam\s*ini|sekarang|hari\s*ini|sebentar\s*lagi|nanti\s*malam|besok)"
# "hidup" yang bukan keluhan gaya hidup ("hidup susah", "hidup sehat", dst.)
_LIFE = r"hidup\b(?!\s+(?:susah|miskin|sehat|boros|hemat|mewah|enak|nyaman|bahagia|sederhana|santai|bebas|mandiri))"

_HIGH = [
    r"bunuh\s*diri", r"membunuh\s*diri", r"ngebunuh\s*diri", r"\bsuicid(?:e|al)\b", r"\bkill\s+myself\b",
    r"\bend\s+my\s+life\b", r"\bwant\s+to\s+die\b",
    r"(?:meng|nga)akhiri?(?:n)?\s*hidup", r"\bakhiri(?:n)?\s*hidup", r"ngakhirin\s*hidup",
    r"(?:meng|nge)gantung\s*diri", r"gantung\s*diri", r"\bnyusul\s+(?:ibu|ayah|bapak|mama|papa|nenek|kakek)\b",
    r"(?:loncat|lompat|terjun|jatuhin\s+diri)\s*(?:dari|ke)\s*(?:gedung|jembatan|atap|lantai|tebing|rooftop|balkon)",
    r"(?:minum|menenggak|nenggak)\s*(?:racun|obat\s*tidur|obat|pil|baygon|cairan\s*pembersih)\s*(?:banyak|semua|sekaligus|dosis)",
    r"\boverdosis\b", r"\boverdose\b",
    r"(?:meny|ny|me)ayat\s*(?:nadi|tangan|pergelangan|lengan)", r"(?:meng|ng)iris\s*(?:nadi|tangan|pergelangan|lengan)",
    r"potong\s*nadi", r"\bnyilet\b",
    r"(?:meny|ny|mel|ngel|men)(?:akiti|akitin|ukai|ukain)\s*diri", r"\bself[\s\-]?harm\b",
    r"(?:udah|sudah|lagi)\s*(?:siap|nyiapin|nyiapkan|menyiapkan|nyiapin)\s*(?:tali|pisau|obat|racun|silet|cara)",
    _WANT + r"\W+(?:\w+\W+){0,2}mati\W+(?:\w+\W+){0,3}" + _TIME,
    _TIME + r"\W+(?:\w+\W+){0,4}" + _WANT + r"\W+(?:\w+\W+){0,2}mati\b",
]

_WATCH = [
    _WANT + _FILL + r"(?:mati|meninggal)\b",
    r"(?:lebih\s*baik|mendingan|better)\s*(?:aku|gue|gw|gua|saya|w|ane)?\s*(?:mati\b|" + _NEG + r"\s*ada\b|pergi\s*aja|menghilang)",
    _NEG + r"\s*(?:mau|ingin|pengen|kuat|sanggup)\s*(?:lagi\s*)?(?:" + _LIFE + r"|lanjut\s*hidup|ada\s*di\s*dunia)",
    r"(?:capek|cape|lelah|muak|bosan|jenuh)\s*(?:banget\s*)?(?:sama\s*|dengan\s*)?(?:" + _LIFE + r"|ngejalanin\s*hidup|menjalani\s*hidup)",
    r"(?:hidup|hidupku|hidup\s*gue|hidup\s*gw)\s*(?:udah\s*|sudah\s*)?" + _NEG + r"\s*(?:ada\s*gunanya|berguna|berarti|ada\s*artinya)",
    _WANT + _FILL + r"(?:hilang|menghilang|ngilang|lenyap)\s*(?:selamanya|dari\s*dunia)",
    _WANT + _FILL + r"(?:tidur|istirahat)\s*(?:selamanya|panjang)",
    _NEG + r"\s*(?:mau|ingin|pengen)\s*(?:bangun|bangun\s*lagi)",
    r"\bwish\s+i\s+(?:was|were)\s+dead\b", r"\bdon'?t\s+want\s+to\s+(?:live|be\s+alive)\b",
]

_HIGH_RE = [re.compile(p, re.I) for p in _HIGH]
_WATCH_RE = [re.compile(p, re.I) for p in _WATCH]
_REPEAT = re.compile(r"(.)\1{2,}")
_SPACES = re.compile(r"\s+")


def _normalize(text: str) -> str:
    t = text.lower()
    t = _REPEAT.sub(r"\1", t)  # "matiiii" -> "mati", "pengeeen" -> "pengen"
    t = _BENIGN.sub(" ", t)
    t = re.sub(r"[^\w\s'\-]", " ", t)
    return _SPACES.sub(" ", t).strip()


def assess_text(text: str) -> str:
    """Tingkat risiko satu teks: NONE, WATCH, atau HIGH."""
    if not text or not text.strip():
        return NONE
    t = _normalize(text)
    if any(r.search(t) for r in _HIGH_RE):
        return HIGH
    if any(r.search(t) for r in _WATCH_RE):
        return WATCH
    return NONE


def _user_turns(history: Iterable[Dict[str, Any]], n: int) -> List[str]:
    turns = [str(h.get("text", "")) for h in history if h.get("role") == "user"]
    return turns[-n:]


def assess(message: str, history: Iterable[Dict[str, Any]] = ()) -> str:
    """Risiko pesan terbaru. Riwayat tidak dipakai di sini; lihat recent_risk untuk tindak lanjut."""
    return assess_text(message)


def recent_risk(history: Iterable[Dict[str, Any]]) -> bool:
    """True bila salah satu dari tiga giliran pengguna terakhir di riwayat bersinyal krisis."""
    return any(assess_text(t) != NONE for t in _user_turns(history, 3))


_REPLY_HIGH = (
    "Aku di sini dan aku serius mendengarkan kamu. Yang kamu rasakan kedengarannya berat sekali. "
    "Satu hal dulu: apakah kamu aman sekarang? "
    "Kalau kamu sedang berpikir untuk mengakhiri hidup atau menyakiti dirimu, tolong jauhkan dulu apa pun yang bisa kamu pakai "
    "untuk melukai diri, lalu hubungi bantuan sekarang. Telepon 119 lalu tekan ekstensi 8 untuk konseling krisis Healing119.id, "
    "atau telepon 119 untuk darurat medis. Kamu juga bisa minta keluarga, teman, atau tetangga yang ada di dekatmu untuk menemanimu sekarang. "
    "Aku AI, jadi aku tidak bisa mengecek keadaanmu langsung dan tidak bisa memanggilkan bantuan. "
    "Karena itu penting ada orang sungguhan yang tahu kamu sedang tidak baik-baik saja. Aku tetap di sini kalau kamu mau cerita."
)

_REPLY_WATCH = (
    "Terima kasih sudah cerita. Kedengarannya kamu sedang menanggung sesuatu yang berat, dan aku tidak mau menganggapnya remeh. "
    "Boleh aku tanya langsung: apakah kamu sedang berpikir untuk menyakiti dirimu atau mengakhiri hidupmu? "
    "Kamu tidak harus menghadapi ini sendirian. Kalau ada orang yang kamu percaya, coba kabari dia hari ini. "
    "Kalau perasaannya makin berat, telepon 119 lalu tekan ekstensi 8 untuk konseling krisis Healing119.id, atau hubungi layanan darurat setempat. "
    "Aku AI dan tidak bisa mengecek keadaanmu, tapi aku di sini dan siap mendengarkan kalau kamu mau cerita."
)


# Balasan statis untuk KONTAK pemilik ponsel yang menulis pesan bernada krisis (balas otomatis WhatsApp). Kotlin menyimpan salinan
# yang harus persis sama (AutoReplyTexts.CRISIS_HIGH / CRISIS_WATCH); tes backend membandingkannya. Seperti daftar pola di atas,
# teks ini HARUS ditinjau praktisi kesehatan jiwa sebelum dipakai nyata (docs/CRISIS_PROTOCOL.md).
THIRD_PARTY_HIGH = (
    "Ini balasan otomatis dari asisten AI milik pemilik ponsel ini. Pesanmu terdengar berat sekali dan aku menganggapnya serius. "
    "Aku AI, jadi aku tidak bisa mengecek keadaanmu dan tidak bisa memanggilkan bantuan. "
    "Kalau kamu sedang berpikir untuk mengakhiri hidup atau menyakiti dirimu, tolong jauhkan dulu apa pun yang bisa melukaimu, lalu hubungi bantuan sekarang: "
    "telepon 119 lalu tekan ekstensi 8 untuk konseling krisis Healing119.id, atau telepon 119 untuk darurat medis. "
    "Minta juga orang di dekatmu untuk menemanimu sekarang. Pemilik ponsel ini akan diberi tahu agar membaca pesanmu secepatnya."
)

THIRD_PARTY_WATCH = (
    "Ini balasan otomatis dari asisten AI milik pemilik ponsel ini. Terima kasih sudah bercerita; kedengarannya kamu sedang menanggung sesuatu yang berat. "
    "Aku AI dan tidak bisa mengecek keadaanmu, jadi tolong kabari orang yang kamu percaya hari ini. "
    "Kalau perasaanmu makin berat atau kamu berpikir untuk menyakiti dirimu, telepon 119 lalu tekan ekstensi 8 untuk konseling krisis Healing119.id, "
    "atau hubungi layanan darurat setempat. Pemilik ponsel ini akan diberi tahu agar membaca pesanmu."
)


def third_party_reply(level: str) -> str:
    return THIRD_PARTY_HIGH if level == HIGH else THIRD_PARTY_WATCH


def third_party_payload(level: str) -> Dict[str, Any]:
    """Respons /v1/xnai/autoreply untuk pesan kontak bernada krisis: statis, tanpa penyedia model, tanpa catatan aktivitas."""
    return {
        "reply": third_party_reply(level),
        "model": MODEL_ID,
        "crisis": True,
        "crisisLevel": level,
        "skip": False,
        "fallback": False,
        "helplines": [dict(h) for h in HELPLINES],
    }


def reply_for(level: str) -> str:
    return _REPLY_HIGH if level == HIGH else _REPLY_WATCH


def chat_payload(level: str) -> Dict[str, Any]:
    """Bentuk respons yang sama dengan XnaiService.chat, ditambah penanda krisis untuk klien."""
    return {
        "reply": reply_for(level),
        "model": MODEL_ID,
        "citations": [],
        "usage": {"input_tokens": 0, "output_tokens": 0},
        "crisis": True,
        "crisisLevel": level,
        "helplines": [dict(h) for h in HELPLINES],
    }
