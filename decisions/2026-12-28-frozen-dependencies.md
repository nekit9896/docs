# Заморозка всех зависимостей проектов sdku-tests (2026-12-28)

Статус: принято. Источник: указание владельца и ответы в grilling. Авторы:
владелец проекта и агент DeepSeek Harness (соавтор). Область:
`sdku-test-tools`, `hydro-backend-tests`, все будущие проекты группы, канон
`docs/harness/`. Продолжение D-серии (последняя — D116).

## Контекст

Джоба `install` в `sdku-test-tools` сломалась после выхода
`pbs-installer==2026.12.15`: свободный `pip install "poetry==2.5.1"` подтянул
новый транзитив `httpx2==2.18.2`, wheel которого отсутствовал в Nexus.
Проектные зависимости уже были зафиксированы `poetry.lock`, а окружение самого
Poetry — нет.

## Решение

| # | Решение |
|---|---|
| D117 | **Заморозка зависимостей проектов.** В `pyproject.toml` диапазоны остаются, но источник истины версий — коммитируемый `poetry.lock` (точные версии + хеши). CI/Docker ставят зависимости только по нему; `poetry lock`/`poetry update` в CI и автоматически не запускаются, обновление — только вручную владельцем. |
| D118 | **Заморозка bootstrap-инструментов.** Poetry 2.5.1 и все его транзитивные зависимости фиксируются отдельным `ci/poetry-bootstrap.lock` (47 требований для Linux Python 3.12, включая `pbs-installer==2026.12.15`, `httpx2`, `httpcore2`, `truststore` и Linux-ветку `SecretStorage`). Версии взяты строго из последнего успешного `install` в Nexus, а не из локального окружения. Установка — `pip install --no-deps --requirement` из этого файла; Dockerfile использует тот же lock вместо отдельного `POETRY_VERSION`. Перед установкой зависимостей проекта — `poetry check --lock`; bootstrap-lock входит в ключ кэша. Проект ставится только из бинарных wheel: в CI-шаблоне и Dockerfile задано `poetry config installer.only-binary ':all:'`; sdist-записи из `poetry.lock` не удаляются. |
| D119 | **Общее правило для всех текущих и будущих проектов группы `sdku-tests`.** Любая установка зависимостей в CI/Docker — только из закоммиченного lock/snapshot с точными версиями; свободные `pip install package` в CI не используются. Обновление версий — отдельное ручное действие владельца. Правило внесено в `docs/harness/standards/python.md`. |

## Затронутые файлы

- `sdku-test-tools/ci/poetry-bootstrap.lock` (новый)
- `sdku-test-tools/.gitlab-ci.yml`
- `sdku-test-tools/Dockerfile`
- `sdku-test-tools/README.md`
- `docs/harness/standards/python.md`
- сгенерированные `AGENTS.md` и `.dsh/skills/*/references/python.md` (через `sync_harness.py`)
- `docs/decisions/2026-12-28-frozen-dependencies.md`
