#!/usr/bin/env python3
"""截图瘦身：缩到 810 宽，压到 120 KB 以内。

文字密集的浅色截图用 JPEG 很难压进 120 KB 又不糊，这类图自动改存 WebP
（同样是 810 宽、体积更小、文字更清晰），并删掉同名 JPG。

原图先备份到 tmp/<文件名>.bak；已经是 810 宽且不超限的图跳过，避免二次压缩。

用法：
    ./scripts/optimize-screenshots.py 2a.jpg 2b.jpg     # 指定 screens 下的文件名
    ./scripts/optimize-screenshots.py /path/to/any.png  # 也接受绝对/相对路径
    ./scripts/optimize-screenshots.py                   # 只列出需要瘦身的图，不改动
"""

import os
import shutil
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SHOTS = ROOT / "site/public/assets/img/screens"
BACKUP_DIR = ROOT / "tmp"

TARGET_WIDTH = 810
LIMIT_BYTES = 120 * 1024
JPEG_QUALITY = 88
JPEG_MIN_QUALITY = 60
WEBP_QUALITY = 78


def backup(src: Path) -> None:
    dst = BACKUP_DIR / f"{src.name}.bak"
    if not dst.exists():
        BACKUP_DIR.mkdir(exist_ok=True)
        shutil.copy2(src, dst)


def fit_width(img: Image.Image) -> Image.Image:
    if img.width <= TARGET_WIDTH:
        return img
    height = round(img.height * TARGET_WIDTH / img.width)
    return img.resize((TARGET_WIDTH, height), Image.LANCZOS)


def resize(src: Path) -> None:
    raw = Image.open(src).convert("RGB")
    if raw.width <= TARGET_WIDTH and src.stat().st_size < LIMIT_BYTES:
        print(f"{src.name}: 已是 {raw.width}px / {src.stat().st_size / 1024:.1f} KB，跳过")
        return
    if src.suffix.lower() == ".webp":
        save_webp(src, raw, keep_source=True)
        return

    img = fit_width(raw)

    backup(src)
    tmp = src.with_name(f".{src.stem}.tmp.jpg")
    quality = JPEG_QUALITY
    while True:
        img.save(tmp, "JPEG", quality=quality, optimize=True, progressive=True)
        size = tmp.stat().st_size
        if size < LIMIT_BYTES:
            os.replace(tmp, src)
            src.chmod(0o644)
            print(f"{src.name}: {img.width}x{img.height} JPEG q={quality} -> {size / 1024:.1f} KB")
            return
        if quality <= JPEG_MIN_QUALITY:
            break
        quality -= 2
    tmp.unlink()

    # JPEG 压到这个质量仍超限：换 WebP，文字边缘明显更干净
    save_webp(src, img, keep_source=False)


def save_webp(src: Path, img: Image.Image, keep_source: bool) -> None:
    img = fit_width(img)
    dst = src.with_suffix(".webp")
    quality = WEBP_QUALITY
    while True:
        img.save(dst, "WEBP", quality=quality, method=6)
        size = dst.stat().st_size
        if size < LIMIT_BYTES or quality <= 60:
            break
        quality -= 3
    dst.chmod(0o644)
    print(f"{dst.name}: {img.width}x{img.height} WebP q={quality} -> {size / 1024:.1f} KB")
    if not keep_source and dst != src:
        src.unlink()
        print(f"  已用 WebP 替代 {src.name}（JPEG 无法在 {JPEG_MIN_QUALITY} 质量内压到 120 KB）")


def pending() -> list[Path]:
    out = []
    for p in sorted(SHOTS.iterdir()):
        if p.suffix.lower() not in (".jpg", ".jpeg", ".png", ".webp"):
            continue
        if p.stat().st_size >= LIMIT_BYTES or Image.open(p).width > TARGET_WIDTH:
            out.append(p)
    return out


if __name__ == "__main__":
    if not sys.argv[1:]:
        todo = pending()
        if todo:
            print("以下截图超过 810 宽或 120 KB，可作为参数传入：")
            for p in todo:
                print(f"  {p.name}  {Image.open(p).width}px  {p.stat().st_size / 1024:.1f} KB")
        else:
            print("所有截图都已是 810 宽 / 120 KB 以内")
        sys.exit(0)

    for arg in sys.argv[1:]:
        path = Path(arg)
        resize(path if path.exists() else SHOTS / arg)
