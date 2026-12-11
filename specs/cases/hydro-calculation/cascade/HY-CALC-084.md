---
case_conflu: HY-CALC-084
title: "Каскад: Control=1, все KIP без связи (invalid)"
service: hydro-calculation
group: cascade
source: confluence/test-plan-hydro-calculation.md#HY-CALC-084
requires: [KB-CALC-ALGO-LU-IND-001, KB-CALC-STATE-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-035, HY-CALC-037, HY-CALC-083]
status: verified
---

# HY-CALC-084 — Каскад: Control=1, все KIP без связи (invalid)

> `verified` (2026-12-08): шаги переписаны под фактическое поведение
> (G57): «потеря связи» моделируется `invalid=true` у всех KIP (как в
> HY-CALC-035), а не `Disable` — `LuCounterKipAlg` считает датчики по
> валидности `KIP_PRESS`, на `Disable` не реагирует. `Disable=true`
> сохранён для проверки отсутствия алармов давления. Ожидания тест-плана
> при `invalid=true` верны.

**Требование:** R-HYDR-038, R-HYDR-028
**Описание:** При Control=1 все датчики потеряны (невалидные данные).
`CounterKIP = 0` → `AlmKIPAllLink = true`, `IndicatorLink = 2`. Алармы
давления при этом не генерируются (датчики отключены `Disable=true`).
Нет противоречия: аларм связи есть, алармов давления нет.

**Предусловие:**

- `LU1_CONTROL = 1` (на контроле)
- `KIP1_PRESSSTATION = 5.0`, `KIP1_PRESSRANGEMAX = 5.2` (зафиксированы)
- Все 5 KIP: давление приходит с `invalid=true` (нет связи) и `Disable = true`
  (отключены — для проверки отсутствия алармов давления)

**Действия:**

1. `hmi.set("MT1.LU1.SGLU1.KIP1.TI.Press", 5.5, invalid=true)` (и все остальные KIP) — потеря связи
2. `hmi.set("MT1.LU1.SGLU1.KIP1.State.Disable", true)` (и все остальные) — отключить для алармов давления
3. `WAIT(2c)`
4. `hmi.get("MT1.LU1.State.CounterKIP")`
5. `hmi.get("MT1.LU1.Alm.AlmKIPAllLink")`
6. `hmi.get("MT1.LU1.State.IndicatorLink")`
7. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmDevRangeMax")`
8. `hmi.get("MT1.LU1.Alm.AlmPressDev")`
9. `hmi.get("MT1.LU1.State.IndicatorControl")`

**Ожидаемый результат:**

- Шаг 4: `LU1_COUNTERKIP = 0` (все 5 KIP невалидны — `LuCounterKipAlg`
  считает по валидности `KIP_PRESS`)
- Шаг 5: `LU1_ALMKIPALLLINK = true` (CounterKIP=0 — нет датчиков на связи)
- Шаг 6: `LU1_INDICATORLINK = 2` (потеря связи со всеми датчиками)
- Шаг 7: `KIP1_ALMDEVRANGEMAX = false` (Disable=true + невалидные данные —
  аларм давления не генерируется)
- Шаг 8: `LU1_ALMPRESSDEV = false` (нет активных отклонений)
- Шаг 9: `LU1_INDICATORCONTROL = 1` (Norm: Control=1, алармов давления нет;
  `AlmKIPAllLink` на IndicatorControl не влияет — по `LuIndicatorControlAlg`)

**Критерий:** Нет противоречия — аларм связи (IndicatorLink=2) сосуществует с
отсутствием алармов давления. Диспетчер видит: «нет связи, но и нет аварийного
давления».

**Teardown:** `RESET()`