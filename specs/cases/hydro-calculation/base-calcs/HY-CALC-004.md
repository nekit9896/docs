---
case_conflu: HY-CALC-004
title: Расчётный напор: невалидное давление
service: hydro-calculation
group: base-calcs
source: confluence/test-plan-hydro-calculation.md#HY-CALC-004
requires: [KB-CALC-FORMULA-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-001, HY-CALC-040, HY-CALC-041]
status: verified
---

# HY-CALC-004 — Расчётный напор: невалидное давление
> **Пилот реальных тегов** (2026-12-08): роли тест-плана → реальные объекты
> tags_configuration: KIP1 = `UY_MN__LU_PY.PRNK_LU_537_ZDV_74-Pin` («517,265 км; на выходе НПС Приводино»),
> LU1 = `UY_MN__LU_PY` (ТУ Приводино-Ярославль). В реальной конфигурации KIP —
> прямой ребёнок LU (без SGLU в пути тега). Словарь обозначений —
> docs/tags_configuration/GLOSSARY.md.


**Требование:** R-HYDR-001
**Описание:** Давление от СДКУ помечено `invalid = true`. Невалидные данные не
должны порождать расчётные значения — это может привести к ложным алармам.
Расчётный движок обязан пометить результат `invalid = true`.

**Обоснование:** Проверяем, что цепочка invalid распространяется:
Press.invalid → Head.invalid. Без валидного напора невозможны проверки несущей
и самотеков.

**Предусловие:**

- `ZDV74_PIN_HEIGHT = 63.5 м`, `ZDV74_PIN_RO = 850`, `ZDV74_PIN_MANUAL = false`
- До теста — штатная работа: `ZDV74_PIN_HEAD = 663.2 м`, `invalid = false`

**Действия:**

1. `hmi.set("UY_MN__LU_PY.PRNK_LU_537_ZDV_74-Pin.TI.Press", 5.0, invalid=true)` — записать невалидное давление
2. `WAIT(event)`
3. `hmi.get("UY_MN__LU_PY.PRNK_LU_537_ZDV_74-Pin.TI.Head")`

**Ожидаемый результат:**

- `ZDV74_PIN_HEAD.invalid = true` (или тег отсутствует)
- Числовое значение `ZDV74_PIN_HEAD` не имеет значения (не используется)
- Алармы по невалидным данным не генерируются

**Teardown:** `RESET()`