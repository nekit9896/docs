#!/usr/bin/env python3
"""Валидатор документации docs: ссылки, ID, front-matter, статусы, кейсы и индексы.

Проверки:
    1. Front-matter фрагментов знаний (KB-*) и кейсов (HY-*): обязательные поля,
       допустимые статусы, формат ID, уникальность ID.
    2. Ссылки requires/related указывают на существующие KB-*/HY-*.
    3. Кейс лежит в своей группе, service/group совпадают с каталогом, имя файла
       совпадает с case_conflu; группа имеет index.md и ссылается на кейс.
    4. Относительные markdown-ссылки в рабочих документах ведут на существующие
       файлы (исходники confluence/real_repo_dump и legacy не проверяются).
    5. Номера D-серии в docs/decisions не дублируются.
    6. Если рядом есть репозиторий hydro-backend-tests — ID кейсов в его коде
       существуют в каталоге; печатается покрытие каталога тестами.

Запуск (из корня группы sdku_tests или из docs):
    python docs/scripts/validate_docs.py

Только стандартная библиотека. Код возврата 1 — найдены ошибки.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path
from urllib.parse import unquote

DOCS_ROOT = Path(__file__).resolve().parent.parent
SPECS_DIR = DOCS_ROOT / "specs"
KNOWLEDGE_DIR = SPECS_DIR / "knowledge"
CASES_DIR = SPECS_DIR / "cases"
DECISIONS_DIR = DOCS_ROOT / "decisions"
TZ_ROOT = DOCS_ROOT / "system_analitics"
TZ_INDEX = TZ_ROOT / "INDEX.md"
META_DIR = DOCS_ROOT / "meta"

# Каталоги, которые не проверяем на ссылки: первоисточники и legacy.
SKIP_LINK_DIRS = (
    "confluence",
    "real_repo_dump",
    ".clinerules",
    "skills",
    ".specify",
    "пример реализации других тестов в пайпах",
    "файлы пайпов бэка из разных репозиториев проекта evoscada",
)
SKIP_LINK_PARTS = (".git", ".idea", ".pytest_cache")

ALLOWED_STATUSES = {"verified", "needs-review", "placeholder", "cancelled"}
KB_KEYS = (
    "id",
    "title",
    "service",
    "group",
    "source",
    "requires",
    "related",
    "status",
)
CASE_KEYS = (
    "case_conflu",
    "title",
    "service",
    "group",
    "source",
    "requires",
    "related",
    "status",
)
CASE_ID_RE = re.compile(r"^HY-(CALC|HIST|SYS)-\d{3}$")
KB_ID_RE = re.compile(r"^KB-[A-Z0-9]+(?:-[A-Z0-9]+)*$")
CASE_ID_ANYWHERE_RE = re.compile(r"HY-(?:CALC|HIST|SYS)-\d{3}")
D_DEFINITION_RE = re.compile(r"^\|\s*D(\d+)\s*\|")
TZ_ID_RE = re.compile(r"^TZ-CALC-(?:ALG|API|INT)-\d{3}$")
G_ID_RE = re.compile(r"\bG\d+\b")


class Report:
    """Копит ошибки и предупреждения, печатает итог."""

    def __init__(self) -> None:
        """Создаёт пустой отчёт."""
        self.errors: list[str] = []
        self.warnings: list[str] = []
        self.info: list[str] = []

    def error(self, message: str) -> None:
        """Добавляет ошибку."""
        self.errors.append(message)

    def warn(self, message: str) -> None:
        """Добавляет предупреждение."""
        self.warnings.append(message)

    def add_info(self, message: str) -> None:
        """Добавляет информационную строку."""
        self.info.append(message)


def parse_front_matter(text: str) -> tuple[dict | None, str]:
    """Разбирает простой YAML front-matter; возвращает словарь и тело документа."""
    if not text.startswith("---"):
        return None, text
    match = re.match(r"^---\r?\n(.*?)\r?\n---[ \t]*(?:\r?\n|$)", text, re.S)
    if not match:
        return {}, text
    data: dict[str, object] = {}
    for line in match.group(1).splitlines():
        if not line.strip() or line.startswith((" ", "\t", "#")):
            continue
        if ":" not in line:
            continue
        key, value = line.split(":", 1)
        key = key.strip()
        value = value.strip()
        if value.startswith("[") and value.endswith("]"):
            inner = value[1:-1].strip()
            items = [item.strip().strip("\"'") for item in inner.split(",") if item.strip()]
            data[key] = items
        else:
            data[key] = value.strip("\"'")
    return data, text[match.end() :]


def strip_code(text: str) -> list[tuple[int, str]]:
    """Убирает блоки кода; возвращает строки (номер, текст) без inline-кода."""
    result: list[tuple[int, str]] = []
    in_fence = False
    for number, line in enumerate(text.splitlines(), start=1):
        stripped = line.strip()
        if stripped.startswith("```") or stripped.startswith("~~~"):
            in_fence = not in_fence
            continue
        if in_fence:
            continue
        result.append((number, re.sub(r"`[^`]*`", "", line)))
    return result


def iter_entities(report: Report):
    """Возвращает списки (файл, front-matter, вид) для KB- и кейс-фрагментов."""
    entities: list[tuple[Path, dict, str]] = []
    entity_files = sorted(
        [p for p in KNOWLEDGE_DIR.rglob("*.md")] + [p for p in CASES_DIR.rglob("*.md")]
    )
    for path in entity_files:
        text = path.read_text(encoding="utf-8")
        fm, _ = parse_front_matter(text)
        rel = path.relative_to(DOCS_ROOT)
        if path.name == "index.md":
            if fm is not None:
                report.error(f"{rel}: у index.md неожиданный front-matter")
            continue
        if fm is None:
            report.error(f"{rel}: нет front-matter")
            continue
        if "case_conflu" in fm:
            kind = "case"
        elif "id" in fm:
            kind = "kb"
        else:
            report.error(f"{rel}: front-matter без id/case_conflu")
            continue
        entities.append((path, fm, kind))
        if kind == "case":
            for key in CASE_KEYS:
                if key not in fm:
                    report.error(f"{rel}: нет обязательного поля {key}")
        else:
            for key in KB_KEYS:
                if key not in fm:
                    report.error(f"{rel}: нет обязательного поля {key}")
        status = str(fm.get("status", ""))
        if status not in ALLOWED_STATUSES:
            report.error(f"{rel}: недопустимый статус {status!r}")
    return entities


def validate_entities(report: Report, entities) -> tuple[dict[str, Path], dict[str, dict]]:
    """Проверяет ID, ссылки, имена и принадлежность к группам."""
    all_ids: dict[str, Path] = {}
    cases_by_id: dict[str, dict] = {}
    for path, fm, kind in entities:
        rel = path.relative_to(DOCS_ROOT)
        entity_id = str(fm.get("case_conflu") if kind == "case" else fm.get("id"))
        pattern = CASE_ID_RE if kind == "case" else KB_ID_RE
        if not pattern.match(entity_id):
            report.error(f"{rel}: недопустимый ID {entity_id!r}")
        if entity_id in all_ids:
            report.error(f"{rel}: дублирующийся ID {entity_id} (уже в {all_ids[entity_id].relative_to(DOCS_ROOT)})")
        else:
            all_ids[entity_id] = path
        if kind == "case":
            cases_by_id[entity_id] = {"path": path, "fm": fm}
            if path.stem != entity_id:
                report.error(f"{rel}: имя файла не совпадает с {entity_id}")
            parts = path.relative_to(CASES_DIR).parts
            if len(parts) != 3:
                report.error(f"{rel}: кейс вне схемы cases/<service>/<группа>/")
            else:
                service_dir, group_dir, _ = parts
                if str(fm.get("service")) != service_dir:
                    report.error(f"{rel}: service={fm.get('service')!r}, каталог {service_dir!r}")
                if str(fm.get("group")) != group_dir:
                    report.error(f"{rel}: group={fm.get('group')!r}, каталог {group_dir!r}")
                index = path.parent / "index.md"
                if not index.is_file():
                    report.error(f"{path.parent.relative_to(DOCS_ROOT)}: нет index.md")
                elif path.name not in index.read_text(encoding="utf-8"):
                    report.error(f"{index.relative_to(DOCS_ROOT)}: нет ссылки на кейс {path.name}")
    return all_ids, cases_by_id


def validate_references(report: Report, entities, all_ids: dict[str, Path]) -> None:
    """Проверяет requires/related после сбора всех сущностей."""
    for path, fm, _kind in entities:
        rel = path.relative_to(DOCS_ROOT)
        for field in ("requires", "related"):
            refs = fm.get(field, [])
            if not isinstance(refs, list):
                continue
            for ref in refs:
                if ref not in all_ids:
                    report.error(f"{rel}: {field} ссылается на несуществующий ID {ref}")


def validate_links(report: Report) -> int:
    """Проверяет относительные markdown-ссылки; возвращает число проверенных ссылок."""
    checked = 0
    link_re = re.compile(r"!?\[[^\]]*\]\(([^)]+)\)")
    for path in sorted(DOCS_ROOT.rglob("*.md")):
        rel = path.relative_to(DOCS_ROOT)
        if any(part in SKIP_LINK_PARTS for part in rel.parts):
            continue
        if rel.parts and rel.parts[0] in SKIP_LINK_DIRS:
            continue
        lines = strip_code(path.read_text(encoding="utf-8"))
        for number, line in lines:
            for match in link_re.finditer(line):
                raw = match.group(1).strip()
                if raw.startswith("<") and ">" in raw:
                    target = raw[1 : raw.index(">")]
                else:
                    target = raw.split()[0] if raw.split() else ""
                if not target or target.startswith(("#", "http:", "https:", "mailto:", "tel:", "data:")):
                    continue
                if any(sym in target for sym in ("*", "{", "}")):
                    continue
                clean = unquote(target.split("#", 1)[0].split("?", 1)[0])
                if not clean:
                    continue
                checked += 1
                if clean.startswith("/"):
                    resolved = DOCS_ROOT / clean.lstrip("/")
                else:
                    resolved = (path.parent / clean).resolve()
                if not resolved.exists():
                    report.error(f"{rel}:{number}: битая ссылка {target}")
    return checked


def validate_decisions(report: Report) -> int:
    """Проверяет уникальность номеров D-серии в журнале решений."""
    seen: dict[int, Path] = {}
    for path in sorted(DECISIONS_DIR.glob("*.md")):
        if path.name == "AGENTS.md":
            continue
        for line in path.read_text(encoding="utf-8").splitlines():
            match = D_DEFINITION_RE.match(line)
            if not match:
                continue
            number = int(match.group(1))
            if number in seen:
                report.error(f"D{number} определён дважды: {seen[number].name} и {path.name}")
            else:
                seen[number] = path
    if seen:
        report.add_info(f"решений D: {len(seen)}, последний D{max(seen)}")
    return len(seen)


def validate_system_analitics(report: Report) -> None:
    """Проверяет индекс ТЗ: покрытие страниц, уникальность TZ-ID и ссылки на G##."""
    if not TZ_INDEX.is_file():
        report.error("system_analitics/INDEX.md: нет индекса ТЗ")
        return
    text = TZ_INDEX.read_text(encoding="utf-8")
    decoded_text = unquote(text)
    tz_ids: set[str] = set()
    for line in text.splitlines():
        if not line.startswith("| TZ-"):
            continue
        first_cell = line.strip().strip("|").split("|", 1)[0].strip()
        if first_cell == "TZ-ID":
            continue
        if not TZ_ID_RE.match(first_cell):
            report.error(f"system_analitics/INDEX.md: недопустимый TZ-ID {first_cell!r}")
            continue
        if first_cell in tz_ids:
            report.error(f"system_analitics/INDEX.md: дублирующийся TZ-ID {first_cell}")
        tz_ids.add(first_cell)
    pages = 0
    for path in sorted(TZ_ROOT.rglob("*.md")):
        rel = path.relative_to(TZ_ROOT)
        if rel.as_posix() == "INDEX.md":
            continue
        pages += 1
        if rel.as_posix() not in decoded_text:
            report.error(f"system_analitics/{rel}: страница ТЗ не покрыта INDEX.md")
    if pages != len(tz_ids):
        report.error(
            f"system_analitics/INDEX.md: страниц ТЗ {pages}, а строк с TZ-ID {len(tz_ids)}"
        )
    registry = META_DIR / "discrepancy-registry.md"
    if not registry.is_file():
        report.error("meta/discrepancy-registry.md: нет реестра расхождений")
    else:
        registry_text = registry.read_text(encoding="utf-8")
        for g_id in sorted(set(G_ID_RE.findall(text))):
            if g_id not in registry_text:
                report.error(f"system_analitics/INDEX.md: {g_id} нет в реестре расхождений")
    report.add_info(f"ТЗ: страниц {pages}, TZ-ID {len(tz_ids)}")


def validate_code_cases(report: Report, cases_by_id: dict[str, dict]) -> None:
    """Если рядом есть hydro-backend-tests — сверяет ID кейсов в коде с каталогом."""
    hydro_dir = DOCS_ROOT.parent / "hydro-backend-tests"
    if not hydro_dir.is_dir():
        report.add_info("hydro-backend-tests рядом нет — проверка ID в коде пропущена")
        return
    used: set[str] = set()
    for path in sorted(hydro_dir.rglob("*.py")):
        if any(part in path.parts for part in (".git", "__pycache__", ".pytest_cache")):
            continue
        found = set(CASE_ID_ANYWHERE_RE.findall(path.read_text(encoding="utf-8")))
        used |= found
        for case_id in sorted(found):
            if case_id not in cases_by_id:
                report.error(f"{path.relative_to(DOCS_ROOT.parent)}: код ссылается на отсутствующий кейс {case_id}")
    covered = len(used & set(cases_by_id))
    report.add_info(f"кейсов в коде: {covered} из {len(cases_by_id)}")


def main() -> int:
    """Точка входа: запускает проверки и печатает отчёт."""
    report = Report()
    entities = iter_entities(report)
    all_ids, cases_by_id = validate_entities(report, entities)
    validate_references(report, entities, all_ids)
    links = validate_links(report)
    validate_decisions(report)
    validate_system_analitics(report)
    validate_code_cases(report, cases_by_id)

    kb_count = sum(1 for _p, _fm, kind in entities if kind == "kb")
    case_count = sum(1 for _p, _fm, kind in entities if kind == "case")
    report.add_info(f"KB-фрагментов: {kb_count}, кейсов: {case_count}, ссылок проверено: {links}")

    for line in report.info:
        print(f"INFO  {line}")
    for line in report.warnings:
        print(f"WARN  {line}")
    for line in report.errors:
        print(f"ERROR {line}")
    if report.errors:
        print(f"[validate_docs] ошибок: {len(report.errors)}")
        return 1
    print("[validate_docs] ошибок нет")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
