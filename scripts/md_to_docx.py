# -*- coding: utf-8 -*-
"""Convert project Markdown docs to Word (.docx)."""

from __future__ import annotations

import re
import sys
from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor


ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
OUT = DOCS / "word"


def set_run_font(run, name="微软雅黑", size=11, bold=False, code=False):
    run.bold = bold
    run.font.size = Pt(size)
    if code:
        run.font.name = "Consolas"
        run._element.rPr.rFonts.set(qn("w:eastAsia"), "Consolas")
        run.font.color.rgb = RGBColor(0x33, 0x33, 0x33)
    else:
        run.font.name = name
        run._element.rPr.rFonts.set(qn("w:eastAsia"), name)


def add_inline(paragraph, text: str, base_size=11):
    """Support **bold**, `code`, and plain text."""
    pattern = re.compile(r"(\*\*[^*]+\*\*|`[^`]+`|\[[^\]]+\]\([^)]+\))")
    pos = 0
    for m in pattern.finditer(text):
        if m.start() > pos:
            run = paragraph.add_run(text[pos : m.start()])
            set_run_font(run, size=base_size)
        token = m.group(0)
        if token.startswith("**"):
            run = paragraph.add_run(token[2:-2])
            set_run_font(run, size=base_size, bold=True)
        elif token.startswith("`"):
            run = paragraph.add_run(token[1:-1])
            set_run_font(run, size=base_size, code=True)
        else:
            # [text](url) -> text (url)
            link_m = re.match(r"\[([^\]]+)\]\(([^)]+)\)", token)
            if link_m:
                run = paragraph.add_run(f"{link_m.group(1)}（{link_m.group(2)}）")
                set_run_font(run, size=base_size)
            else:
                run = paragraph.add_run(token)
                set_run_font(run, size=base_size)
        pos = m.end()
    if pos < len(text):
        run = paragraph.add_run(text[pos:])
        set_run_font(run, size=base_size)


def parse_table(lines: list[str], start: int) -> tuple[list[list[str]], int]:
    rows = []
    i = start
    while i < len(lines) and lines[i].strip().startswith("|"):
        row = [c.strip() for c in lines[i].strip().strip("|").split("|")]
        # skip separator like |---|---|
        if all(re.fullmatch(r":?-{3,}:?", c.replace(" ", "")) for c in row):
            i += 1
            continue
        rows.append(row)
        i += 1
    return rows, i


def add_table(doc: Document, rows: list[list[str]]):
    if not rows:
        return
    cols = max(len(r) for r in rows)
    table = doc.add_table(rows=len(rows), cols=cols)
    table.style = "Table Grid"
    for r_idx, row in enumerate(rows):
        for c_idx in range(cols):
            cell = table.cell(r_idx, c_idx)
            cell.text = ""
            p = cell.paragraphs[0]
            text = row[c_idx] if c_idx < len(row) else ""
            add_inline(p, text, base_size=10)
            if r_idx == 0:
                for run in p.runs:
                    run.bold = True


def convert_md(md_path: Path, docx_path: Path):
    text = md_path.read_text(encoding="utf-8")
    lines = text.splitlines()
    doc = Document()

    section = doc.sections[0]
    section.top_margin = Inches(1)
    section.bottom_margin = Inches(1)
    section.left_margin = Inches(1)
    section.right_margin = Inches(1)

    style = doc.styles["Normal"]
    style.font.name = "微软雅黑"
    style._element.rPr.rFonts.set(qn("w:eastAsia"), "微软雅黑")
    style.font.size = Pt(11)

    i = 0
    in_code = False
    code_lang = ""
    code_buf: list[str] = []

    while i < len(lines):
        line = lines[i]

        # fenced code
        fence = re.match(r"^```(\w*)\s*$", line.strip())
        if fence:
            if not in_code:
                in_code = True
                code_lang = fence.group(1) or ""
                code_buf = []
            else:
                in_code = False
                p = doc.add_paragraph()
                label = "【代码块"
                if code_lang:
                    label += f" · {code_lang}"
                label += "】"
                run = p.add_run(label)
                set_run_font(run, size=10, bold=True)
                if code_lang.lower() == "mermaid":
                    tip = doc.add_paragraph()
                    add_inline(
                        tip,
                        "（说明：以下为 ER 图的 Mermaid 源码。可复制到 https://mermaid.live 导出图片后插入 Word/StarUML。）",
                        10,
                    )
                code_text = "\n".join(code_buf) if code_buf else ""
                cp = doc.add_paragraph()
                run = cp.add_run(code_text)
                set_run_font(run, size=9, code=True)
                code_buf = []
                code_lang = ""
            i += 1
            continue

        if in_code:
            code_buf.append(line)
            i += 1
            continue

        if not line.strip():
            i += 1
            continue

        # headings
        heading = re.match(r"^(#{1,6})\s+(.*)$", line)
        if heading:
            level = len(heading.group(1))
            title = heading.group(2).strip()
            # Word heading levels 1-9; keep 1-4 practical
            p = doc.add_heading(level=min(level, 4))
            p.clear()
            add_inline(p, title, base_size=16 if level == 1 else 14 if level == 2 else 12)
            i += 1
            continue

        # table
        if line.strip().startswith("|") and i + 1 < len(lines) and re.search(r"\|?\s*-{3,}", lines[i + 1]):
            rows, next_i = parse_table(lines, i)
            add_table(doc, rows)
            doc.add_paragraph()
            i = next_i
            continue

        # unordered list
        ul = re.match(r"^(\s*)[-*]\s+(.*)$", line)
        if ul:
            p = doc.add_paragraph(style="List Bullet")
            add_inline(p, ul.group(2).strip())
            i += 1
            continue

        # ordered list
        ol = re.match(r"^(\s*)\d+\.\s+(.*)$", line)
        if ol:
            p = doc.add_paragraph(style="List Number")
            add_inline(p, ol.group(2).strip())
            i += 1
            continue

        # blockquote
        if line.strip().startswith(">"):
            p = doc.add_paragraph()
            add_inline(p, line.strip().lstrip("> ").strip(), 11)
            for run in p.runs:
                run.italic = True
            i += 1
            continue

        # horizontal rule
        if re.fullmatch(r"-{3,}|_{3,}|\*{3,}", line.strip()):
            p = doc.add_paragraph("—" * 20)
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            i += 1
            continue

        p = doc.add_paragraph()
        add_inline(p, line.strip())
        i += 1

    docx_path.parent.mkdir(parents=True, exist_ok=True)
    doc.save(str(docx_path))
    print(f"OK: {md_path.name} -> {docx_path}")


def main():
    files = [
        "技术选型.md",
        "数据库设计.md",
        "API接口文档.md",
        "答辩说明-五项要求.md",
    ]
    OUT.mkdir(parents=True, exist_ok=True)
    for name in files:
        md = DOCS / name
        if not md.exists():
            print(f"SKIP missing: {md}", file=sys.stderr)
            continue
        convert_md(md, OUT / (md.stem + ".docx"))
    print(f"\nWord files saved to: {OUT}")


if __name__ == "__main__":
    main()
