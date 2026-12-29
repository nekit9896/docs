# hydro-backend-tests: исправление teardown и изоляции тестов напора (2026-12-22)

Статус: принято. Источник: разбор лога первого прогона
`integration_hydro_calc` (4 failed, 6 passed, 10 errors). Авторы: владелец
проекта и агент DeepSeek Harness (соавтор). Область:
`hydro-backend-tests`. Продолжение D-серии (последняя — D104).

## Контекст

Teardown фикстуры `case_context` повторно вызывал `hotlink.subscribe(tags)`
через `take_snapshot`. Сервер не присылает снимок по уже подписанным тегам,
поэтому ожидание падало по таймауту; из-за ошибки teardown не выполнялся
откат `restore_snapshot`, и следующие тесты видели изменённые значения с
предыдущих прогонов. Это дало каскад: 4 failed и 10 errors. Дополнительно
в сообщениях о непересчёте печаталось `за None с` вместо фактического
таймаута.

## Принятые решения

| # | Решение |
|---|---|
| D105 | **Подписка — один раз в setup; снимок — без повторной подписки; откат — в `finally`.** В `case_context` явно вызывается `hotlink.subscribe(tags)` перед первым снимком; `take_snapshot` только читает последние известные значения. Teardown-снимок выполняется в `try`, `restore_snapshot(snapshot_before)` — в `finally`, чтобы откат выполнялся всегда. В сценариях фактический `timeout_s` (из конфига или `constants.timeouts.DEFAULT_WAIT_TIMEOUT_S`) используется и в ожиданиях, и в сообщениях. `HotlinkClient.subscribe` в библиотеке не менялся; повторная подписка на уже подписанные теги не предполагается. |

## Затронутые файлы

- `hydro-backend-tests/utils/helpers/head_calc_helpers.py`
- `hydro-backend-tests/integr_hydro_calc_tests/conftest.py`
- `hydro-backend-tests/scenarios/hydro_calc/head_calc.py`
