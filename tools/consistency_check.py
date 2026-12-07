#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""一致性自检脚本。
检查 2a：src 下每个 .java 的类名 in docs/class_manifest.csv
检查 2b：04_class_diagram.puml 中类名 subset of manifest 且数量 = 51
检查 3 ：docs/01_requirements.md 的 18 个用例名 与 01_usecase.puml 完全一致
"""
import csv
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
errors = []

rows = list(csv.DictReader((ROOT / "docs" / "class_manifest.csv").read_text(encoding="utf-8-sig").splitlines()))
names = [r["类名"] for r in rows]
name_set = set(names)
a_set = {r["类名"] for r in rows if r["是否进类图"] == "是"}
b_set = {r["类名"] for r in rows if r["是否进类图"] == "否"}

print("=" * 78)
print("检查 0：manifest 自身（75 行 / A 组 51 / B 组 24 / 无重名）")
print("=" * 78)
print("  行数          = %d  （期望 75）" % len(rows))
print("  A 组（进类图）= %d  （期望 51）" % len(a_set))
print("  B 组（不进图）= %d  （期望 24）" % len(b_set))
print("  唯一类名      = %d" % len(name_set))
if len(rows) != 75 or len(a_set) != 51 or len(b_set) != 24 or len(name_set) != 75:
    errors.append("manifest 自身条数不符")
print("  结论：%s" % ("PASS" if not errors else "FAIL"))

print()
print("=" * 78)
print("检查 2a：src 下每个 .java 的类名 must be in manifest")
print("=" * 78)
src = ROOT / "src"
java_files = sorted(src.rglob("*.java")) if src.exists() else []
print("  扫描目录：%s" % (src if src.exists() else "src（不存在）"))
print("  .java 文件数 = %d" % len(java_files))
bad = []
for f in java_files:
    if f.stem not in name_set:
        bad.append("%s -> %s" % (f.relative_to(ROOT), f.stem))
for x in bad:
    print("  [不一致] " + x)
if not java_files:
    print("  说明：本阶段只产出文档与图、不写业务代码，src 为空集，本条平凡通过。")
if bad:
    errors.append("src 出现 manifest 外的类：%s" % bad)
print("  结论：%s" % ("PASS" if not bad else "FAIL"))

print()
print("=" * 78)
print("检查 2b：04_class_diagram.puml 类名 subset of manifest 且数量 = 51")
print("=" * 78)
puml = (ROOT / "docs" / "diagrams" / "04_class_diagram.puml").read_text(encoding="utf-8")
decl = re.findall(r"^\s*(?:abstract\s+class|class|interface)\s+([A-Za-z_]\w*)", puml, re.M)
uniq = list(dict.fromkeys(decl))
extra = sorted(set(uniq) - name_set)
missing = sorted(a_set - set(uniq))
print("  声明框总数 = %d，去重后 = %d" % (len(decl), len(uniq)))
print("  不在 manifest 的类名：" + (str(extra) if extra else "无"))
print("  A 组漏画的类名    ：" + (str(missing) if missing else "无"))
if extra:
    errors.append("类图出现 manifest 外的类：%s" % extra)
if len(uniq) != 51:
    errors.append("类图类名数量 %d != 51" % len(uniq))
if missing:
    errors.append("类图漏画：%s" % missing)
print("  结论：%s" % ("PASS" if not extra and not missing and len(uniq) == 51 else "FAIL"))

print()
print("=" * 78)
print("检查 3：01_requirements.md 的 18 个用例名 与 01_usecase.puml 完全一致")
print("=" * 78)
req = (ROOT / "docs" / "01_requirements.md").read_text(encoding="utf-8")
req_uc = re.findall(r"（用例：([^）]+)）", req)
req_uniq = list(dict.fromkeys(req_uc))
uc_puml_text = (ROOT / "docs" / "diagrams" / "01_usecase.puml").read_text(encoding="utf-8")
puml_uc = re.findall(r'^\s*usecase\s+"([^"]+)"', uc_puml_text, re.M)
print("  需求文档用例标注 = %d 处，去重 = %d 个" % (len(req_uc), len(req_uniq)))
print("  用例图 usecase    = %d 个" % len(puml_uc))
only_req = [x for x in req_uniq if x not in puml_uc]
only_puml = [x for x in puml_uc if x not in req_uniq]
print("  仅需求文档有：" + (str(only_req) if only_req else "无"))
print("  仅用例图有  ：" + (str(only_puml) if only_puml else "无"))
if len(req_uniq) != 18:
    errors.append("需求文档用例名去重为 %d（期望 18）" % len(req_uniq))
if len(puml_uc) != 18:
    errors.append("用例图用例数 %d（期望 18）" % len(puml_uc))
if only_req or only_puml:
    errors.append("用例名不一致")

print()
print("  逐条比对（需求文档 -> 用例图）：")
for n in req_uniq:
    print("    %-14s %s" % (n, "命中" if n in puml_uc else "缺失"))

core = ["触发工作流执行", "路由模型请求", "编排与回滚工作流"]
ucdoc = (ROOT / "docs" / "02_usecases.md").read_text(encoding="utf-8")
print()
print("  三个核心用例规约名核对（02_usecases.md vs 01_usecase.puml）：")
for c in core:
    ok_doc = ("**" + c + "**") in ucdoc
    ok_puml = c in puml_uc
    print("    %-14s 02 文档=%s  用例图=%s" % (c, "有" if ok_doc else "缺", "有" if ok_puml else "缺"))
    if not (ok_doc and ok_puml):
        errors.append("核心用例名不一致：" + c)
print("  结论：%s" % ("PASS" if len(req_uniq) == 18 and len(puml_uc) == 18 and not only_req and not only_puml else "FAIL"))

print()
print("=" * 78)
if errors:
    print("总计：FAIL，%d 项不一致" % len(errors))
    for e in errors:
        print("  - " + e)
    sys.exit(1)
print("总计：全部 PASS（检查 0 / 2a / 2b / 3）")
