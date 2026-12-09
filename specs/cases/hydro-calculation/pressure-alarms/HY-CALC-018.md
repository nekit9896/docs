---
case_conflu: HY-CALC-018
title: "Аларм давления не генерируется при отключённом датчике"
service: hydro-calculation
group: pressure-alarms
source: confluence/test-plan-hydro-calculation.md#HY-CALC-018
requires: [KB-CALC-ALGO-KIP-001, KB-CALC-SIDEFX-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-014, HY-CALC-017, HY-CALC-040, HY-CALC-041]
status: needs-review
---

# HY-CALC-018 — Аларм давления не генерируется при отключённом датчике

**Требование:** R-HYDR-028, R-HYDR-043
**Описание:** Отключённый датчик (`Disable = true`) не участвует в генерации
алармов давления. Дополнительно: `KipAlarmsAlg` проверяет противоречие
Disable/invalid → `AlmFailOn`.

**Два варианта AlmFailOn:**

| Disable | invalid | AlmFailOn | Пояснение |
|---|---|---|---|
| true | false | **true** | Противоречие: отключён, но получает валидные данные (ошибка конфигурации) |
| true | true | **false** | Штатно: отключён и данных нет |
| false | true | **true** | Сигнал пропал (обрыв, ошибка АЦП) |
| false | false | **false** | Штатная работа |

**Предусловие:**

- `LU1_CONTROL = 1`
- `SGLU1_CONTROLON = true`
- `KIP1_DISABLE = true` (отключён)
- `KIP1_PRESS = 5.5` (приходит, валидный — противоречие)

**Действия:**

1. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmDevRangeMax")` — проверить, что аларма давления нет
2. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmFailOff")` — проверить диагностический
3. `hmi.set("MT1.LU1.SGLU1.KIP1.State.Disable", false)` — восстановить
4. `WAIT(event)`
5. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmDevRangeMax")` — теперь должен быть (5.5 > 5.2)
6. `hmi.get("MT1.LU1.SGLU1.KIP1.Alm.AlmFailOff")`

**Ожидаемый результат:**

- Шаг 1: `KIP1_ALMDEVMAXRANGE = false` (датчик отключён, не участвует)
- Шаг 2: `KIP1_ALMFAILON = false` — ⚠️ **по коду** (G53): `KipAlarmsAlg` пишет тег `.Alm.AlmFailOff`, и только по невалидности `KIP_PRESS` (невалидно → true), **не зависит от Disable**. Ожидание тест-плана `true` («противоречие Disable/invalid») кодом не поддерждается
- Шаг 5: `KIP1_ALMDEVMAXRANGE = true` (датчик активен, 5.5 > 5.2)
- Шаг 6: `KIP1_ALMFAILON = false`

> ⚠️ (ревью G53, G51): таблица «Два варианта AlmFailOn» из тест-плана не соответствует коду — см. HY-CALC-040/041. Путь аларма диапазона — `.Alm.AlmDevRangeMax` (по коду). Требуется решение владельца: переписать сценарий под фактическое поведение или доработать `KipAlarmsAlg`.

**Teardown:** `RESET()`