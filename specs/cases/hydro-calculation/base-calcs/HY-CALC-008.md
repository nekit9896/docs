---
case_conflu: HY-CALC-008
title: "Режим контроля перехода (TransitionControlOn)"
service: hydro-calculation
group: base-calcs
source: confluence/test-plan-hydro-calculation.md#HY-CALC-008
requires: [KB-CALC-ALGO-LU-CTRL-001, KB-CALC-STATE-001, KB-CALC-TESTSTAND-001]
related: [HY-CALC-005, HY-CALC-013, HY-CALC-030]
status: verified
---

# HY-CALC-008 — Режим контроля перехода (TransitionControlOn)

> `verified` (2026-12-08): триггер Control=2 разобран по коду `LuControlSetAlg`
> (допущение №9 снято: тег `LU_TRANSITIONCONTROLON` существует, логика ясна).
> Арифметика источника исправлена (G50): при P=7.0 напор 903.3 м, а не 793.3.

**Требование:** R-HYDR-024
**Описание:** После остановки и перезапуска перекачки давления не стабилизируются
сразу. Режим перехода (Control=2) фиксирует новую точку отсчёта, но подавляет
большинство алармов. **Критическая особенность:** `AlmDevHeadCarrier` НЕ
подавляется даже при Control=2 — это последний рубеж защиты.

**Триггер Control=2 (по коду `LuControlSetAlg`):**

- Команда `TU.TransitionControlOn = true` — одноразовая: после обработки
  сбрасывается в `false` автоматически.
- Ставит `Control = 2` из любого состояния, кроме текущего `Control = 2`.
- Из `Control = 0` (наш случай) — с фиксацией базовых значений:
  `KIP.PressStation`, `UR.QVmomStation`, `SGLU.ControlOn`.
- Из `Control = 1` → `Control = 2` — только смена статуса, базовые НЕ
  перезаписываются (бизнес-логика пропущена, HYDRO-520).
- Повторная команда при `Control = 2` — игнорируется.

**Что происходит при TransitionControlOn (из Control=0):**

| Параметр | Значение |
|---|---|
| `LU1_CONTROL` | 2 |
| `LU1_INDICATORCONTROL` | 5 (TransitionOn) |
| `KIP1_PRESSSTATION` | Зафиксировано (текущее давление) |
| `UR1_QVMOMSTATION` | Зафиксировано |
| Алармы давления (AlmDevMax/MinRange) | **НЕ генерируются** |
| Алармы расхода (AlmQVmomRange) | **НЕ генерируются** |
| Аларм дебаланса (AlmDevQmom) | **НЕ генерируется** |
| Аларм скорости (AlmRateLimitPress) | **НЕ генерируется** |
| `LU1_ALMDEVHEADCARRIER` | **Генерируется** (не подавляется) |

**Предусловие:**

- `LU1_CONTROL = 0`
- Конфигурация ТУ загружена, давления нестабильны (переходный процесс)
- `KIP1_PRESS = 5.0`, `KIP1_RO = 850`, `KIP1_HEIGHT = 63.5`
- `LU1_CARRIERHEADDEF[km_75] = 793.6 м` (несущая для данного км)
- `KIP1_HEAD = 663.2 м` (ниже несущей — штатно)

**Действия:**

1. `hmi.set("MT1.LU1.TU.TransitionControlOn", true)`
2. `WAIT(event)`
3. Проверить `LU1_CONTROL`, `LU1_INDICATORCONTROL`
4. Проверить `LU1_ALMDEVHEADCARRIER` — **ниже несущей: false** (Head = 663.2 м < 793.6 м)
5. `hmi.set("MT1.LU1.SGLU1.KIP1.TI.Press", 7.0)` — повысить давление (⚠️ по формуле это **выше** несущей: Head = 903.3 м > 793.6 м)
6. `WAIT(event)`
7. Проверить: `KIP1_ALMDEVMAXRANGE` — должен быть false (подавлен)
8. Проверить: `LU1_ALMDEVHEADCARRIER` — должен быть **true** (Head = 903.3 м > несущей 793.6 м; аларм не подавляется)

**Ожидаемый результат:**

1. `LU1_CONTROL = 2`
2. `LU1_INDICATORCONTROL = 5`
3. `KIP1_PRESSSTATION`, `UR1_QVMOMSTATION` зафиксированы
4. Шаг 4: `LU1_ALMDEVHEADCARRIER = false` — напор ниже несущей (663.2 < 793.6), аларма нет
5. При Press = 7.0 (выше базового, вне диапазона): `KIP1_ALMDEVMAXRANGE = false` (подавлен)
6. Шаг 8: `LU1_ALMDEVHEADCARRIER = true` (напор = (7.0/850)×101970 + 63.5 = **903.3 м** > несущей 793.6 м) — аларм несущей **генерируется** даже при Control=2 (ключевая проверка сценария)
7. Алармы дебаланса, скорости — не генерируются

**Дополнительные проверки (переходы из Control=2, по коду):**

| # | Действие | Ожидаемое |
|---|---|---|
| A | `hmi.set("MT1.LU1.TU.SetControlOff", true)` при Control=2 | `LU1_CONTROL = 0`. Базовые значения → invalid |
| B | `hmi.set("MT1.LU1.TU.SetControlOn", true)` при Control=2 | `LU1_CONTROL = 1`; базовые **перезаписываются** текущими значениями (ветка «иначе» `updateStationTagsAndSwitchState`: переход 2→1 не входит в исключение HYDRO-520) |
| C | `hmi.set("MT1.LU1.TU.TransitionControlOn", true)` повторно при Control=2 | Игнор: `LU1_CONTROL` остаётся 2, команда сбрасывается в false (lastControl == toState) |

**Teardown:** `RESET()`