#!/usr/bin/env python3
"""Builds the optional fatal-crash download (fatal-crashes.txt.gz) from NHTSA's FARS data.

Usage: tools/build-fatal-crashes.py FIRST_YEAR LAST_YEAR | gzip -9 > updates/data/fatal-crashes.txt.gz
Downloads each year's national CSV from https://static.nhtsa.gov/nhtsa/downloads/FARS/ (public
domain, US government work) into a temporary folder and keeps only what Siren needs.

FARS lists every fatal motor-vehicle crash on US public roads, with its location. Each year is
published about 15 months after it ends.

Format (UTF-8, tab-separated, sorted by latitude):
  #siren-fatal-crashes 1 <first year>-<last year>
  latitude <TAB> longitude <TAB> year <TAB> month <TAB> hour (99 = unknown) <TAB> people killed <TAB> road
"""
import csv
import io
import sys
import tempfile
import urllib.request
import zipfile

URL = "https://static.nhtsa.gov/nhtsa/downloads/FARS/{y}/National/FARS{y}NationalCSV.zip"


def rows(year, tmp):
    path = f"{tmp}/{year}.zip"
    req = urllib.request.Request(URL.format(y=year), headers={"User-Agent": "Siren data build"})
    with urllib.request.urlopen(req, timeout=300) as r, open(path, "wb") as f:
        f.write(r.read())
    with zipfile.ZipFile(path) as z:
        name = next(n for n in z.namelist() if n.lower().endswith("accident.csv"))
        with z.open(name) as raw:
            for r in csv.DictReader(io.TextIOWrapper(raw, encoding="utf-8-sig", errors="replace")):
                try:
                    lat, lon = float(r["LATITUDE"]), float(r["LONGITUD"])
                except (KeyError, ValueError):
                    continue
                if not (-90 <= lat <= 90 and -180 <= lon <= 180) or (lat == 0 and lon == 0):
                    continue  # 77.7777 / 88.8888 / 99.9999 mean "not reported"
                road = " ".join(r.get("TWAY_ID", "").split()).replace("\t", " ")[:40]
                yield (round(lat, 5), round(lon, 5), year, int(r["MONTH"]), int(r["HOUR"]), int(r["FATALS"]), road)


def main():
    first, last = int(sys.argv[1]), int(sys.argv[2])
    out = []
    with tempfile.TemporaryDirectory() as tmp:
        for y in range(first, last + 1):
            got = list(rows(y, tmp))
            print(f"{y}: {len(got)} crashes", file=sys.stderr)
            out += got
    out.sort()
    w = sys.stdout
    w.write(f"#siren-fatal-crashes 1 {first}-{last}\n")
    for lat, lon, y, m, h, k, road in out:
        w.write(f"{lat:.5f}\t{lon:.5f}\t{y}\t{m}\t{h}\t{k}\t{road}\n")
    print(f"{len(out)} crashes written", file=sys.stderr)


if __name__ == "__main__":
    main()
