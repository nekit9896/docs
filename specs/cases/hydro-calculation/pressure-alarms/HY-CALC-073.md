---
case_conflu: HY-CALC-073
title: "Расчёт границ коридора давлений (KipPressRangeAlg)"
service: hydro-calculation
group: pressure-alarms
source: confluence/test-plan-hydro-calculation.md#HY-CALC-073
requires: [KB-CALC-ALGO-KIP-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-014, HY-CALC-015, HY-CALC-085]
status: verified
---

# HY-CALC-073 — Расчёт границ коридора давлений (KipPressRangeAlg)

> `verified` (2026-12-08): переписан под фактическое поведение (G52/G54):
> `KipPressRangeAlg` (HYDRO-147) **рассчитывает границы коридора**
> `TI.PressRangeMax/Min = PressStation + PressDeltaRangeMax/Min`, а не
> комбинированный аларм — тег `KIP_PRESSRANGEALARM` (`.Alm.PressRangeAlarm`)
> писателя в коде не имеет. Посылка «в отличие от #5 требует SGLU_CONTROLON»
> неверна (#5 тоже требует). Задачи на разработку не ставим.

**Требование:** R-HYDR-028
**Описание:** `KipPressRangeAlg` пересчитывает границы коридора давлений
датчика при изменении базового давления (`PressStation`) или дельт
(`PressDeltaRangeMax/Min`). Границы используются алармами диапазона
(`KipAlmDevRangeMaxMinAlg`, HY-CALC-014–017).

**Формула (по коду `KipPressRangeAlg`):**

```
PressRangeMax = PressStation + PressDeltaRangeMax
PressRangeMin = PressStation + PressDeltaRangeMin
```

При невалидном `PressStation` или отсутствии дельты — граница становится
`NaN, invalid=true` (пересчёт при восстановлении данных).

**Предусловие:**

- `KIP1_PRESSSTATION = 5.0`
- `KIP1_PRESSDELTARANGEMAX = 0.2`, `KIP1_PRESSDELTARANGEMIN = -0.1`

**Действия:**

1. Проверить `KIP1_PRESSRANGEMAX`, `KIP1_PRESSRANGEMIN` — рассчитаны по формуле
2. `hmi.set("MT1.LU1.SGLU1.KIP1.TI.PressStation", 5.5)` — смена базового
3. `WAIT(event)`
4. Проверить `KIP1_PRESSRANGEMAX`, `KIP1_PRESSRANGEMIN` — пересчитаны
5. `hmi.set("MT1.LU1.SGLU1.KIP1.TI.Press", 5.0, invalid=true)` — невалидность данных
6. `WAIT(event)`
7. Проверить `KIP1_PRESSRANGEMAX` — invalid
8. При невалидной границе: `hmi.set("MT1.LU1.SGLU1.KIP1.TI.Press", 6.0)` — выше любой границы
9. `WAIT(event)`
10. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmDevRangeMax")`

**Ожидаемый результат:**

- Шаг 1: `KIP1_PRESSRANGEMAX = 5.2` (5.0 + 0.2), `KIP1_PRESSRANGEMIN = 4.9` (5.0 − 0.1)
- Шаг 4: `KIP1_PRESSRANGEMAX = 5.7` (5.5 + 0.2), `KIP1_PRESSRANGEMIN = 5.4` (5.5 − 0.1)
- Шаг 7: `KIP1_PRESSRANGEMAX.invalid = true` (базовое давление невалидно → NaN)
- Шаг 10: `KIP1_ALMDEVRANGEMAX = false` — при невалидной границе аларм
  диапазона не генерируется (код `KipAlmDevRangeMaxMinAlg`:126-127, 141-142:
  «PressRangeMax/Min невалидны → аларм false»), даже при высоком давлении

**Неопределённое поведение (помечено, не проверяется):**

- Тег `.Alm.PressRangeAlarm` — писателя в коде нет (G52); сценарий «комбинированного
  аларма» из тест-плана не реализован. Вопрос разработке не ставим.

**Teardown:** `RESET()`
