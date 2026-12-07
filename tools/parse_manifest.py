#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 SPEC.md 第 3 节解析 75 个类名，导出 docs/class_manifest.csv（序号,类名,包,类型,是否进类图）。"""
import csv
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SPEC = ROOT / "SPEC.md"
OUT = ROOT / "docs" / "class_manifest.csv"

text = SPEC.read_text(encoding="utf-8")
start = text.index("## 3. 类清单总表")
end = text.index("## 4. 数据模型")
section = text[start:end]

rows = []
for line in section.splitlines():
    if not re.match(r"^\|\s*(\d+)\s*\|", line):
        continue
    cells = [c.strip() for c in line.strip().strip("|").split("|")]
    if len(cells) < 6:
        continue
    rows.append({
        "序号": int(cells[0]),
        "类名": cells[1].strip(),
        "包": cells[2].strip(),
        "类型": cells[3].strip(),
    })

if len(rows) != 75:
    sys.exit("类清单条数不符：期望 75，实际 %d" % len(rows))

names = [r["类名"] for r in rows]
dup = sorted({n for n in names if names.count(n) > 1})
if dup:
    sys.exit("存在重名类：%s" % dup)

for i, r in enumerate(rows, start=1):
    if r["序号"] != i:
        sys.exit("序号不连续：第 %d 行序号为 %d" % (i, r["序号"]))

OUT.parent.mkdir(parents=True, exist_ok=True)
with OUT.open("w", encoding="utf-8-sig", newline="") as f:
    w = csv.writer(f)
    w.writerow(["序号", "类名", "包", "类型", "是否进类图"])
    for r in rows:
        w.writerow([r["序号"], r["类名"], r["包"], r["类型"], "是" if r["序号"] <= 51 else "否"])

a = [r for r in rows if r["序号"] <= 51]
b = [r for r in rows if r["序号"] > 51]
print("SPEC 解析成功：共 %d 个类（A 组 %d，B 组 %d）-> %s" % (len(rows), len(a), len(b), OUT.relative_to(ROOT)))
pkgs = {}
for r in rows:
    pkgs[r["包"]] = pkgs.get(r["包"], 0) + 1
for k in sorted(pkgs):
    print("  %-30s %d" % (k, pkgs[k]))
