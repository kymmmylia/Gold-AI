#!/usr/bin/env python3
"""Generate a portable Word handover from current Gold AI Markdown records."""
from datetime import datetime, timezone
from pathlib import Path
import argparse

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.shared import Inches, Pt, RGBColor

ROOT = Path(__file__).resolve().parents[1]
CORE = [
    ROOT / "README.md",
    ROOT / "docs" / "UPGRADE_PROGRESS.md",
    ROOT / "docs" / "STAGE_CHECKLIST.md",
    ROOT / "docs" / "GPT_HANDOVER.md",
]


def add_markdown(doc, path):
    if not path.exists():
        return
    doc.add_page_break()
    doc.add_heading(path.name, level=1)
    for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = raw.rstrip()
        if not line.strip():
            continue
        if line.startswith("# "):
            doc.add_heading(line[2:].strip(), level=1)
        elif line.startswith("## "):
            doc.add_heading(line[3:].strip(), level=2)
        elif line.startswith("### "):
            doc.add_heading(line[4:].strip(), level=3)
        elif line.startswith("- [x]") or line.startswith("- [X]"):
            doc.add_paragraph("[x] " + line[5:].strip(), style="List Bullet")
        elif line.startswith("- [ ]"):
            doc.add_paragraph("[ ] " + line[5:].strip(), style="List Bullet")
        elif line.startswith("- ") or line.startswith("* "):
            doc.add_paragraph(line[2:].strip(), style="List Bullet")
        elif line.startswith("> "):
            p = doc.add_paragraph(line[2:].strip())
            for run in p.runs:
                run.italic = True
        elif line.startswith("|") or line.startswith("```"):
            p = doc.add_paragraph()
            p.paragraph_format.space_after = Pt(0)
            run = p.add_run(line)
            run.font.name = "Consolas"
            run.font.size = Pt(7)
        else:
            doc.add_paragraph(line)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", default="Gold-AI-Master-Stage-Checklist-and-GPT-Handover.docx")
    args = parser.parse_args()

    stage_audits = sorted((ROOT / "docs").glob("STAGE_*.md"))
    sources = list(dict.fromkeys(CORE + stage_audits))
    doc = Document()
    section = doc.sections[0]
    section.top_margin = Inches(0.65)
    section.bottom_margin = Inches(0.65)
    section.left_margin = Inches(0.72)
    section.right_margin = Inches(0.72)

    normal = doc.styles["Normal"]
    normal.font.name = "Aptos"
    normal.font.size = Pt(9)
    normal.font.color.rgb = RGBColor(35, 48, 55)
    for name, size, color in [
        ("Title", 25, RGBColor(176, 133, 45)),
        ("Heading 1", 17, RGBColor(176, 133, 45)),
        ("Heading 2", 13, RGBColor(24, 95, 104)),
        ("Heading 3", 10, RGBColor(48, 70, 78)),
    ]:
        style = doc.styles[name]
        style.font.name = "Aptos Display"
        style.font.size = Pt(size)
        style.font.bold = True
        style.font.color.rgb = color

    title = doc.add_paragraph()
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = title.add_run("GOLD AI")
    run.bold = True
    run.font.size = Pt(28)
    run.font.color.rgb = RGBColor(176, 133, 45)

    subtitle = doc.add_paragraph()
    subtitle.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = subtitle.add_run("MASTER STAGE CHECKLIST AND GPT HANDOVER")
    run.bold = True
    run.font.size = Pt(14)
    run.font.color.rgb = RGBColor(24, 95, 104)

    meta = doc.add_paragraph()
    meta.alignment = WD_ALIGN_PARAGRAPH.CENTER
    meta.add_run(
        "Generated from current repository documents - "
        + datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    ).italic = True

    doc.add_paragraph(
        "Portable continuity record. The GitHub repository is the canonical source of truth. "
        "A new GPT account must verify the live branch, pull request, commit and CI status before continuing."
    )
    doc.add_heading("Included records", level=1)
    for path in sources:
        if path.exists():
            doc.add_paragraph(str(path.relative_to(ROOT)), style="List Bullet")
    for path in sources:
        add_markdown(doc, path)

    output = Path(args.output)
    if not output.is_absolute():
        output = ROOT / output
    output.parent.mkdir(parents=True, exist_ok=True)
    doc.save(output)
    print("Generated", output, "from", len([p for p in sources if p.exists()]), "Markdown files.")


if __name__ == "__main__":
    main()
