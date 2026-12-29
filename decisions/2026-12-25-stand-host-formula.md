# Формула хостов сервисов и имя стенда dev-03 (2026-12-25)

Статус: принято. Источник: указание и ответы владельца в grilling. Авторы:
владелец проекта и агент DeepSeek Harness (соавтор). Область:
`hydro-backend-tests`, канон `docs/harness/`. Продолжение D-серии
(последняя — D113).

## Решение

| # | Решение |
|---|---|
| D114 | **Хосты сервисов — по единой формуле `<сервис>.<STAND>.scada.local`.** В `hydro-backend-tests/constants/stand.py` удалены `STAND_HOSTS` и маппинг «стенд → хост»; `resolve_stand_host` нормализует имя стенда (`strip`, lower) и возвращает `<имя стенда>.scada.local`. `build_service_url`, `apply_stand_env` и подстановка URL по `STAND` работают для любого имени стенда; явно заданные URL-переменные по-прежнему имеют приоритет. Например, при `STAND=dev-03` URL data-manager — `https://data-manager.dev-03.scada.local`. |
| D115 | **Правильное имя стенда — `dev-03`; `dev03` удалён полностью.** Без алиасов, подсказок и отдельной валидации старых имён. Примеры и документация в `hydro-backend-tests` переведены на `dev-03`; значение переменной `STAND` в GitLab CI задаётся вне репозитория и меняется владельцем на `dev-03`. |
| D116 | **`TESTOPS_HOST` не зависит от `STAND`.** TestOps пока временно на общем стенде, позже будет отдельный сервер; `constants/testops.py`, переменная `TESTOPS_HOST` и её приоритет не менялись. D87 остаётся в силе. Заменяет словарь стендов из D88 и пример `dev03` из D86. |

## Затронутые файлы

- `hydro-backend-tests/constants/stand.py`
- `hydro-backend-tests/.env.example`
- `hydro-backend-tests/.gitlab-ci.yml`
- `hydro-backend-tests/README.md`
- `docs/harness/agents/hydro-backend-tests/AGENTS.md`
- сгенерированный `hydro-backend-tests/AGENTS.md` (через `sync_harness.py`)
- `docs/decisions/2026-12-25-stand-host-formula.md`
