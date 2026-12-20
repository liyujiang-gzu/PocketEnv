#!/usr/bin/env python3
"""生成 docs/design/material-icons.md：从 material-icons-extended 依赖 jar 提取图标清单。"""

import glob
import re
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "app/src/main/java"
OUT = ROOT / "docs/design/material-icons.md"

jar = sorted(glob.glob("/root/.gradle/caches/**/material-icons-extended-release-api.jar", recursive=True))[0]
jars = [
    sorted(glob.glob("/root/.gradle/caches/**/material-icons-core-release-api.jar", recursive=True))[0],
    jar,
]

styles = ("filled", "outlined", "rounded", "sharp", "twotone")
plain = {}
auto = {}
for jar_path in jars:
    with zipfile.ZipFile(jar_path) as zf:
        for name in zf.namelist():
            m = re.fullmatch(r"androidx/compose/material/icons/([a-z]+)/([A-Za-z0-9_]+)Kt\.class", name)
            if m and m.group(1) in styles:
                plain.setdefault(m.group(2), set()).add(m.group(1))
                continue
            m = re.fullmatch(r"androidx/compose/material/icons/automirrored/([a-z]+)/([A-Za-z0-9_]+)Kt\.class", name)
            if m and m.group(1) in styles:
                auto.setdefault(m.group(2), set()).add(m.group(1))

usage = {}
pattern = re.compile(
    r"Icons\.(Default|Filled|Outlined|Rounded|Sharp|TwoTone|AutoMirrored\.(?:Filled|Outlined|Rounded|Sharp|TwoTone))\.([A-Za-z0-9_]+)"
)
for path in SRC.rglob("*.kt"):
    for style, icon in pattern.findall(path.read_text(encoding="utf-8")):
        if style.startswith("AutoMirrored."):
            usage.setdefault(("auto", icon), set()).add(style)
        else:
            style = "Filled" if style == "Default" else style
            usage.setdefault(("plain", icon), set()).add(style)


def cell(key, icon):
    used = usage.get((key, icon))
    return "、".join(sorted(used)) if used else "—"


def section(key, icons, title):
    lines = [f"## {title}", "", f"共 {len(icons)} 个。", ""]
    groups = {}
    for icon in icons:
        groups.setdefault(icon[0].upper(), []).append(icon)
    for letter in sorted(groups):
        lines += [f"### {letter}", "", "| 图标 | 本项目使用的风格 |", "| --- | --- |"]
        lines += [f"| {icon} | {cell(key, icon)} |" for icon in sorted(groups[letter], key=str.lower)]
        lines.append("")
    return lines


plain_names = sorted(plain)
auto_names = sorted(auto)
doc = [
    "# Material Icons 图标清单",
    "",
    "> 由 `docs/design/gen-material-icons-doc.py` 从依赖 jar 自动生成，请勿手工增删条目；依赖升级后重跑该脚本。",
    "",
    "## 来源",
    "",
    "- 依赖：`androidx.compose.material:material-icons-core:1.7.8`（随 material3 传递引入，49 个基础图标）与 `androidx.compose.material:material-icons-extended:1.7.8`（Compose BOM 引入），均已锁定于 `app/gradle.lockfile`。",
    "- 数量：普通图标 %d 个、AutoMirrored 图标 %d 个；每个图标都提供 Filled / Outlined / Rounded / Sharp / TwoTone 五种风格。" % (len(plain_names), len(auto_names)),
    "",
    "## 用法",
    "",
    "```kotlin",
    "import androidx.compose.material.icons.Icons",
    "import androidx.compose.material.icons.outlined.Info",
    "",
    "Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(24.dp))",
    "```",
    "",
    "- `Icons.Default.*` 等价于 `Icons.Filled.*`；其余风格换 import 包名即可（`outlined` / `rounded` / `sharp` / `twotone`）。",
    "- 需要随布局方向镜像的图标（返回、撤销、缩进等）位于 `Icons.AutoMirrored.*`，见文末清单。",
    "- 本项目约定：操作类优先 Filled，说明类 ⓘ 使用 `Icons.Outlined.Info`；尺寸 24dp，`tint` 跟随主题（见 `DESIGN.md` §Icons）。",
    "",
]
doc += section("plain", plain_names, "普通图标")
doc += section("auto", auto_names, "AutoMirrored 图标")
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text("\n".join(doc).rstrip() + "\n", encoding="utf-8")
print(f"wrote {OUT} ({len(plain_names)} + {len(auto_names)} icons)")
