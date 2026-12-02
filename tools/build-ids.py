#!/usr/bin/env python3
"""Adds newly registered makers to Siren's ID lists, keeping the existing entries as they are.

Usage: tools/build-ids.py MANUF.gz COMPANY_IDENTIFIERS.yaml MEMBER_UUIDS.yaml

- app/src/main/assets/oui.txt          <- Wireshark's manuf file (GPL-2.0-or-later), 24-bit prefixes:
  https://www.wireshark.org/download/automated/data/manuf.gz
- app/src/main/assets/bt_companies.txt <- Bluetooth SIG company identifiers:
  https://bitbucket.org/bluetooth-SIG/public/raw/main/assigned_numbers/company_identifiers/company_identifiers.yaml
- app/src/main/assets/bt_member_uuids.txt <- Bluetooth SIG member service UUIDs:
  https://bitbucket.org/bluetooth-SIG/public/raw/main/assigned_numbers/uuids/member_uuids.yaml

Each file is "<hex id>\\t<short name>" per line. New names are shortened the way the existing ones
are ("Roku, Inc." -> "Roku").
"""
import gzip
import os
import re
import sys

ASSETS = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets")
SUFFIX = re.compile(
    r"[ ,]*\b(inc|incorporated|llc|l\.l\.c|ltd|limited|co|corp|corporation|company|gmbh|ag|a/s|as|ab|oy|bv|b\.v|nv|sa|s\.a|"
    r"srl|s\.r\.l|spa|s\.p\.a|pty|plc|kg|sas|sarl|oü|kk|k\.k|pte)\b\.?$",
    re.IGNORECASE,
)


def short(name):
    n = name.strip().strip("'\"").strip()
    n = re.sub(r"\s*(GmbH\s*)?&\s*Co\.?\s*KG\s*$", "", n, flags=re.IGNORECASE).strip()
    for _ in range(4):
        m = SUFFIX.sub("", n).strip().rstrip(",").strip()
        if m == n:
            break
        n = m
    return n.replace("\t", " ") or name.strip()


def read(path):
    out = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            k, _, v = line.rstrip("\n").partition("\t")
            if k:
                out[k.upper()] = v
    return out


def write(path, entries, key_order):
    with open(path, "w", encoding="utf-8") as f:
        for k in key_order(entries):
            f.write(f"{k}\t{entries[k]}\n")


def yaml_pairs(path, key):
    text = open(path, encoding="utf-8").read()
    for m in re.finditer(rf"-\s*{key}:\s*0x([0-9A-Fa-f]+)\s*\n\s*name:\s*(.+)", text):
        yield m.group(1).upper(), m.group(2)


def main():
    manuf, companies, members = sys.argv[1:4]
    oui_path = os.path.join(ASSETS, "oui.txt")
    oui = read(oui_path)
    added = 0
    with gzip.open(manuf, "rt", encoding="utf-8", errors="replace") as f:
        for line in f:
            if line.startswith("#"):
                continue
            p = [x.strip() for x in line.split("\t")]
            if len(p) < 2 or len(p[0]) != 8:  # only whole 24-bit prefixes
                continue
            k = p[0].replace(":", "").upper()
            if k not in oui and p[1] and "IEEE Registration Authority" not in (p[2] if len(p) > 2 else p[1]):
                oui[k] = p[1]
                added += 1
    write(oui_path, oui, lambda e: sorted(e))
    print(f"oui.txt: +{added} ({len(oui)})")

    for path, src, key, width, order in (
        (os.path.join(ASSETS, "bt_companies.txt"), companies, "value", 4, True),
        (os.path.join(ASSETS, "bt_member_uuids.txt"), members, "uuid", 4, True),
    ):
        cur = read(path)
        added = 0
        for k, v in yaml_pairs(src, key):
            k = k.zfill(width)
            if k not in cur:
                cur[k] = short(v)
                added += 1
        write(path, cur, lambda e: sorted(e, key=lambda x: int(x, 16), reverse=order))
        print(f"{os.path.basename(path)}: +{added} ({len(cur)})")


if __name__ == "__main__":
    main()
