#!/usr/bin/env python3
"""PocketEnv 群宣传海报生成：3:4 明亮、1:1 暗夜，配色取自 site。

用法：./scripts/gen-posters.py
产物：site/public/assets/img/poster-community.jpg（3:4 明亮）、site/public/assets/img/poster-square.jpg（1:1 暗夜）
"""

import io
import math
import os
import re

from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = f"{ROOT}/site/public/assets/img/screens"
OUT = f"{ROOT}/site/public/assets/img"

SITE = "pocketenv.qqtheme.cn"

# 取自 site/assets/css/site.css 的浅色 / 暗夜主题
LIGHT = dict(bg="#f4fafb", text="#161d1e", muted="#46555a", faint="#6c7b80", accent="#00666e", hex=(0, 102, 110, 11))
# 暗夜版刻意把灰阶抬高：投影到手机上看，官方深灰会糊成一团
DARK = dict(bg="#0a0b0c", text="#f5f8fa", muted="#c5cfd7", faint="#9aa6b1", accent="#4dd0e1", hex=(77, 208, 225, 9))

FONT_DIRS = ("/usr/share/fonts/opentype/noto", "/usr/share/fonts/noto-cjk", "/Library/Fonts", "/System/Library/Fonts")
SC = 2  # TTC 内简体中文字面索引

SS = 4  # 圆角/描边的超采样倍数
SHADOW_PAD = 70  # 手机外框四周留给投影的透明边


def font_path(name):
    for d in FONT_DIRS:
        p = os.path.join(d, name)
        if os.path.exists(p):
            return p
    raise SystemExit(f"缺少 {name}：请先安装 Noto Sans CJK（Debian/Ubuntu: fonts-noto-cjk）")


def font(size, bold=True):
    return ImageFont.truetype(font_path(f"NotoSansCJK-{'Bold' if bold else 'Regular'}.ttc"), size, index=SC)


def draw_tracked(draw, text, f, cx, y, fill, tracking=0):
    """居中绘制带字距的文本（PIL 没有 letter-spacing）。"""
    widths = [draw.textlength(c, font=f) for c in text]
    total = sum(widths) + tracking * (len(text) - 1)
    x = cx - total / 2
    for c, w in zip(text, widths):
        draw.text((x, y), c, font=f, fill=fill)
        x += w + tracking


def draw_segments(draw, segments, f, cx, y, tracking=0):
    """一行多色文本：segments 为 [(text, color), ...]，整体居中。"""
    widths = [(sum(draw.textlength(c, font=f) for c in t) + tracking * (len(t) - 1), t, c) for t, c in segments]
    total = sum(w for w, _, _ in widths)
    x = cx - total / 2
    for w, t, color in widths:
        draw.text((x, y), t, font=f, fill=color)
        x += w


def draw_right(draw, text, f, right_x, center_y, fill):
    """右对齐绘制文本，纵向与 center_y 居中。"""
    bbox = draw.textbbox((0, 0), text, font=f)
    w, h = bbox[2] - bbox[0], bbox[3] - bbox[1]
    draw.text((right_x - w - bbox[0], center_y - h / 2 - bbox[1]), text, font=f, fill=fill)


def draw_labeled(draw, label, text, label_font, text_font, cx, y, label_color, text_color, gap=18):
    """一行「加粗标签 + 说明」，整体居中。"""
    lw = draw.textlength(label, font=label_font)
    tw = draw.textlength(text, font=text_font)
    x = cx - (lw + gap + tw) / 2
    draw.text((x, y), label, font=label_font, fill=label_color)
    draw.text((x + lw + gap, y), text, font=text_font, fill=text_color)


def hex_pattern(size, color, alpha, r=150, step=2.6):
    """低对比六边形网格水印：呼应 logo 的六边形外框。"""
    w, h = size
    layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    col = (*color, alpha)
    dx = r * 3**0.5 * step / 2
    dy = r * 1.5 * step / 2
    row = 0
    y = -r
    while y < h + r:
        x = -r if row % 2 == 0 else -r + dx
        while x < w + r:
            pts = [
                (x + r * math.cos(a), y + r * math.sin(a))
                for a in [math.radians(60 * i - 30) for i in range(6)]
            ]
            d.line(pts + [pts[0]], fill=col, width=2, joint="curve")
            x += dx * 2
        y += dy
        row += 1
    return layer


def _logo_manual(size, dark=False):
    """SVG 渲染不可用时的兜底：手绘圆角底 + 六边形 + 代码符。"""
    s = size * SS
    im = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    fill = (244, 250, 251, 255) if dark else (0, 0, 0, 255)
    ink = (10, 11, 12, 255) if dark else (255, 255, 255, 255)
    d.rounded_rectangle([0, 0, s - 1, s - 1], radius=s * 96 / 512, fill=fill)
    k = s / 512

    def p(x, y):
        return (x * k, y * k)

    hexagon = [p(256, 86), p(391.4, 162), p(391.4, 314), p(256, 390), p(120.6, 314), p(120.6, 162)]
    d.line(hexagon + [hexagon[0]], fill=ink, width=max(1, round(28 * k)), joint="curve")
    for poly in (
        [p(204, 200), p(160, 256), p(204, 312), p(226, 296), p(198, 256), p(226, 216)],
        [p(308, 200), p(352, 256), p(308, 312), p(286, 296), p(314, 256), p(286, 216)],
        [p(268, 184), p(244, 296), p(264, 296), p(288, 184)],
    ):
        d.polygon(poly, fill=ink)
    return im.resize((size, size), Image.LANCZOS)


def logo(size, dark=False):
    """直接渲染官网 logo：暗色底用 logo-inverse.svg。

    SVG 里自带「PocketEnv」字标，海报另画大字标，这里按注释块剥掉，避免缩小后糊成一团。
    """
    name = "logo-inverse.svg" if dark else "logo.svg"
    try:
        import cairosvg
    except ImportError:
        return _logo_manual(size, dark)
    with open(f"{ROOT}/site/public/assets/img/{name}", encoding="utf-8") as f:
        svg = f.read()
    svg = re.sub(r"\s*<!-- 应用徽标 -->.*?</g>", "", svg, flags=re.S)
    png = cairosvg.svg2png(bytestring=svg.encode(), output_width=size * SS, output_height=size * SS)
    return Image.open(io.BytesIO(png)).convert("RGBA").resize((size, size), Image.LANCZOS)


def phone(shot, width, radius_ratio=0.105, bezel_ratio=0.022, dark=False):
    """把截图装进手机外框：圆角屏 + 深色边框 + 柔和投影（暗色底改用青蓝辉光）。"""
    src = Image.open(f"{SHOTS}/{shot}").convert("RGB")
    h = round(width * src.height / src.width)
    src = src.resize((width, h), Image.LANCZOS)
    bezel = max(3, round(width * bezel_ratio))
    r = round(width * radius_ratio)
    outer_w, outer_h = width + bezel * 2, h + bezel * 2

    body_fill = (18, 21, 24, 255) if dark else (24, 27, 30, 255)
    outline = (77, 208, 225, 120) if dark else (127, 205, 214, 255)

    body = Image.new("RGBA", (outer_w * SS, outer_h * SS), (0, 0, 0, 0))
    bd = ImageDraw.Draw(body)
    bd.rounded_rectangle([0, 0, outer_w * SS - 1, outer_h * SS - 1], radius=(r + bezel) * SS, fill=body_fill)
    bd.rounded_rectangle(
        [0, 0, outer_w * SS - 1, outer_h * SS - 1],
        radius=(r + bezel) * SS,
        outline=outline,
        width=max(1, round(1.5 * SS)),
    )
    body = body.resize((outer_w, outer_h), Image.LANCZOS)

    screen = src.convert("RGBA")
    mask = Image.new("L", (width * SS, h * SS), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, width * SS - 1, h * SS - 1], radius=r * SS, fill=255)
    mask = mask.resize((width, h), Image.LANCZOS)
    body.paste(screen, (bezel, bezel), mask)

    pad = SHADOW_PAD
    canvas = Image.new("RGBA", (outer_w + pad * 2, outer_h + pad * 2), (0, 0, 0, 0))
    sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    fill = (77, 208, 225, 30) if dark else (22, 29, 30, 60)
    ImageDraw.Draw(sh).rounded_rectangle(
        [pad, pad + 10, pad + outer_w, pad + outer_h + 10], radius=r + bezel, fill=fill
    )
    canvas.alpha_composite(sh.filter(ImageFilter.GaussianBlur(34 if dark else 26)))
    canvas.alpha_composite(body, (pad, pad))
    return canvas


def poster_34():
    """群公告 / 公众号长图（明亮）：三机并列，主打项目工作台与 人工审查台。"""
    c = LIGHT
    W, H = 1440, 1920
    im = Image.new("RGB", (W, H), c["bg"]).convert("RGBA")
    im = Image.alpha_composite(im, hex_pattern((W, H), c["hex"][:3], c["hex"][3]))
    d = ImageDraw.Draw(im)

    # logo 与右侧两行字标整体居中对齐
    name_f, sub_f = font(52), font(28, False)
    top = d.textbbox((0, 0), "PocketEnv", font=name_f)[1] + 96
    bottom = d.textbbox((0, 0), "口袋环境", font=sub_f)[3] + 160
    row_center = (top + bottom) / 2
    im.alpha_composite(logo(96), (108, round(row_center - 48)))
    d.text((228, 96), "PocketEnv", font=name_f, fill=c["text"])
    d.text((230, 160), "口袋环境", font=sub_f, fill=c["faint"])
    draw_right(d, "免费 · 开源", font(34), W - 108, row_center, c["accent"])

    draw_tracked(d, "在手机上真干活", font(40), W / 2, 312, c["accent"], tracking=12)

    f = font(100)
    draw_segments(
        d,
        [("项目工作台", c["text"]), ("+", c["text"]), ("人工审查台", c["accent"])],
        f,
        W / 2,
        430,
    )

    # 三张并列：项目工作台、人工审查台、编辑器
    shot_w, gap = 320, 16
    bezel = max(3, round(shot_w * 0.022))
    visible = shot_w + bezel * 2
    step = visible + gap
    first_x = round((W - (visible * 3 + gap * 2)) / 2) - SHADOW_PAD
    for i, name in enumerate(("2a.jpg", "2b.jpg", "2c.jpg")):
        im.alpha_composite(phone(name, shot_w), (first_x + i * step, 600))

    d = ImageDraw.Draw(im)
    # 副文案落在两块功能上，而不是再讲一遍 Ubuntu
    draw_labeled(d, "项目管理", "新建 / 克隆 / 运行 / 生成发布包 / 起智能体", font(34), font(30, False), W / 2, 1508, c["text"], c["muted"])
    draw_labeled(d, "人工审查", "逐 hunk 标已审 · 只看未审 · 高风险先看", font(34), font(30, False), W / 2, 1572, c["text"], c["muted"])
    draw_tracked(d, "审查基线看累计改动 · 结构化 diff 折叠跳转", font(30, False), W / 2, 1636, c["muted"], tracking=1)
    draw_tracked(d, "安卓手机跑完整 Ubuntu 24.04 · 免 root · 免 Termux", font(26, False), W / 2, 1720, c["faint"], tracking=1)
    draw_tracked(d, SITE, font(26, False), W / 2, 1790, c["muted"], tracking=1)

    im.convert("RGB").save(f"{OUT}/poster-community.jpg", quality=92, subsampling=0)
    print("poster-community.jpg", im.size)


def poster_11():
    """群聊缩略图 / 朋友圈九宫格（暗夜）：完整的智能体开发环境，右侧智能体管理页。"""
    c = DARK
    W = H = 1080
    im = Image.new("RGB", (W, H), c["bg"]).convert("RGBA")
    im = Image.alpha_composite(im, hex_pattern((W, H), c["hex"][:3], c["hex"][3]))
    d = ImageDraw.Draw(im)

    shot = phone("6.jpg", 320, dark=True)
    # 让手机可见右缘距右边 80dp，给左侧清单让出宽度
    shot_x = (W - 80) - (shot.width - SHADOW_PAD)
    im.alpha_composite(shot, (shot_x, 115))

    # logo 与右侧两行字标整体居中对齐
    name_f, sub_f = font(34), font(22, False)
    top = d.textbbox((0, 0), "PocketEnv", font=name_f)[1] + 62
    bottom = d.textbbox((0, 0), "口袋环境", font=sub_f)[3] + 104
    row_center = (top + bottom) / 2
    im.alpha_composite(logo(64, dark=True), (72, round(row_center - 32)))
    d.text((158, 62), "PocketEnv", font=name_f, fill=c["text"])
    d.text((160, 104), "口袋环境", font=sub_f, fill=c["muted"])
    draw_right(d, "免费 · 开源", font(28), W - 72, row_center, c["accent"])

    d.text((72, 158), "在手机上真干活", font=font(22), fill=c["accent"])
    f = font(72)
    d.text((72, 190), "智能体", font=f, fill=c["text"])
    d.text((72 + 3 * 72, 190), "编程环境", font=f, fill=c["accent"])
    d.text((72, 302), "完整的 Ubuntu 24.04 · 免 root · 免 Termux · 约 3 MB", font=font(19, False), fill=c["muted"])

    # 小字清单：编程智能体 / 运行时 / 数据库 / 客户端开发 / 中间件 / 技能包 / 连接器
    rows = [
        ("编程智能体", "OpenCode · Claude Code · Codex · CodeBuddy 等 9 个"),
        ("技能包", "superpowers-zh · brooks-lint · impeccable · jscpd"),
        ("连接器", "Gen Image · Sculta 3D（MCP）"),
        ("语言运行时", "Node.js · Python · OpenJDK · Go · Rust · PHP · C/C++"),
        ("数据库", "MySQL · PostgreSQL · Redis"),
        ("客户端开发", "Android SDK · NDK · Gradle · Maven"),
        ("其他", "nginx · RustFS · OpenSearch"),
    ]
    label_font = font(18)
    col = max(d.textlength(l, font=label_font) for l, _ in rows) + 14
    # 右侧是手机，清单必须收在它左边，超宽就逐级缩小说明字号
    text_right = shot_x + SHADOW_PAD - 16
    value_size = 16
    while value_size > 14:
        value_font = font(value_size, False)
        if all(72 + col + d.textlength(v, font=value_font) <= text_right for _, v in rows):
            break
        value_size -= 1
    y = 368
    for label, value in rows:
        d.text((72, y), label, font=label_font, fill=c["text"])
        d.text((72 + col, y + 2), value, font=value_font, fill=c["muted"])
        y += 52

    d.text((72, 790), "设置页按需安装 · 数据与代码都在本机", font=font(19, False), fill=c["muted"])
    draw_tracked(d, SITE, font(22, False), W / 2, 966, c["muted"], tracking=1)

    im.convert("RGB").save(f"{OUT}/poster-square.jpg", quality=92, subsampling=0)
    print("poster-square.jpg", im.size)


if __name__ == "__main__":
    poster_34()
    poster_11()
