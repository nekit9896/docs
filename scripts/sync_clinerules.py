#!/usr/bin/env python3
"""Синхронизация правил агентов из docs в кодовые репозитории группы.

Канон: docs/.clinerules/ (01-07) и docs/skills/. Копирует в
hydro-backend-tests и sdku-test-tools. Файл 00-docs-map.mdc не трогает:
его копии в кодовых репо — репо-специфичные заглушки.

Запуск:
    python scripts/sync_clinerules.py            # скопировать
    python scripts/sync_clinerules.py --check    # только сверить хеши

Только стандартная библиотека, только файловые операции.
"""

import hashlib
import shutil
import sys
from pathlib import Path

DOCS_ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = DOCS_ROOT.parent
TARGETS = ("hydro-backend-tests", "sdku-test-tools")
# 00-docs-map.mdc исключён: в кодовых репо — свои заглушки-отсылки.
RULES_PREFIXES = ("01-", "02-", "03-", "04-", "05-", "06-", "07-")


def md5(path: Path) -> str:
    """Хеш содержимого файла для сверки копий."""
    return hashlib.md5(path.read_bytes()).hexdigest()[:8]


def sync_one(src: Path, dst: Path, check_only: bool) -> str:
    """Сверяет или копирует один файл; возвращает статусную строку."""
    if not dst.exists():
        status = "MISSING"
    elif md5(src) != md5(dst):
        status = "DIFF"
    else:
        return f"  OK      {dst.relative_to(REPO_ROOT)}"
    if not check_only:
        shutil.copyfile(src, dst)
        status = "SYNCED" if status == "DIFF" else "CREATED"
    return f"  {status:7} {dst.relative_to(REPO_ROOT)}"


def main() -> int:
    """Точка входа: синхронизация правил и скиллов во все целевые репо."""
    check_only = "--check" in sys.argv
    mode = "check" if check_only else "sync"
    print(f"[sync_clinerules] mode={mode}")

    sources = [
        p for p in sorted((DOCS_ROOT / ".clinerules").iterdir())
        if p.is_file() and p.name.startswith(RULES_PREFIXES)
    ]
    sources += sorted((DOCS_ROOT / "skills").glob("*.md"))
    if not sources:
        print("[sync_clinerules] нет файлов канона — нечего делать")
        return 1

    problems = 0
    for target in TARGETS:
        target_root = REPO_ROOT / target
        if not target_root.is_dir():
            print(f"  SKIP    {target}: репозиторий не найден")
            continue
        print(f"[{target}]")
        for src in sources:
            if src.parent.name == "skills":
                dst = target_root / "skills" / src.name
            else:
                dst = target_root / ".clinerules" / src.name
            line = sync_one(src, dst, check_only)
            print(line)
            if line.split()[0] in ("DIFF", "MISSING"):
                problems += 1

    if check_only and problems:
        print(f"[sync_clinerules] расхождений: {problems} — запустите без --check")
        return 1
    print("[sync_clinerules] готово")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
