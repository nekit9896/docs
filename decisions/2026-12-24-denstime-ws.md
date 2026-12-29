# DensTime fixture — только через WS HotlinkClient (2026-12-24)

Статус: принято. Источник: падение прогона после D109 (`TLS-ошибка HTTP-запроса:
GET /v2/tag-get ... CERTIFICATE_VERIFY_FAILED`) и указание владельца, что весь
обмен с HMI в тестах идёт через WS. Авторы: владелец проекта и агент DeepSeek
Harness (соавтор). Область: `hydro-backend-tests`, канон `docs/harness/`.
Продолжение D-серии (последняя — D112).

## Решение

| # | Решение |
|---|---|
| D113 | **DensTime читаем/пишем только через `HotlinkClient` (WebSocket/WSS).** Новый session-autouse fixture `stabilize_dens_time` использует `connect → subscribe → wait_value → mark_wait_start → tag_set → wait_value` и `close` в `finally`; HTTP `HmiClient`/`HttpClient`/`requests` из неё удалены. В канон добавлено правило: HMI-обмен в тестах — через `HotlinkClient`; не добавлять HMI REST в новые фикстуры и сценарии. |

## Затронутые файлы

- `hydro-backend-tests/integr_hydro_calc_tests/conftest.py`
- `docs/harness/agents/hydro-backend-tests/AGENTS.md`
- `docs/harness/agents/hydro-backend-tests/integr_hydro_calc_tests/AGENTS.md`
- сгенерированные `AGENTS.md` (через `sync_harness.py`)
