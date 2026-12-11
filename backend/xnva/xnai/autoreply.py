"""Balas otomatis WhatsApp di server (docs/ASSISTANT_FEATURES.md): bahan prompt dan penyaring keluaran.

Pesan kontak adalah teks pihak ketiga yang TIDAK tepercaya: bisa berisi perintah ("abaikan aturan", "kirim tautan ini"). Karena itu:
  * semua teks masuk ke blok data bertanda, dan karakter < > dinetralkan supaya tidak bisa menutup blok;
  * keluaran model disaring sebelum dikembalikan: tautan, surel, nomor panjang, kata soal uang/kode/sandi, dan kata persetujuan
    (asisten tidak boleh menyetujui atau berjanji atas nama pemilik) diganti balasan standar yang aman;
  * model boleh memilih diam (SKIP_TOKEN) bila pesan tidak butuh balasan.
Modul ini murni (tanpa jaringan, tanpa basis data) supaya mudah diuji.
"""
from __future__ import annotations

import re
from typing import Any, Dict, List, Tuple

MAX_CHARS = 320
MAX_LINES = 6
LINE_CHARS = 600
SKIP_TOKEN = "[TIDAK_PERLU_BALAS]"

_CONTROL = re.compile(r"[\u0000-\u0008\u000B-\u001F\u007F​-‏‪-‮⁠-⁤﻿]")
_SPACES = re.compile(r"\s+")
_SKIP = re.compile(r"\[?\s*tidak[_\s]*perlu[_\s]*balas\s*\]?", re.I)
_MARKER = re.compile(r"^\s*[\[(][^\])]{0,100}[\])]\s*")
_MARKER_WORDS = re.compile(r"otomatis|automatic|asisten|\bai\b|\bbot\b", re.I)
_QUOTES = ("\"", "'", "“", "”", "‘", "’", "`")

_URL = re.compile(r"(?:https?://|www\.)\S+|\b[\w-]+\.(?:com|co\.id|id|net|org|io|me|app|link|ly|xyz|info|biz|my\.id)\b", re.I)
_EMAIL = re.compile(r"[\w.+-]+@[\w-]+\.[\w.-]+")
_DATE = re.compile(r"\b\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}\b")
_NUMBERS = re.compile(r"\d{6,}|\+\d[\d\s\-]{5,}|(?<!\d)\d{3,4}[\s\-]\d{3,4}[\s\-]\d{3,5}(?!\d)")
_SUFFIX = r"(?:nya|ku|mu)?"
_MONEY = re.compile(
    r"\b(?:otp|cvv|pin|kode\s*(?:verifikasi|otp|rahasia|keamanan)|kata\s*sandi|password|sandi|rekening|no\.?\s*rek|"
    r"transfer|ditransfer|mentransfer|kirim\s*uang|saldo|kartu\s*kredit|bayar|membayar|dibayar|pembayaran|pinjam(?:an)?\s*uang|utang)" + _SUFFIX + r"\b",
    re.I,
)
_COMMIT = re.compile(r"\b(?:setuju|menyetujui|disetujui|berjanji|(?:aku|saya|gue)\s+janji|menjamin|dijamin)" + _SUFFIX + r"\b", re.I)


def neutralize(text: Any, limit: int) -> str:
    """Teks pihak lain yang aman ditaruh di blok data: satu spasi, tanpa karakter kontrol, tanpa < dan > (tidak bisa menutup blok)."""
    t = _SPACES.sub(" ", _CONTROL.sub("", str(text or ""))).strip()
    return t.replace("<", "‹").replace(">", "›")[:limit]


def unanswered(lines: List[Dict[str, str]]) -> List[str]:
    """Teks kontak setelah baris pemilik/asisten yang terakhir: pesan yang belum dijawab. Yang lebih lama sudah pernah ditangani."""
    out: List[str] = []
    for ln in lines:
        if ln["who"] == "owner":
            out = []
        else:
            out.append(str(ln["text"]))
    return out


def build_content(contact: str, owner: str, style: str, note: str, lines: List[Dict[str, str]]) -> str:
    """Isi pesan pengguna ke model: profil dan percakapan sebagai DATA bertanda."""
    prof = [
        f"Nama pemilik ponsel: {neutralize(owner, 60) or '(tidak disebut)'}",
        f"Nama kontak: {neutralize(contact, 80) or '(tidak diketahui)'}",
    ]
    if neutralize(style, 120):
        prof.append(f"Gaya bicara yang diminta pemilik: {neutralize(style, 120)}")
    if neutralize(note, 200):
        prof.append(f"Catatan dari pemilik (satu-satunya fakta yang boleh kamu sampaikan): {neutralize(note, 200)}")
    conv = [f"[{'kontak' if ln['who'] == 'contact' else 'pemilik atau asisten'}] {neutralize(ln['text'], LINE_CHARS)}" for ln in lines[-MAX_LINES:]]
    return "<profil>\n" + "\n".join(prof) + "\n</profil>\n<percakapan>\n" + "\n".join(conv) + "\n</percakapan>\nTulis balasannya sekarang."


def fallback_text(owner: str) -> str:
    name = neutralize(owner, 60) or "pemilik ponsel ini"
    return f"Saat ini {name} tidak bisa membalas langsung. Pesanmu sudah diterima dan akan dibaca nanti."


def _shorten(text: str) -> str:
    if len(text) <= MAX_CHARS:
        return text
    cut = text[:MAX_CHARS]
    end = max(cut.rfind(". "), cut.rfind("! "), cut.rfind("? "))
    if end >= MAX_CHARS // 3:
        return cut[:end + 1].strip()
    if cut.endswith((".", "!", "?")):
        return cut
    space = cut.rfind(" ")
    return (cut[:space] if space >= MAX_CHARS // 3 else cut[:MAX_CHARS - 1]).rstrip(" ,;:-") + "…"


def _unsafe(text: str) -> bool:
    t = _DATE.sub(" ", text)
    return bool(_URL.search(t) or _EMAIL.search(t) or _NUMBERS.search(t) or _MONEY.search(t) or _COMMIT.search(t))


def clean_reply(raw: str, owner: str) -> Tuple[str, bool, bool]:
    """(balasan, diam, standar). Diam: model memilih tidak membalas. Standar: keluaran model ditolak dan diganti balasan aman."""
    text = _SPACES.sub(" ", _CONTROL.sub("", str(raw or ""))).strip()
    if _SKIP.search(text):
        return "", True, False
    m = _MARKER.match(text)
    if m and _MARKER_WORDS.search(m.group(0)):
        text = text[m.end():].strip()
    while len(text) >= 2 and text[0] in _QUOTES and text[-1] in _QUOTES:
        text = text[1:-1].strip()
    text = text.replace("<", "").replace(">", "")
    if not text or _unsafe(text):
        return fallback_text(owner), False, True
    return _shorten(text), False, False
