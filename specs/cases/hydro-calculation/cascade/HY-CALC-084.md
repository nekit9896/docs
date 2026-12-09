---
case_conflu: HY-CALC-084
title: "Каскад: Control=1, все KIP отключены"
service: hydro-calculation
group: cascade
source: confluence/test-plan-hydro-calculation.md#HY-CALC-084
requires: [KB-CALC-ALGO-LU-IND-001, KB-CALC-STATE-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-035, HY-CALC-037, HY-CALC-083]
status: needs-review
---

# HY-CALC-084 — Каскад: Control=1, все KIP отключены

**Требование:** R-HYDR-038, R-HYDR-028
**Описание:** При Control=1 все датчики отключены. `CounterKIP = 0` →
`AlmKIPAllLink = true`. Алармы давления не генерируются (все Disable=true). Нет
противоречия: аларм связи есть, алармов давления нет.

**Предусловие:**

- `LU1_CONTROL = 1` (на контроле)
- `KIP1_PRESSSTATION = 5.0`, `KIP1_PRESSRANGEMAX = 5.2` (зафиксированы)
- `KIP1_PRESS = 5.5` (высоко, но датчик отключён)
- Все 5 KIP: `Disable = true`

**Действия:**

1. `hmi.set("MT1.LU1.SGLU1.KIP1.State.Disable", true)` (и все остальные)
2. `WAIT(2c)`
3. `hmi.get("MT1.LU1.State.CounterKIP")`
4. `hmi.get("MT1.LU1.Alm.AlmKIPAllLink")`
5. `hmi.get("MT1.LU1.State.IndicatorLink")`
6. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmDevRangeMax")`
7. `hmi.get("MT1.LU1.Alm.AlmPressDev")`
8. `hmi.get("MT1.LU1.State.IndicatorControl")`

**Ожидаемый результат:**

- Шаг 3: `LU1_COUNTERKIP = 5` — ⚠️ **по коду** (G57): `LuCounterKipAlg` считает датчики по **валидности `KIP_PRESS`**, `Disable` не учитывается (при валидном Press, как в предусловии, все 5 KIP учтены). В тест-плане ожидается `0` — расхождение с кодом
- Шаг 4: `LU1_ALMKIPALLLINK = false` (CounterKIP=5 > 0; в тест-плане — `true` — расхождение с кодом)
- Шаг 5: `LU1_INDICATORLINK = 0` (норма; в тест-плане — 2 — расхождение с кодом)
- Шаг 6: `KIP1_ALMDEVMAXRANGE = false` (Disable=true, не участвует)
- Шаг 7: `LU1_ALMPRESSDEV = false` (нет активных отклонений)
- Шаг 8: `LU1_INDICATORCONTROL = 1` (Norm — Control=1, отклонений нет) или `0` (по реализации LuIndicatorControlAlg: при Control=1 без алармов — `Norm` = 1)

> ⚠️ (ревью G57): сценарий тест-плана противоречит коду: «потеря связи» моделируется **невалидностью `KIP_PRESS`** (как в HY-CALC-035), а не `Disable`. При `Disable=true` с валидным давлением `CounterKIP` остаётся 5, алармы связи не срабатывают (алармы давления действительно не генерируются). Решение владельца: (1) переписать шаги под `invalid=true` для всех KIP (тогда ожидания тест-плана верны), либо (2) изменить `LuCounterKipAlg` (учитывать Disable/Visible).

**Критерий:** Нет противоречия — аларм связи (IndicatorLink=2) сосуществует с
отсутствием алармов давления. Диспетчер видит: «нет связи, но и нет аварийного
давления».

**Teardown:** `RESET()`