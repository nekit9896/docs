---
case_conflu: HY-CALC-041
title: "Аларм достоверности: отключён, но данные валидны"
service: hydro-calculation
group: gravity-reliability
source: confluence/test-plan-hydro-calculation.md#HY-CALC-041
requires: [KB-CALC-ALGO-KIP-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-006, HY-CALC-018, HY-CALC-040]
status: needs-review
---

# HY-CALC-041 — Аларм достоверности: отключён, но данные валидны

**Требование:** R-HYDR-043
**Описание:** Датчик отключён (`Disable = true`), но данные всё ещё приходят и
помечены валидными (`invalid = false`). Противоречие — ошибка конфигурации или
оператор забыл остановить поток. `AlmFailOn = true`.

**Предусловие:**

- `KIP1_DISABLE = true` (отключён)
- `KIP1_PRESS = 5.0` (приходит, валидный)
- `KIP1_ALMFAILON = false`

**Действия:**

1. `hmi.set("MT1.LU1.SGLU1.KIP1.State.Disable", true)` — отключить
2. `WAIT(event)` — KipAlarmsAlg
3. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmFailOff")`
4. `hmi.set("MT1.LU1.SGLU1.KIP1.State.Disable", false)` — восстановить
5. `WAIT(event)`
6. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmFailOff")`

**Ожидаемый результат:**

- Шаг 3: `KIP1_ALMFAILON = false` — ⚠️ **по коду** (G53): `KipAlarmsAlg` (HYDRO-368) выставляет `.Alm.AlmFailOff` только по невалидности `KIP_PRESS` и **не зависит от Disable**; при валидном давлении (как в предусловии) — всегда `false`. Ожидание тест-плана `true` («противоречие: отключён, но данные валидны») кодом **не поддерждается**
- Шаг 6: `KIP1_ALMFAILON = false`

> ⚠️ (ревью G53): сценарий проверяет поведение, отсутствующее в коде hydro-calculation. Решение владельца: (1) переписать кейс под фактический `AlmFailOff` (как в HY-CALC-040), либо (2) зафиксировать требование на доработку `KipAlarmsAlg` (правило «Disable=true AND invalid=false → аларм»).

**Teardown:** `RESET()`