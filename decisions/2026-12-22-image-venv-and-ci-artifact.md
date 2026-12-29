# Образ ставит зависимости в свой .venv; venv.tar.gz — только для lint/test (2026-12-22)

Статус: принято. Источник: вопрос владельца при сборке образа. Авторы:
владелец проекта и агент DeepSeek Harness (соавтор). Область:
`sdku-test-tools`. Продолжение D-серии (последняя — D100).

## Контекст

После удаления `poetry.lock` из `.gitignore` джоба `build_and_push` снова
выполняет установку пакетов. Владелец спросил, не нужно ли и для сборки образа
использовать `venv.tar.gz` из `install`. Кроме того, в `Dockerfile` при
`POETRY_VIRTUALENVS_IN_PROJECT=true` зависимости ставятся в `.venv`, а
проверка и `CMD` запускали системный `python`.

## Принятые решения

| # | Решение |
|---|---|
| D101 | **`venv.tar.gz` — артефакт только для `lint`/`test`; образ его не использует.** `build_and_push` собирает финальный образ по `Dockerfile`, и установка poetry-зависимостей внутри `docker build` — штатная часть сборки (слой кэшируется по `pyproject.toml`/`poetry.lock`; `poetry.lock` должен быть в git). В `Dockerfile` после `poetry install --only-root` добавлен `ENV PATH="/opt/sdku-test-tools/.venv/bin:${PATH}"`, чтобы проверка, `CMD` и запуск тестов в hydro использовали Python из `.venv` образа. README поясняет различие CI-артефакта и образа. |

## Затронутые файлы

- `sdku-test-tools/Dockerfile`
- `sdku-test-tools/README.md`
