---
case_conflu: HY-CALC-002
title: Расчётный напор: ручная корректировка высоты
service: hydro-calculation
group: base-calcs
source: confluence/test-plan-hydro-calculation.md#HY-CALC-002
requires: [KB-CALC-FORMULA-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-001, HY-CALC-055]
status: verified
---

# HY-CALC-002 — Расчётный напор: ручная корректировка высоты
> **Пилот реальных тегов** (2026-12-08, обновлён): роли тест-плана → реальные объекты tags_configuration. Формат тега = <проект>:<объект>.<атрибут>: проект TNSVHYDRO (из projects.csv), KIP1 = PRNK_LU_555_ZDV_75-Pin («557,31 км; до задвижки №75», тип KIP по objects.csv), LU1 = UY_MN__LU_PY (ТУ Приводино-Ярославль). KIP — прямой ребёнок LU (без SGLU в пути). ⚠️ Предыдущий кандидат PRNK_LU_537_ZDV_74-Pin в ручных тестах невалиден — в конфигурации различий с 555 нет (оба active + OPC-UA): валидность живёт в данных, не в конфигурации. Словарь — docs/tags_configuration/GLOSSARY.md.


**Требование:** R-HYDR-001
**Описание:** Оператор вручную задаёт поправку к высоте (`HeightCorrection`) —
это нужно, когда геометрическая высота датчика в конфигурации ТУ известна
неточно. В ручном режиме расчёт напора использует `HeightCorrection` вместо
интерполированной `Height`.

**Формула (режим ручной корректировки):**

```
При Manual = true:  Head = (P / ρ) × 101970 + HeightCorrection
При Manual = false: Head = (P / ρ) × 101970 + Height (из конфигурации ТУ)
```

**Обоснование:**

- Height = 63.5 м (из конфигурации ТУ, как в HY-CALC-001)
- HeightCorrection = 70.0 м — оператор знает, что датчик стоит на эстакаде, фактически выше
- Расчёт при Manual=1: `(5.0 / 850) × 101970 + 70.0 = 599.7 + 70.0 = 669.7 м`
- Расчёт при Manual=0: `(5.0 / 850) × 101970 + 63.5 = 599.7 + 63.5 = 663.2 м`

**Предусловие:**

- `ZDV75_PIN_HEIGHT = 63.5 м` (из конфигурации ТУ)
- `ZDV75_PIN_HEIGHTCORRECTION = 70.0 м` (уже задано оператором ранее)
- `ZDV75_PIN_MANUAL = false`
- `ZDV75_PIN_RO = 850`
- `ZDV75_PIN_PRESS = 5.0` МПа (стабильно)

**Действия:**

1. `hmi.set("TNSVHYDRO:PRNK_LU_555_ZDV_75-Pin.State.Manual", true)` — включить ручной режим
2. `WAIT(event)`
3. `hmi.get("TNSVHYDRO:PRNK_LU_555_ZDV_75-Pin.TI.Head")` — проверить при Manual=1
4. `hmi.set("TNSVHYDRO:PRNK_LU_555_ZDV_75-Pin.State.Manual", false)` — выключить ручной режим
5. `WAIT(event)`
6. `hmi.get("TNSVHYDRO:PRNK_LU_555_ZDV_75-Pin.TI.Head")` — проверить при Manual=0

**Ожидаемый результат:**

- При Manual=1: `ZDV75_PIN_HEAD = 669.7 м` (используется HeightCorrection = 70.0)
- При Manual=0: `ZDV75_PIN_HEAD = 663.2 м` (используется Height = 63.5 из конфигурации ТУ)

**Teardown:** `RESET()`