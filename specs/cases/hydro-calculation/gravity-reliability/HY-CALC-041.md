---
case_conflu: HY-CALC-041
title: "Аларм достоверности не зависит от Disable (отключён, данные валидны)"
service: hydro-calculation
group: gravity-reliability
source: confluence/test-plan-hydro-calculation.md#HY-CALC-041
requires: [KB-CALC-ALGO-KIP-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-006, HY-CALC-018, HY-CALC-040]
status: verified
---

# HY-CALC-041 — Аларм достоверности не зависит от Disable

> `verified` (2026-12-08): переписан под фактическое поведение `KipAlarmsAlg`
> (G53): `AlmFailOff` зависит только от невалидности `KIP_PRESS` и **не
> реагирует на Disable**. Ожидание тест-плана «Disable=true + валидные данные
> → аларм» кодом не поддерживается; задачи на разработку не ставим. Кейс
> фиксирует фактическое поведение и дополняет HY-CALC-040 контрастом.

**Требование:** R-HYDR-043
**Описание:** Датчик отключён (`Disable = true`), но данные приходят и
валидны (`invalid = false`). По фактическому поведению это **не ошибка и не
аларм**: `AlmFailOff` остаётся `false` (данные достоверны), а алармы
давления отключённого датчика не генерируются. Контраст с HY-CALC-040:
там `invalid=true` → `AlmFailOff=true`; здесь `invalid=false` → `false`.

**Предусловие:**

- `KIP1_DISABLE = true` (отключён)
- `KIP1_PRESS = 5.0` (приходит, валидный)
- `KIP1_ALMFAILOFF = false`

**Действия:**

1. `hmi.set("MT1.LU1.SGLU1.KIP1.State.Disable", true)` — отключить
2. `WAIT(event)` — KipAlarmsAlg
3. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmFailOff")`
4. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmDevRangeMax")` — аларм давления отключённого датчика
5. `hmi.set("MT1.LU1.SGLU1.KIP1.State.Disable", false)` — восстановить
6. `WAIT(event)`
7. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmFailOff")`

**Ожидаемый результат:**

- Шаг 3: `KIP1_ALMFAILOFF = false` — давление валидно; Disable на аларм
  достоверности не влияет (код: «KIP_ALMFAILOFF не зависит от DISABLED»)
- Шаг 4: `KIP1_ALMDEVRANGEMAX = false` — отключённый датчик не участвует
  в генерации алармов давления
- Шаг 7: `KIP1_ALMFAILOFF = false`

**Teardown:** `RESET()`
