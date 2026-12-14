#!/usr/bin/env python3
"""Синхронизация правил и скиллов агентов из docs в кодовые репозитории группы.

Канон:
    docs/.clinerules/*.md    -> <repo>/.clinerules/          (правила: ядро и paths-правила)
    docs/skills/<имя>/**     -> <repo>/.cline/skills/<имя>/  (нативные скиллы Cline)

Дополнительно удаляет из репозиториев остатки прежней раскладки:
mdc-правила 00-07, плоские skills/*.md и устаревшие копии скиллов.

Запуск:
    python scripts/sync_clinerules.py            # синхронизировать
    python scripts/sync_clinerules.py --check    # только сверить (без правок)

Только стандартная библиотека, только файловые операции.
"""

import hashlib
import shutil
import sys
from pathlib import Path

DOCS_ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = DOCS_ROOT.parent
TARGETS = ("hydro-backend-tests", "sdku-test-tools")

# Остатки прежней раскладки правил: подлежат удалению из репозиториев.
LEGACY_RULES = (
    "00-docs-map.mdc",
    "01-agent-workflow.mdc",
    "02-code-quality.mdc",
    "03-global-guard.mdc",
    "04-testing-policy.mdc",
    "05-agent-discipline.mdc",
    "06-agent-economy.mdc",
    "07-verification.mdc",
)
# Остатки прежней раскладки скиллов: плоские markdown-файлы в <repo>/skills/.
LEGACY_SKILLS = (
    "new-test-case.md",
    "impact-sync.md",
    "complexity-assess.md",
)


def md5(path: Path) -> str:
    """Хеш содержимого файла для сверки копий."""
    return hashlib.md5(path.read_bytes()).hexdigest()[:8]


def iter_canon():
    """Пары (исходный файл канона, относительный путь назначения)."""
    for src in sorted((DOCS_ROOT / ".clinerules").glob("*.md")):
        yield src, Path(".clinerules") / src.name
    skills_root = DOCS_ROOT / "skills"
    skill_dirs = sorted(p for p in skills_root.iterdir() if p.is_dir())
    for skill_dir in skill_dirs:
        for src in sorted(skill_dir.rglob("*")):
            if src.is_file():
                rel = src.relative_to(skill_dir)
                yield src, Path(".cline") / "skills" / skill_dir.name / rel


def sync_one(src: Path, dst: Path, check_only: bool) -> str:
    """Сверяет или копирует один файл; возвращает статусную строку."""
    if not dst.exists():
        status = "MISSING"
    elif md5(src) != md5(dst):
        status = "DIFF"
    else:
        return f"  OK      {dst}"
    if not check_only:
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src, dst)
        status = "SYNCED" if status == "DIFF" else "CREATED"
    return f"  {status:7} {dst}"


def clean_legacy(repo: Path, check_only: bool) -> int:
    """Удаляет остатки прежней раскладки; возвращает число найденных."""
    found = 0
    rules_dir = repo / ".clinerules"
    for name in LEGACY_RULES:
        old = rules_dir / name
        if old.exists():
            found += 1
            if not check_only:
                old.unlink()
            print(f"  {'STALE' if check_only else 'REMOVED':7} {old}")
    for name in LEGACY_SKILLS:
        old = repo / "skills" / name
        if old.exists():
            found += 1
            if not check_only:
                old.unlink()
            print(f"  {'STALE' if check_only else 'REMOVED':7} {old}")
    legacy_dir = repo / "skills"
    if not check_only and legacy_dir.is_dir() and not any(legacy_dir.iterdir()):
        legacy_dir.rmdir()
    return found


def clean_stale(repo: Path, canon_rel: set, check_only: bool) -> int:
    """Удаляет файлы в управляемых каталогах, которых нет в каноне."""
    found = 0
    for managed in (repo / ".clinerules", Path(".cline") / "skills"):
        base = repo / managed
        if not base.is_dir():
            continue
        for path in sorted(base.rglob("*")):
            if not path.is_file():
                continue
            rel = path.relative_to(repo)
            if rel in canon_rel:
                continue
            found += 1
            if not check_only:
                path.unlink()
            print(f"  {'STALE' if check_only else 'REMOVED':7} {rel}")
    return found


def main() -> int:
    """Точка входа: синхронизация канона во все целевые репозитории."""
    check_only = "--check" in sys.argv
    mode = "check" if check_only else "sync"
    print(f"[sync_clinerules] mode={mode}")

    canon = list(iter_canon())
    if not canon:
        print("[sync_clinerules] нет файлов канона - нечего делать")
        return 1
    canon_rel = {dst for _, dst in canon}

    problems = 0
    for target in TARGETS:
        repo = REPO_ROOT / target
        if not repo.is_dir():
            print(f"  SKIP    {target}: репозиторий не найден")
            continue
        print(f"[{target}]")
        for src, rel in canon:
            line = sync_one(src, repo / rel, check_only)
            print(line)
            if line.split()[0] in ("DIFF", "MISSING"):
                problems += 1
        problems += clean_legacy(repo, check_only)
        problems += clean_stale(repo, canon_rel, check_only)

    if check_only and problems:
        print(f"[sync_clinerules] расхождений: {problems} - запустите без --check")
        return 1
    print("[sync_clinerules] готово")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())