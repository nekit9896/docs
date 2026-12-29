#!/usr/bin/env python3
"""Раскладка DSH-канона из docs/harness в точки входа DeepSeek Harness.

Канон (docs/harness):
    core.md                        -> sdku_tests/AGENTS.md
    agents/<репозиторий>/.../AGENTS.md -> <репозиторий>/.../AGENTS.md
    skills/<имя>/**                -> sdku_tests/.dsh/skills/<имя>/**
    standards/python.md            -> .dsh/skills/<скилл>/references/python.md
                                      для code-change и review

Общие стандарты копируются в references скиллов, которые их используют, —
чтобы скилл был самодостаточным при загрузке в другом рабочем каталоге.

Запуск (из корня группы sdku_tests):
    python docs/scripts/sync_harness.py            # разложить канон
    python docs/scripts/sync_harness.py --check    # только сверить (без правок)

Только стандартная библиотека, только файловые операции.
"""

import hashlib
import shutil
import sys
from pathlib import Path

DOCS_ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = DOCS_ROOT.parent
HARNESS_ROOT = DOCS_ROOT / "harness"
REPO_AGENTS_SRC = HARNESS_ROOT / "agents"
SKILLS_SRC = HARNESS_ROOT / "skills"
STANDARDS_SRC = HARNESS_ROOT / "standards"
DSH_SKILLS_DST = REPO_ROOT / ".dsh" / "skills"

# Скиллы, получающие общие стандарты Python в references.
STANDARD_RECEIVERS = ("code-change", "review")
STANDARD_FILE = "python.md"


def file_hash(path: Path) -> str:
    """Возвращает короткий md5-хеш содержимого файла для сверки копий."""
    return hashlib.md5(path.read_bytes()).hexdigest()[:8]


def collect_managed_files():
    """Собирает соответствие «источник канона -> целевой файл DSH»."""
    pairs = []

    core_src = HARNESS_ROOT / "core.md"
    if core_src.is_file():
        pairs.append((core_src, REPO_ROOT / "AGENTS.md"))

    if REPO_AGENTS_SRC.is_dir():
        for src in sorted(REPO_AGENTS_SRC.rglob("AGENTS.md")):
            rel = src.relative_to(REPO_AGENTS_SRC)
            pairs.append((src, REPO_ROOT / rel))

    if SKILLS_SRC.is_dir():
        for skill_dir in sorted(p for p in SKILLS_SRC.iterdir() if p.is_dir()):
            for src in sorted(skill_dir.rglob("*")):
                if src.is_file():
                    rel = src.relative_to(SKILLS_SRC)
                    pairs.append((src, DSH_SKILLS_DST / rel))

    standards_src = STANDARDS_SRC / STANDARD_FILE
    if standards_src.is_file():
        for skill_name in STANDARD_RECEIVERS:
            dst = DSH_SKILLS_DST / skill_name / "references" / STANDARD_FILE
            pairs.append((standards_src, dst))

    return pairs


def sync_one(src: Path, dst: Path, check_only: bool) -> tuple[str, bool]:
    """Сверяет или копирует один файл; возвращает статус и признак расхождения."""
    if not src.is_file():
        return f"  MISSING_SRC {src}", True
    if not dst.exists():
        if check_only:
            return f"  MISSING {dst}", True
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src, dst)
        return f"  CREATED {dst}", True
    if file_hash(src) == file_hash(dst):
        return f"  OK      {dst}", False
    if check_only:
        return f"  DIFF    {dst}", True
    shutil.copyfile(src, dst)
    return f"  UPDATED {dst}", True


def clean_stale(expected_targets: set, check_only: bool) -> int:
    """Удаляет лишние файлы в управляемом каталоге .dsh/skills; считает их."""
    found = 0
    if not DSH_SKILLS_DST.is_dir():
        return 0
    for path in sorted(DSH_SKILLS_DST.rglob("*")):
        if not path.is_file():
            continue
        if path in expected_targets:
            continue
        found += 1
        if not check_only:
            path.unlink()
        print(f"  {'STALE' if check_only else 'REMOVED':7} {path}")
    if not check_only:
        for directory in sorted(DSH_SKILLS_DST.rglob("*"), reverse=True):
            if directory.is_dir() and not any(directory.iterdir()):
                directory.rmdir()
    return found


def main() -> int:
    """Точка входа: синхронизация канона или проверка расхождений."""
    check_only = "--check" in sys.argv
    mode = "check" if check_only else "sync"
    print(f"[sync_harness] mode={mode} root={REPO_ROOT}")

    pairs = collect_managed_files()
    if not pairs:
        print("[sync_harness] канон пуст - нечего делать")
        return 1

    problems = 0
    for src, dst in pairs:
        line, changed = sync_one(src, dst, check_only)
        print(line)
        if changed:
            problems += 1

    expected_targets = {dst for _, dst in pairs}
    problems += clean_stale(expected_targets, check_only)

    if check_only and problems:
        print(f"[sync_harness] расхождений: {problems} - запустите без --check")
        return 1
    print("[sync_harness] готово")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
