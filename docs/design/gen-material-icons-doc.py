#!/usr/bin/env python3
"""生成 docs/design/material-icons.md：从锁定的依赖 AAR 提取图标清单。"""

import io
import os
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "app/src/main/java"
LOCKFILE = ROOT / "app/gradle.lockfile"
OUT = ROOT / "docs/design/material-icons.md"
GRADLE_CACHE = (
    Path(os.environ.get("GRADLE_USER_HOME", "~/.gradle")).expanduser() / "caches/modules-2/files-2.1"
)

STYLES = ("filled", "outlined", "rounded", "sharp", "twotone")
MODULES = {
    "core": "androidx.compose.material:material-icons-core-android",
    "extended": "androidx.compose.material:material-icons-extended-android",
}


def locked_version(module):
    """从 app/gradle.lockfile 取模块解析后的版本，避免读到缓存里的旧版本。"""
    pattern = re.compile(rf"^{re.escape(module)}:([^=]+)=")
    for line in LOCKFILE.read_text(encoding="utf-8").splitlines():
        matched = pattern.match(line)
        if matched:
            return matched.group(1)
    sys.exit(f"错误：{LOCKFILE} 中找不到 {module} 的版本，请先执行 ./gradlew :app:dependencies")


def icon_jar(module):
    """按锁文件版本打开模块 AAR 内的 classes.jar。"""
    group, artifact = module.split(":")
    version = locked_version(module)
    base = artifact.removesuffix("-android")
    aars = sorted((GRADLE_CACHE / group / artifact / version).glob(f"*/{base}-release.aar"))
    if not aars:
        sys.exit(f"错误：{GRADLE_CACHE} 下找不到 {artifact}-{version}，请先构建项目以下载依赖")
    with zipfile.ZipFile(aars[0]) as bundle:
        return zipfile.ZipFile(io.BytesIO(bundle.read("classes.jar")))


def read_icons(module):
    plain = {}
    auto = {}
    with icon_jar(module) as jar:
        for name in jar.namelist():
            matched = re.fullmatch(r"androidx/compose/material/icons/([a-z]+)/([A-Za-z0-9_]+)Kt\.class", name)
            if matched and matched.group(1) in STYLES:
                plain.setdefault(matched.group(2), set()).add(matched.group(1))
                continue
            matched = re.fullmatch(
                r"androidx/compose/material/icons/automirrored/([a-z]+)/([A-Za-z0-9_]+)Kt\.class", name
            )
            if matched and matched.group(1) in STYLES:
                auto.setdefault(matched.group(2), set()).add(matched.group(1))
    return plain, auto


def merge(*sources):
    merged = {}
    for source in sources:
        for icon, styles in source.items():
            merged.setdefault(icon, set()).update(styles)
    return merged


core_plain, core_auto = read_icons(MODULES["core"])
ext_plain, ext_auto = read_icons(MODULES["extended"])
plain = merge(core_plain, ext_plain)
auto = merge(core_auto, ext_auto)
core_version = locked_version(MODULES["core"])
ext_version = locked_version(MODULES["extended"])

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
    "> 由 `docs/design/gen-material-icons-doc.py` 从锁定依赖自动生成，请勿手工增删条目；依赖升级后重跑该脚本。",
    "",
    "## 来源",
    "",
    f"- 依赖：`androidx.compose.material:material-icons-core:{core_version}`（随 material3 传递引入，"
    f"{len(core_plain)} 个基础图标）与 `androidx.compose.material:material-icons-extended:{ext_version}`"
    "（Compose BOM 引入），版本取自 `app/gradle.lockfile`。",
    f"- 数量：普通图标 {len(plain_names)} 个、AutoMirrored 图标 {len(auto_names)} 个；"
    "每个图标都提供 Filled / Outlined / Rounded / Sharp / TwoTone 五种风格。",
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
