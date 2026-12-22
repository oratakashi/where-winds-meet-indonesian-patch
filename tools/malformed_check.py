#!/usr/bin/env python3
"""malformed_check.py — shard rusak harus ditolak sama persis oleh Rust dan Python.

    python tools/malformed_check.py      # butuh rust/target/release/wwm[.exe] (atau WWM_BIN)

parity_check.sh hanya membandingkan file game yang valid. Skrip ini membuat container v1
sintetis (tanpa data game, tanpa keystream), lalu menjalankan `info`, `dump` dan `patch`
kedua toolchain: file rusak harus gagal dengan pesan yang sama, file valid di batas area
teks harus tetap terbaca sama. Perintah yang gagal tidak boleh meninggalkan file output.
Shard rusak selalu yang kedua, setelah satu shard valid. Exit 1 kalau ada yang tidak sesuai.
"""
import os
import struct
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, ROOT)
from wwm_locmap import _slots_off, parse_shard, read_container, write_container  # noqa: E402

CAP, SLOT, BLOB = 3, 1, b"hello"
S = _slots_off(CAP)
FIELD = S + SLOT * 16 + 8                           # alamat field relOffset
BLOB_START = S + CAP * 16
REL = BLOB_START - FIELD                            # relOffset yang valid
OUTSIDE = "slot %d: nilai di luar blok" % SLOT


def shard(rel=REL, ln=len(BLOB), cut=None):
    b = bytearray(BLOB_START)
    struct.pack_into('<QQQ', b, 0, CAP, 1, 7)
    b[24:24 + CAP] = b'\x80' * CAP
    b[24 + SLOT] = 5
    b[24 + CAP] = 0xFF
    struct.pack_into('<QII', b, FIELD - 8, 0x4142434445464748, rel, ln)
    return (bytes(b) + BLOB)[:cut]


# nama -> (shard, pesan error; None = harus diterima)
CASES = {
    "valid": (shard(), None),
    "kosong di akhir blok": (shard(rel=REL + len(BLOB), ln=0), None),
    "offset ke slot sendiri": (shard(rel=0, ln=4), OUTSIDE),
    "offset 1 byte sebelum blob": (shard(rel=REL - 1, ln=1), OUTSIDE),
    "kosong sebelum blob": (shard(rel=0, ln=0), OUTSIDE),
    "offset lewat akhir blok": (shard(rel=0xFFFFFFFF), OUTSIDE),
    "kosong lewat akhir blok": (shard(rel=REL + len(BLOB) + 1, ln=0), OUTSIDE),
    "panjang lewat 1 byte": (shard(ln=len(BLOB) + 1), OUTSIDE),
    "panjang maksimum": (shard(ln=0xFFFFFFFF), OUTSIDE),
    "tabel slot terpotong": (shard(cut=BLOB_START - 1), "shard terpotong (slot)"),
}


def rust_bin():
    names = [os.environ.get("WWM_BIN")] + [
        os.path.join(ROOT, "rust", "target", "release", n) for n in ("wwm", "wwm.exe")]
    for n in names:
        if n and os.path.isfile(n):
            return os.path.abspath(n)
    sys.exit("malformed: binary Rust tidak ada — cargo build --release di rust/")


def entries(path):
    return [parse_shard(b) for b in read_container(path)[1][1:]]


def run(cmd, src, out, edits):
    """(berhasil, isi output atau baris error terakhir) satu perintah."""
    args = {"info": [src], "dump": [src, out], "patch": [src, edits, out, "--level", "3"]}
    tool, sub = cmd
    env = dict(os.environ, PYTHONUTF8="1", PYTHONIOENCODING="utf-8")
    r = subprocess.run(tool + [sub] + args[sub], capture_output=True, cwd=ROOT, env=env)
    if r.returncode:
        if os.path.exists(out):
            return False, "output separuh jadi tertinggal"
        err = r.stderr.decode("utf-8", "replace").strip().splitlines()
        return False, err[-1] if err else ""
    if sub == "info":
        return True, r.stdout.replace(b"\r\n", b"\n")
    if sub == "patch":      # encoder zstd-nya berbeda: bandingkan isi, bukan byte file
        return True, entries(out)
    with open(out, "rb") as f:
        return True, f.read().replace(b"\r\n", b"\n")


def check(job):
    tools, tmp, n, name, sub = job
    want = CASES[name][1]
    src = os.path.join(tmp, "%d.bin" % n)
    got = {}
    for t, tool in tools.items():
        out = os.path.join(tmp, "%d.%s.%s" % (n, sub, t))
        got[t] = run((tool, sub), src, out, os.path.join(tmp, "edits.jsonl"))
    if want is None:
        ok = all(g[0] for g in got.values()) and got["rust"][1] == got["py"][1]
        if sub == "patch":  # patch tanpa edit = isi sama dengan sumbernya
            ok = ok and got["py"][1] == entries(src)
    else:
        ok = all(not g[0] and g[1].endswith(": " + want) for g in got.values())
    return ok, "%-5s %-5s %s" % ("OK" if ok else "GAGAL", sub, name), got


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    tools = {"rust": [rust_bin()],
             "py": [sys.executable, os.path.join(ROOT, "wwm_locmap.py")]}
    fail = 0
    with tempfile.TemporaryDirectory() as tmp:
        open(os.path.join(tmp, "edits.jsonl"), "w").close()
        jobs = []
        for n, (name, (blk, _)) in enumerate(CASES.items()):
            write_container(os.path.join(tmp, "%d.bin" % n), 1,
                            [struct.pack('<QQII', 2, 2, 0, 1), shard(), blk], level=3)
            jobs += [(tools, tmp, n, name, sub) for sub in ("info", "dump", "patch")]
        with ThreadPoolExecutor(4) as ex:
            for ok, line, got in ex.map(check, jobs):
                print(line)
                if not ok:
                    fail = 1
                    for t, g in got.items():
                        print("      %s: %r" % (t, g))
    print("malformed: ADA YANG TIDAK SESUAI" if fail else "malformed: semua sesuai")
    return fail


if __name__ == '__main__':
    sys.exit(main())
