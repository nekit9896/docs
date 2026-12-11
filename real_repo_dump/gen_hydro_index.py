#!/usr/bin/env python3
"""Генератор скелета карты дампа hydro-calculation (формат дерева, D59).

Обходит дерево `hydro-calculation-repo/` и выдаёт markdown-скелет
`hydro-calculation-INDEX.md`: таблицу «путь | подсказка | описание».

Колонка «описание» заполняется ВРУЧНУЮ и при регенерации переносится из
текущей версии карты; «подсказка» — первая осмысленная строка файла и
пересоздаётся скриптом. Секция «Контрактные зоны» (выше таблицы) тоже
переносится из текущей версии карты. Однофайловый дамп-сырьё в таблицу
не попадает.

Использование (из этой папки):
    python gen_hydro_index.py                     # печатает скелет в stdout
    python gen_hydro_index.py > hydro-calculation-INDEX.md
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

TREE = Path(__file__).with_name("hydro-calculation-repo")
INDEX = Path(__file__).with_name("hydro-calculation-INDEX.md")
RAW_DUMP = "hydro-calculation"
DESC_RE = re.compile(r"^\| `([^`]+)` \| .* \| (.*) \|$")


def collect_files() -> list[Path]:
    """Файлы дерева (без сырого дампа), отсортированные по пути."""
    files = [p for p in sorted(TREE.rglob("*")) if p.is_file()]
    return [p for p in files if p.relative_to(TREE).as_posix() != RAW_DUMP]


def hint_of(path: Path) -> str:
    """Первая осмысленная строка файла: javadoc, комментарий или объявление."""
    try:
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return ""
    collected: list[str] = []
    for line in lines:
        stripped = line.strip()
        if (
            not stripped
            or stripped.startswith(("package ", "import ", "@", "|"))
            or stripped == "---"
        ):
            if collected:
                break
            continue
        if stripped.startswith(("#", "*", "/**", "*/", "//", "<!--")):
            collected.append(stripped.lstrip("#/* <!-").rstrip("*/> ").strip())
            if len(collected) >= 2:
                break
            continue
        if collected:
            return " ".join(collected)[:110]
        return stripped[:110]
    return " ".join(collected)[:110]


def load_manual() -> tuple[str, dict[str, str]]:
    """Текущая карта: секция зон (вручную) и описания файлов (вручную)."""
    zones, descriptions = "", {}
    if not INDEX.exists():
        return zones, descriptions
    text = INDEX.read_text(encoding="utf-8", errors="replace")
    zone_match = re.search(r"(## Контрактные зоны.*?)(?=^## Файлы)", text, re.S | re.M)
    if zone_match:
        zones = zone_match.group(1).rstrip() + "\n"
    for line in text.splitlines():
        match = DESC_RE.match(line)
        if match:
            descriptions[match.group(1)] = match.group(2)
    return zones, descriptions


def main() -> int:
    """Точка входа: печатает скелет карты дампа в stdout."""
    zones, descriptions = load_manual()
    print("# hydro-calculation — карта дампа кода (`real_repo_dump/hydro-calculation-repo`)")
    print()
    print("Навигационный слой по дампу репозитория **hydro-calculation** (дерево файлов)")
    print("для задач автотестирования: где что лежит, а не документация каждого метода.")
    print()
    print("**Как читать.** Дамп — дерево файлов; `source`-якорь — путь файла")
    print("(`real_repo_dump/hydro-calculation-repo/<путь>`), диапазоны строк —")
    print("volatile-подсказка. Скелет таблицы генерируется:")
    print("`python gen_hydro_index.py > hydro-calculation-INDEX.md`")
    print("(колонка «Описание» и «Контрактные зоны» заполняются вручную и при")
    print("регенерации переносятся из текущей версии карты).")
    print()
    if zones:
        print(zones)
        print()
    print("## Файлы")
    print()
    print("| Путь | Подсказка | Описание |")
    print("|---|---|---|")
    for path in collect_files():
        rel = path.relative_to(TREE).as_posix()
        hint = hint_of(path).replace("|", "\\|")
        desc = descriptions.get(rel, "—").replace("|", "\\|")
        print(f"| `{rel}` | {hint} | {desc} |")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
