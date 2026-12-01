# -*- coding: utf-8 -*-
"""Build requirements analysis Word doc with embedded images."""

from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
IMG = DOCS / "images"
OUT = DOCS / "word" / "需求分析文档.docx"
ASSETS = Path(r"C:\Users\lsytx\.cursor\projects\d\assets")

IMAGE_MAP = {
    "req-functional-structure.jpg": "功能结构图",
    "req-usecase.jpg": "用例图",
    "req-flow-publish-note.jpg": "发布笔记业务流程图",
    "req-flow-category.jpg": "分类管理业务流程图",
    "req-ui-wireframes.jpg": "界面线框原型",
}


def set_run_font(run, size=11, bold=False):
    run.font.size = Pt(size)
    run.bold = bold
    run.font.name = "微软雅黑"
    run._element.rPr.rFonts.set(qn("w:eastAsia"), "微软雅黑")


def add_heading(doc, text, level=1):
    p = doc.add_heading(level=level)
    p.clear()
    run = p.add_run(text)
    set_run_font(run, size=16 if level == 1 else 14 if level == 2 else 12, bold=True)


def add_para(doc, text, bold=False):
    p = doc.add_paragraph()
    run = p.add_run(text)
    set_run_font(run, bold=bold)
    return p


def add_table(doc, rows):
    table = doc.add_table(rows=len(rows), cols=len(rows[0]))
    table.style = "Table Grid"
    for i, row in enumerate(rows):
        for j, cell in enumerate(row):
            table.cell(i, j).text = ""
            p = table.cell(i, j).paragraphs[0]
            run = p.add_run(str(cell))
            set_run_font(run, size=10, bold=(i == 0))
    doc.add_paragraph()


def add_image(doc, filename, caption, width=6.2):
    path = IMG / filename
    if not path.exists():
        add_para(doc, f"【缺图】{caption}（{filename}）", bold=True)
        return
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run()
    run.add_picture(str(path), width=Inches(width))
    cap = doc.add_paragraph()
    cap.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r = cap.add_run(f"图：{caption}")
    set_run_font(r, size=10, bold=True)
    for run in cap.runs:
        run.font.color.rgb = RGBColor(0x55, 0x55, 0x55)


def ensure_images():
    IMG.mkdir(parents=True, exist_ok=True)
    for name in IMAGE_MAP:
        src = ASSETS / name
        # tool may save as .jpg even if requested .png
        if not src.exists():
            alt = ASSETS / name.replace(".jpg", ".png")
            src = alt if alt.exists() else src
        if src.exists():
            target = IMG / name
            target.write_bytes(src.read_bytes())


def main():
    ensure_images()
    doc = Document()
    style = doc.styles["Normal"]
    style.font.name = "微软雅黑"
    style._element.rPr.rFonts.set(qn("w:eastAsia"), "微软雅黑")
    style.font.size = Pt(11)

    title = doc.add_paragraph()
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r = title.add_run("NoteAI 智能知识笔记系统")
    set_run_font(r, size=18, bold=True)
    st = doc.add_paragraph()
    st.alignment = WD_ALIGN_PARAGRAPH.CENTER
    r2 = st.add_run("需求分析文档")
    set_run_font(r2, size=16, bold=True)

    add_table(
        doc,
        [
            ["项目", "内容"],
            ["系统名称", "NoteAI 智能知识笔记系统"],
            ["课程", "软件工程综合实践"],
            ["对应阶段", "需求分析（约 8 学时）"],
            ["版本", "V1.0"],
            ["数据库设计", "由组员使用 StarUML 另行绘制 ER 图"],
        ],
    )

    add_heading(doc, "1 引言", 1)
    add_heading(doc, "1.1 编写目的", 2)
    add_para(
        doc,
        "明确系统建设目标、用户角色、功能范围与核心业务流程，作为后续数据库设计、API 设计与开发联调的依据。",
    )
    add_heading(doc, "1.2 项目背景", 2)
    add_para(
        doc,
        "大学生课程笔记分散、分类混乱、难以检索复用。本系统提供分类管理、Markdown 写作、知识图谱与 AI 辅助的一站式知识笔记平台，区分学生端与管理员端。",
    )
    add_heading(doc, "1.3 术语", 2)
    add_table(
        doc,
        [
            ["术语", "含义"],
            ["学科", "一级分类，如计算机、数学"],
            ["细分", "二级分类，挂在学科下，如数据结构"],
            ["笔记广场", "公开已发布笔记的浏览与筛选区"],
            ["AI助手", "侧边 Copilot，支持总结等能力"],
        ],
    )

    add_heading(doc, "2 需求描述", 1)
    add_heading(doc, "2.1 总体目标", 2)
    for t in [
        "用户注册登录与角色区分（学生/管理员）",
        "两级笔记分类（学科→细分）的维护与使用",
        "笔记编写、发布、浏览、筛选",
        "知识图谱可视化",
        "AI 辅助总结（可扩展 SpringAI/Agent）",
        "管理员用户管理、内容审核、数据看板",
    ]:
        add_para(doc, "• " + t)

    add_heading(doc, "2.2 用户角色", 2)
    add_table(
        doc,
        [
            ["角色", "说明", "主要诉求"],
            ["学生", "普通学习者", "分类、写作、广场、图谱、AI"],
            ["管理员", "平台管理者", "用户、审核、数据概览"],
        ],
    )

    add_heading(doc, "2.3 学生端功能需求", 2)
    add_table(
        doc,
        [
            ["编号", "功能", "优先级", "简述"],
            ["F-S01", "注册登录", "高", "账号密码登录，获取 Token"],
            ["F-S02", "笔记广场", "高", "分页浏览公开笔记，搜索"],
            ["F-S03", "分类筛选", "高", "按学科、细分筛选"],
            ["F-S04", "我的笔记", "高", "查看本人笔记"],
            ["F-S05", "写笔记/发布", "高", "Markdown，选学科+细分"],
            ["F-S06", "笔记详情", "高", "正文、标签、AI总结"],
            ["F-S07", "笔记分类管理", "高", "维护学科与细分"],
            ["F-S08", "知识图谱", "中", "知识点可视化"],
            ["F-S09", "AI助手", "中", "Copilot/总结"],
        ],
    )

    add_heading(doc, "2.4 管理员端功能需求", 2)
    add_table(
        doc,
        [
            ["编号", "功能", "优先级", "简述"],
            ["F-A01", "用户管理", "中", "查看用户信息"],
            ["F-A02", "内容审核", "中", "审核公开内容"],
            ["F-A03", "数据看板", "中", "数据概览"],
        ],
    )

    add_heading(doc, "2.5 非功能需求", 2)
    add_table(
        doc,
        [
            ["类型", "要求"],
            ["易用性", "分类两级清晰可理解"],
            ["性能", "列表分页，接口秒级响应"],
            ["安全性", "登录鉴权，密码不明文存储"],
            ["可维护性", "前后端分离，接口文档化"],
            ["可扩展性", "AI 可替换为 SpringAI/Agent"],
        ],
    )

    add_heading(doc, "3 功能结构图", 1)
    add_para(doc, "系统功能按学生端、管理员端划分，结构如下。")
    add_image(doc, "req-functional-structure.jpg", "NoteAI 功能结构图")

    add_heading(doc, "4 用例图", 1)
    add_para(doc, "主要参与者为学生与管理员，核心用例如下。")
    add_image(doc, "req-usecase.jpg", "NoteAI 用例图")
    add_heading(doc, "4.1 用例清单", 2)
    add_table(
        doc,
        [
            ["用例", "参与者", "简述"],
            ["登录", "学生/管理员", "账号密码进入系统"],
            ["浏览笔记广场", "学生", "查看公开笔记"],
            ["按分类筛选", "学生", "学科/细分过滤"],
            ["编写发布笔记", "学生", "编辑并发布"],
            ["管理学科细分", "学生", "维护两级分类"],
            ["查看知识图谱", "学生", "浏览图谱"],
            ["使用AI总结", "学生", "获取摘要"],
            ["管理用户", "管理员", "用户维护"],
            ["审核内容", "管理员", "内容审核"],
            ["查看数据看板", "管理员", "统计概览"],
        ],
    )
    add_heading(doc, "4.2 若需在 StarUML 重画", 2)
    for t in [
        "新建 Use Case Diagram",
        "添加 Actor：学生、管理员",
        "画系统边界 NoteAI系统，内部添加上表用例",
        "连接关联线后导出 PNG",
    ]:
        add_para(doc, "• " + t)

    add_heading(doc, "5 核心业务流程图", 1)
    add_heading(doc, "5.1 发布笔记流程", 2)
    add_para(doc, "登录 → 确认分类存在 → 写笔记 → 选择发布/草稿 → 广场可见。")
    add_image(doc, "req-flow-publish-note.jpg", "发布笔记业务流程图")
    add_heading(doc, "5.2 分类管理流程", 2)
    add_para(doc, "进入分类页 → 新建学科/细分/删除（有子项或笔记则拦截）→ 刷新供筛选使用。")
    add_image(doc, "req-flow-category.jpg", "分类管理业务流程图")

    add_heading(doc, "6 界面原型", 1)
    add_para(doc, "以下为低保真线框。建议再补充系统真实截图作为高保真原型（课件检查重点）。")
    add_image(doc, "req-ui-wireframes.jpg", "关键界面线框原型")
    add_heading(doc, "6.1 界面说明", 2)
    add_para(doc, "登录页：系统名、账号、密码、登录/注册。演示账号 alice/123456、admin/123456。",)
    add_para(doc, "笔记广场：侧栏菜单、搜索、学科/细分标签、笔记卡片列表。")
    add_para(doc, "写笔记：标题、学科与细分下拉、Markdown 编辑区、发布按钮。")
    add_para(doc, "笔记分类：树表展示学科细分，支持新建/编辑/删除。")
    add_heading(doc, "6.2 建议补充的真实截图", 2)
    add_table(
        doc,
        [
            ["序号", "页面", "用途"],
            ["1", "登录页", "入口"],
            ["2", "笔记广场（含分类筛选）", "核心浏览"],
            ["3", "笔记分类页", "核心分类"],
            ["4", "写笔记页", "核心写作"],
            ["5", "笔记详情/AI", "AI相关"],
            ["6", "管理端页面", "角色差异"],
        ],
    )

    add_heading(doc, "7 与后续阶段衔接", 1)
    add_table(
        doc,
        [
            ["后续阶段", "本文支撑"],
            ["数据库与API设计", "角色功能已定，分类/笔记实体明确"],
            ["前后端开发联调", "以 F-Sxx / F-Axx 为开发清单"],
            ["AI改进", "F-S09 可升级 SpringAI/Agent"],
            ["系统验收", "按用例做演示脚本"],
        ],
    )

    add_heading(doc, "8 课件成果对照", 1)
    add_table(
        doc,
        [
            ["课件要求", "本文位置", "状态"],
            ["需求描述", "第2章", "已完成"],
            ["功能结构图或用例图", "第3、4章", "已提供"],
            ["核心业务流程图", "第5章", "已提供"],
            ["界面原型", "第6章", "已提供线框"],
            ["数据库设计", "另附", "组员自行绘制"],
        ],
    )

    add_heading(doc, "附录 演示账号", 1)
    add_table(
        doc,
        [
            ["账号", "密码", "角色"],
            ["admin", "123456", "管理员"],
            ["alice", "123456", "学生"],
        ],
    )

    OUT.parent.mkdir(parents=True, exist_ok=True)
    doc.save(str(OUT))
    print("OK", OUT)


if __name__ == "__main__":
    main()
