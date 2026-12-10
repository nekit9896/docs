---
case_conflu: HY-CALC-080
title: "KIP_ROSCHEDULE: плановая плотность"
service: hydro-calculation
group: pressure-alarms
source: confluence/test-plan-hydro-calculation.md#HY-CALC-080
requires: [KB-CALC-ALGO-LU-DATA-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-063, HY-CALC-067, HY-CALC-051]
status: verified
---

# HY-CALC-080 — KIP_ROSCHEDULE: плановая плотность

**Требование:** R-HYDR-009
**Описание:** В контексте плана перекачки система рассчитывает плановую плотность
для каждого KIP. `KIP_ROSCHEDULE` используется для прогноза напора в плановом
режиме.

**Предусловие:**

- `LU1_TI.ARMTPumpPlan` содержит JSON плана с плотностью
- Текущий режим: «Нормальный», `RoSchedule = 850`
- `KIP1_ROSCHEDULE` — пуст или устаревшее

**Действия:**

1. `WAIT(60c)` — скан планера
2. `hmi.get("MT1.LU1.SGLU1.KIP1.TI.RoSchedule")`
3. Сменить режим на «Ночной» (где `RoSchedule = 860`)
4. `WAIT(60c)`
5. `hmi.get("MT1.LU1.SGLU1.KIP1.TI.RoSchedule")`

**Ожидаемый результат:**

- Шаг 2: `KIP1_ROSCHEDULE = 850` кг/м³
- Шаг 5: `KIP1_ROSCHEDULE = 860` кг/м³

**Действия (плановые дельты PressScheduleDelta/HeadScheduleDelta):**

6. Задать план: `KIP1_PRESSSCHEDULE = 5.0`, `KIP1_HEADSCHEDULE = 663.2`
7. `WAIT(event)` — KipHeadDeltaPressAlg
8. `hmi.get("MT1.LU1.SGLU1.KIP1.TI.PressScheduleDelta")`
9. `hmi.get("MT1.LU1.SGLU1.KIP1.TI.HeadScheduleDelta")`
10. `hmi.set("MT1.LU1.SGLU1.KIP1.TI.Press", 5.3)` — отклонение от плана
11. `WAIT(event)`
12. Повторить `hmi.get(...ScheduleDelta)`
13. Очистить план (`KIP1_PRESSSCHEDULE` невалиден) → `WAIT(event)` → проверить дельты

**Ожидаемый результат (плановые дельты):**

- Шаг 8: `KIP1_PRESSSCHEDULEDELTA = Press − PressSchedule` (по коду
  `KipHeadDeltaPressAlg`:91: `curValue − schedule`)
- Шаг 9: `KIP1_HEADSCHEDULEDELTA = Head − HeadSchedule` (код:65)
- Шаг 12: дельты пересчитаны (0.3 для Press при 5.3 − 5.0)
- Шаг 13: при невалидном плане — `NaN, invalid=true` (код:67, 93)

> Расширение 2026-12-08 (покрытие): `PressScheduleDelta`/`HeadScheduleDelta`
> (пишет `KipHeadDeltaPressAlg`) не проверялись исходным сценарием.

**Действия (обработчик 7 KipHeadAlg: HeadDeltaSchedule*):**

14. Задать плановые дельты: `KIP1_PRESSDELTASCHEDULEMAX = 0.2`,
    `KIP1_PRESSDELTASCHEDULEMIN = -0.1`, `KIP1_PRESSDELTASCHEDULERANGEMAX = 0.3`,
    `KIP1_PRESSDELTASCHEDULERANGEMIN = -0.2`
15. `WAIT(event)` — KipHeadAlg (обработчик 7)
16. Проверить `KIP1_HEADDELTASCHEDULEMAX/MIN`, `KIP1_HEADDELTASCHEDULERANGEMAX/MIN`

**Ожидаемый результат (обработчик 7):**

- `KIP1_HEADDELTASCHEDULE* = (dP / Ro) × 101970` при `height = 0`
  (код `KipHeadAlg.calcHeadDeltaRangeSchedule`); плотность — с fallback
  `RoSchedule → Ro → MIN_DENSITY=500` (код `getKipScheduleDensityWithFallback`)

> Расширение 2026-12-08 (покрытие): обработчик 7 (`HeadDeltaSchedule*`) —
> единственный из 7 обработчиков `KipHeadAlg`, не покрытый ни одним кейсом;
> найден при разборе алгоритма целиком.

**Teardown:** `RESET()`