# Стабильность Ro, ожидания плотности и диагностика падений (2026-12-23)

Статус: принято. Источник: разбор `log_pipe4.txt`, предложения владельца,
grilling-раунд и подтверждение владельца. Авторы: владелец проекта и агент
DeepSeek Harness (соавтор). Область: `hydro-backend-tests`, канон
`docs/harness/`. Продолжение D-серии (последняя — D108).

## Контекст

- `head_delta_schedule_roschedule` падал из-за `NaN`/`invalid` в
  `RoSchedule`: backend по `getFiniteValueOrNull` берёт фактическую `Ro`, а
  helpers считали `(0.2 / nan)`.
- `head_ro_missing` падал, потому что `LuRoDistribAlg` при `DensTime=5` с
  планово перезаписывал `KIP.TI.Ro=850` во время 10-секундного ожидания.
- Проверки в Allure выходили на верхний уровень: внешний общий шаг проверок не
  был зафиксирован в каноне. Слепки до/после были только Allure-вложениями и
  не печатались в лог пайпа при падении.

## Решения

| # | Решение |
|---|---|
| D109 | **Стабилизация DensTime на hydro_calc-сессию.** Session-scoped autouse-фикстура в `integr_hydro_calc_tests/conftest.py` читает `TNSVHYDRO:UY_MN__LU_PY.TI.DensTime`, один раз поднимает его до `max(3600, D_old*2+1)` (сейчас 5 → 3600), выдерживает 6 с (прежний 5-секундный период + запас) через waiter и в teardown возвращает исходное значение. Тесты, меняющие `KIP.TI.Ro`, собственных пауз не добавляют. |
| D110 | **NaN/Inf/invalid — отсутствующее значение в ожиданиях.** `as_float` возвращает `None` для нечислового/неконечного; `snapshot_value` — `None` при `invalid`; `calc_density`/`schedule_density` повторяют fallback backend: `RoSchedule` → `Ro` → `MIN_DENSITY=500`. Конфиги и порядок проверок head-тестов не меняются; ожидания `head_delta_schedule_roschedule` становятся 23.99294 и 25.4925. |
| D111 | **Общий финальный шаг проверок — общее правило всех сценариев.** Весь блок проверок сценария выполняется в конце внутри одного Allure-шага «Проверки результатов теста»; отдельные `StepCheck` — вложенные подшаги. Правило действует для текущих и будущих сценариев; предусловные проверки фикстур остаются в setup-шагах. Зафиксировано в `scenarios/AGENTS.md`, скиллах `new-test-case` и `review`. |
| D112 | **Слепки при падении — в лог пайпа через общий logger.** Allure-вложения «Слепок до теста» и «Слепок после теста» остаются для всех тестов; при failed/error теста оба слепка дополнительно логируются через `get_logger`/`logger.info` (в логе GitLab — `Captured stdout teardown`), для прошедших не логируются. Реализация — `pytest_runtest_makereport` + teardown `case_context`; восстановление значений выполняется независимо. |

## Затронутые файлы

- `hydro-backend-tests/constants/head_calc.py`
- `hydro-backend-tests/utils/helpers/head_calc_helpers.py`
- `hydro-backend-tests/integr_hydro_calc_tests/conftest.py`
- `hydro-backend-tests/scenarios/hydro_calc/head_calc.py`
- `docs/harness/agents/hydro-backend-tests/AGENTS.md`
- `docs/harness/agents/hydro-backend-tests/scenarios/AGENTS.md`
- `docs/harness/agents/hydro-backend-tests/integr_hydro_calc_tests/AGENTS.md`
- `docs/harness/agents/hydro-backend-tests/utils/AGENTS.md`
- `docs/harness/skills/new-test-case/SKILL.md`
- `docs/harness/skills/review/SKILL.md`
- сгенерированные `AGENTS.md`/`.dsh/skills/` (через `sync_harness.py`)
