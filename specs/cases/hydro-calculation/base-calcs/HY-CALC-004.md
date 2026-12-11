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
> **Пилот реальных тегов** (2026-12-08, обновлён): роли тест-плана → реальные объекты tags_configuration. Формат тега = <проект>:<объект>.<атрибут>: проект TNSVHYDRO (из projects.csv), KIP1 = PRNK_LU_555_ZDV_75-Pin («557,31 км; до задвижки №75», тип KIP по objects.csv), LU1 = UY_MN__LU_PY (ТУ Приводино-Ярославль). KIP — прямой ребёнок LU (без SGLU в пути). ⚠️ Предыдущий кандидат PRNK_LU_537_ZDV_74-Pin в ручных тестах невалиден — в конфигурации различий с 555 нет (оба active + OPC-UA): валидность живёт в данных, не в конфигурации. Словарь — docs/tags_configuration/GLOSSARY.md.


**Требование:** R-HYDR-001
**Описание:** Давление от СДКУ помечено `invalid = true`. Невалидные данные не
должны порождать расчётные значения — это может привести к ложным алармам.
Расчётный движок обязан пометить результат `invalid = true`.

**Обоснование:** Проверяем, что цепочка invalid распространяется:
Press.invalid → Head.invalid. Без валидного напора невозможны проверки несущей
и самотеков.

**Предусловие:**

- `ZDV75_PIN_HEIGHT = 63.5 м`, `ZDV75_PIN_RO = 850`, `ZDV75_PIN_MANUAL = false`
- До теста — штатная работа: `ZDV75_PIN_HEAD = 663.2 м`, `invalid = false`

**Действия:**

1. `hmi.set("TNSVHYDRO:PRNK_LU_555_ZDV_75-Pin.TI.Press", 5.0, invalid=true)` — записать невалидное давление
2. `WAIT(event)`
3. `hmi.get("TNSVHYDRO:PRNK_LU_555_ZDV_75-Pin.TI.Head")`

**Ожидаемый результат:**

- `ZDV75_PIN_HEAD.invalid = true` (или тег отсутствует)
- Числовое значение `ZDV75_PIN_HEAD` не имеет значения (не используется)
- Алармы по невалидным данным не генерируются

**Teardown:** `RESET()`