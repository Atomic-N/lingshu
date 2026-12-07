#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 SPEC.md 第 4 节抽取 sql 代码块，写 sql/schema.sql，保证与 SPEC 逐字一致。"""
import re
import sys
from pathlib import Path

FENCE = chr(96) * 3

ROOT = Path(__file__).resolve().parents[1]
text = (ROOT / "SPEC.md").read_text(encoding="utf-8")
start = text.index("## 4. 数据模型")
end = text.index("## 5. 状态机")
section = text[start:end]

lines = section.splitlines()
try:
    i0 = next(i for i, l in enumerate(lines) if l.strip() == FENCE + "sql")
    i1 = next(i for i, l in enumerate(lines) if i > i0 and l.strip() == FENCE)
except StopIteration:
    sys.exit("未找到 sql 代码块")
ddl = "\n".join(lines[i0 + 1:i1]).rstrip() + "\n"

tables = re.findall(r"CREATE TABLE IF NOT EXISTS\s+(\w+)", ddl)
expected = ["sys_users", "model_channels", "workflow_definitions", "workflow_instances", "node_execution_logs"]
if tables != expected:
    sys.exit("表清单不符：%s" % tables)

out = ROOT / "sql" / "schema.sql"
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text("-- 由 tools/extract_ddl.py 从 SPEC.md 第 4 节自动抽取，请勿手改\n" + ddl, encoding="utf-8")
print("已从 SPEC 第 4 节抽取 %d 张表 -> %s" % (len(tables), out.relative_to(ROOT)))
print("表：" + ", ".join(tables))
