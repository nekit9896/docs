# assertpy в образе sdku-test-tools (2026-12-22)

Статус: принято. Источник: падение `smoke_image` в hydro-backend-tests
(`ModuleNotFoundError: No module named 'assertpy'`) и уточнение владельца.
Авторы: владелец проекта и агент DeepSeek Harness (соавтор). Область:
`sdku-test-tools`. Продолжение D-серии (последняя — D101).

## Контекст

Hydro-тесты гоняются в образе `sdku-test-tools`. В образе уже были pytest,
allure-pytest, black, isort, flake8 и библиотеки тулзов, но `assertpy` —
зависимость hydro `pyproject.toml` — отсутствовал; `smoke_image` упал на
импорте `assertpy` в `utils/helpers/asserts.py`. Владелец подтвердил:
добавляем assertpy в образ; версии/лок/тег он сведёт сам.

## Принятые решения

| # | Решение |
|---|---|
| D102 | **`assertpy` добавлен в dev-зависимости `sdku-test-tools` (>=2.36,<3.0.0).** Образ ставит dev-группу (`poetry install --no-root --with dev`), поэтому assertpy попадёт в образ вместе с allure-pytest. Остальные hydro-зависимости в образе уже есть. Версию assertpy в hydro (`pyproject.toml`/`poetry.lock` сейчас 1.1, `<2.0.0`) владелец синхронизирует с образом; локальная версия и версия в образе должны совпадать. Версия пакета/тег образа и `poetry.lock` обновляются владельцем отдельно. |

## Затронутые файлы

- `sdku-test-tools/pyproject.toml` (dev-группа).
