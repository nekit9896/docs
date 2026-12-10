#!/usr/bin/env python3
"""Генератор карты конфигурации тегов (tags_configuration/INDEX.md).

Читает CSV-выгрузку конфигурации тегов data-manager (разделитель `;`,
многоуровневые шапки) и выдаёт markdown-карту: модель данных, типы
объектов с атрибутами (описания — из objectTypes.csv), дерево объектов
(objects.csv), сводка attrs-файлов.

Секция «Модель данных» заполняется ВРУЧНУЮ и при регенерации переносится
из текущей версии карты. Сами CSV не изменяются.

Использование (из этой папки):
    python gen_tags_config_index.py > INDEX.md
"""

from __future__ import annotations

import csv
import re
import sys
from pathlib import Path

BASE = Path(__file__).parent
INDEX = BASE / "INDEX.md"


def read_csv(name: str) -> list[list[str]]:
    """Читает CSV с разделителем `;` построчно."""
    with (BASE / name).open(encoding="utf-8", errors="replace") as handle:
        return list(csv.reader(handle, delimiter=";"))


def parse_objects(rows: list[list[str]]) -> list[tuple[str, str, str, str]]:
    """Объекты: (parent, name, label, type). Пустые строки пропускаются."""
    result = []
    for row in rows[1:]:
        if len(row) >= 4 and row[1].strip():
            result.append((row[0].strip(), row[1].strip(), row[2].strip(), row[3].strip()))
    return result


def parse_types(rows: list[list[str]]) -> list[tuple[str, str, str, str]]:
    """Атрибуты типов: (тип, путь атрибута, тип значения, описание).

    Глубина вложенности определяется числом ведущих пустых полей:
    строка типа — без них, атрибут уровня 1 — три, уровня 2 — шесть.
    """
    result: list[tuple[str, str, str, str]] = []
    current_type = ""
    seen_type = False
    for row in rows:
        if not row or not any(cell.strip() for cell in row):
            continue
        if any(cell.strip() in ("valueAttrType", "children", "category") for cell in row):
            continue
        if not seen_type and row[0].strip() in ("name", "label"):
            continue
        depth = 0
        while depth < len(row) and not row[depth].strip():
            depth += 1
        if depth == 0:
            current_type = row[0].strip()
            seen_type = True
        elif depth in (3, 6) and current_type and seen_type:
            name = row[depth].strip()
            label = row[depth + 1].strip() if len(row) > depth + 1 else ""
            value_type = row[depth + 2].strip() if len(row) > depth + 2 else ""
            prefix = "" if depth == 3 else "  "
            result.append((current_type, prefix + "." + name, value_type, label))
    return result


def parse_attrs(name: str) -> list[tuple[str, str]]:
    """Attrs-файлы: пары (объект, параметр) — строки с заполненным object."""
    pairs = []
    for row in read_csv(name):
        if len(row) >= 2 and row[0].strip() and row[0].strip() != "object":
            pairs.append((row[0].strip(), row[1].strip()))
    return pairs


def load_manual() -> str:
    """Ручная секция «Модель данных» из текущей версии карты."""
    if not INDEX.exists():
        return ""
    text = INDEX.read_text(encoding="utf-8", errors="replace")
    match = re.search(r"(## Модель данных.*?)(?=^## )", text, re.S | re.M)
    return match.group(1).rstrip() + "\n" if match else ""


def main() -> int:
    """Точка входа: печатает карту конфигурации тегов в stdout."""
    manual = load_manual()
    objects = parse_objects(read_csv("objects.csv"))
    types = parse_types(read_csv("objectTypes.csv"))
    attrs = {name: parse_attrs(f"{name}.csv") for name in
             ("addressAttrs", "alarmHdlAttrs", "routeAttrs", "smoothAttrs",
              "generalAttrs", "responsibilityAreaAttrs")}

    print("# tags_configuration — карта конфигурации тегов (data-manager)")
    print()
    print("Навигация по CSV-выгрузке конфигурации тегов: какие объекты есть,")
    print("какие теги-параметры у них бывают (с описаниями), где искать")
    print("конкретные настройки тега. Источник — CSV в этой папке (не менять);")
    print("семантика конфигурации — KB-CALC-TAGSCFG-001.")
    print()
    print("Скелет карты генерируется: `python gen_tags_config_index.py > INDEX.md`")
    print("(секция «Модель данных» заполняется вручную и переносится при регенерации).")
    print()
    if manual:
        print(manual)
    print("## Типы объектов и атрибуты (из objectTypes.csv)")
    print()
    print("Путь атрибута — от типа; вложенные атрибуты (папки `State`/`Alm`/`TI`/`TU`)")
    print("показаны с отступом. Итоговый тег = `<объект><путь атрибута>`,")
    print("например `UU_MN__LU_UU` + `.State.Control`.")
    print()
    print("| Тип | Путь атрибута | Тип значения | Описание |")
    print("|---|---|---|---|")
    for type_name, path, value_type, label in types:
        print(f"| {type_name} | `{path}` | {value_type} | {label.replace('|', '\\|')} |")
    print()
    print("## Дерево объектов (из objects.csv)")
    print()
    print(f"Всего объектов: {len(objects)}. Формат: `имя [тип] — метка`;")
    print("иерархия — через parent (отступ = глубина).")
    print()
    by_parent: dict[str, list[tuple[str, str, str, str]]] = {}
    roots: list[tuple[str, str, str, str]] = []
    for parent, name, label, type_name in objects:
        if parent:
            by_parent.setdefault(parent, []).append((parent, name, label, type_name))
        else:
            roots.append((parent, name, label, type_name))

    def emit(entry: tuple[str, str, str, str], depth: int) -> None:
        """Печатает объект и рекурсивно его детей."""
        _, name, label, type_name = entry
        print(f"- {'  ' * depth}`{name}` [{type_name}] {label}".rstrip())
        for child in sorted(by_parent.get(name, []), key=lambda item: item[1]):
            emit(child, depth + 1)

    for entry in sorted(roots, key=lambda item: item[1]):
        emit(entry, 0)
    print()
    print("## Сводка attrs-файлов (конкретные настройки тегов)")
    print()
    print("| Файл | Что задаёт | Пар (объект, параметр) |")
    print("|---|---|---|")
    meanings = {
        "addressAttrs": "привязка к OPC-UA (`reference`, `driver`, `direction`) — источник значения",
        "alarmHdlAttrs": "обработка алармов: пороги, тексты (`text`/`wentText`), классы, важность",
        "routeAttrs": "маршрутизация в Kafka (`topic`, `descentRule`) — куда публикуется тег",
        "smoothAttrs": "сглаживание значений (`smoothType`, `valueDiff`, `timeDiff`)",
        "generalAttrs": "свойства тегов: единицы измерения (`Unit`), `order` сортировки",
        "responsibilityAreaAttrs": "зоны ответственности объектов (ТУ: `HYDRO`/`HYDRO:edit`, МН: `ALL`)",
    }
    for name, pairs in attrs.items():
        print(f"| `{name}.csv` | {meanings[name]} | {len(pairs)} |")
    print()
    print("Искать конфигурацию конкретного тега: grep имени объекта в нужном")
    print("attrs-файле (колонка `object`), параметр — в колонке `parameter`.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
