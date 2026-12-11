#!/usr/bin/env python3
"""Распил однофайлового дампа репозитория в дерево файлов (формат D59).

Читает дамп формата dump_repo.py (секции `ФАЙЛ N/M: <путь>`, разделённые
строками `####...`) и раскладывает содержимое секций по реальным файлам в
каталоге-дереве. Пути в дампе — с обратными слэшами (Windows), приводятся
к виду с прямыми слэшами.

Использование:
    python split_dump_to_tree.py <дамп> <каталог-дерево>
    python split_dump_to_tree.py hydro-calculation-repo/hydro-calculation hydro-calculation-repo

Существующие файлы перезаписываются. Файл с именем, совпадающим с именем
дампа, в дерево не попадает (это сырьё, а не файл репозитория).
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

HEADER_RE = re.compile(r"^ФАЙЛ (\d+)/(\d+): (.+)$")
SEP_RE = re.compile(r"^#{10,}$")


def split_sections(lines: list[str]) -> list[tuple[str, list[str]]]:
    """Секции дампа: (путь, строки содержимого). Шапка-дерево отбрасывается.

    Формат секции: строка `ФАЙЛ N/M: <путь>`, затем разделитель `####...`,
    затем тело до следующего разделителя. Разделитель внутри тела не
    ожидается (код и документация его не содержат).
    """
    sections: list[tuple[str, list[str]]] = []
    current: tuple[str, list[str]] | None = None
    in_body = False
    for line in lines:
        stripped = line.strip()
        match = HEADER_RE.match(stripped)
        if match:
            if current:
                sections.append(current)
            path = match.group(3).replace("\\", "/")
            current = (path, [])
            in_body = False
            continue
        if current is None:
            continue
        if SEP_RE.match(stripped):
            in_body = True
            continue
        if in_body:
            current[1].append(line)
    if current:
        sections.append(current)
    result = []
    for path, body in sections:
        while body and not body[0].strip():
            body = body[1:]
        while body and not body[-1].strip():
            body = body[:-1]
        result.append((path, body))
    return result


def main() -> int:
    """Точка входа: дамп → дерево файлов."""
    if len(sys.argv) != 3:
        print(__doc__)
        return 1
    dump_path = Path(sys.argv[1])
    tree_root = Path(sys.argv[2])
    lines = dump_path.read_text(encoding="utf-8", errors="replace").splitlines()
    sections = split_sections(lines)
    written = 0
    for rel, body in sections:
        if rel == dump_path.name:
            print(f"  SKIP (это сам дамп): {rel}")
            continue
        target = tree_root / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text("\n".join(body) + "\n", encoding="utf-8")
        written += 1
    print(f"[split_dump_to_tree] секций: {len(sections)}, записано файлов: {written}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
