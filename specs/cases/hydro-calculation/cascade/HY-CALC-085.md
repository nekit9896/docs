---
case_conflu: HY-CALC-085
title: "Каскад: SGLU_CONTROLON=false → аларм диапазона не генерируется"
service: hydro-calculation
group: cascade
source: confluence/test-plan-hydro-calculation.md#HY-CALC-085
requires: [KB-CALC-ALGO-KIP-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-073, HY-CALC-014, HY-CALC-083]
status: verified
---

# HY-CALC-085 — Каскад: SGLU_CONTROLON=false → аларм диапазона не генерируется

> `verified` (2026-12-08): переписан под фактическое поведение (G52/G54):
> 1) `KipAlmDevRangeMaxMinAlg` **тоже** требует `SGLU_CONTROLON ≠ 0` — при
> `SGLU_CONTROLON=false` аларм диапазона = `false` (посылка тест-плана «в
> отличие от KipPressRangeAlg» неверна); 2) тег `KIP_PRESSRANGEALARM`
> (`.Alm.PressRangeAlarm`) не имеет писателя в коде — не проверяется
> (неопределённое поведение помечено, задачи на разработку не ставим).

**Требование:** R-HYDR-028
**Описание:** Аларм диапазона давления `AlmDevRangeMax/Min` генерируется
только при `SGLU_CONTROLON ≠ 0` (и `Control=1`, `Disable=0`). При
`SGLU_CONTROLON=false` аларм **не генерируется**, даже если давление выше
границы. После включения `ControlOn` — генерируется.

**Предусловие:**

- `LU1_CONTROL = 1`
- `SGLU1_CONTROLON = false`
- `KIP1_DISABLE = false`
- `KIP1_PRESSSTATION = 5.0`, `KIP1_PRESSRANGEMAX = 5.2`
- `KIP1_PRESS = 5.5` (выше границы)

**Действия:**

1. `WAIT(event)`
2. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmDevRangeMax")` — при ControlOn=false
3. `hmi.set("MT1.LU1.SGLU1.State.ControlOn", true)`
4. `WAIT(event)`
5. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmDevRangeMax")` — при ControlOn=true

**Ожидаемый результат:**

- Шаг 2: `KIP1_ALMDEVRANGEMAX = false` — при `SGLU_CONTROLON=false` аларм
  не генерируется, хотя давление выше границы (5.5 > 5.2)
- Шаг 5: `KIP1_ALMDEVRANGEMAX = true` (5.5 > 5.2; Control=1, Disable=false,
  SGLU_CONTROLON=true)

**Неопределённое поведение (помечено, не проверяется):**

- Тег `.Alm.PressRangeAlarm` — в коде `hydro-calculation` писателя нет
  (G52): `KipPressRangeAlg` рассчитывает границы `.TI.PressRangeMax/Min`,
  а не аларм. Проверка поведения — после выяснения (вопрос разработке не
  ставим).

**Teardown:** `RESET()`
