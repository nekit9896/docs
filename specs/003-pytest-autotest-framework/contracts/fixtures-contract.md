# Contract: `sdku_test_tools.fixtures` — API переиспользуемых обвязок

**Phase 1 output (/speckit.plan)** | **Date**: 2026-12-02 | **Research**: [../research.md](../research.md) (R8, R9, R12)

Контракт между библиотекой `sdku-test-tools` и conftest-слоем репозиториев
автотестов (FR-010, FR-011). Библиотека **не знает домен** (гидроуклон/теги/кейсы);
всё доменное остаётся в репозитории тестов. Модули `sdku_test_tools/fixtures/`:

## `config_registry.py` — ядро конфиг-движка

| Функция | Сигнатура | Контракт |
|---|---|---|
| discovery | `discover_configs(package: str) -> None` | сканирует `.py`-модули пакета, кэширует объекты `*_CONFIG` (точный тип ≠ `BaseCaseConfig`-хук) |
| подбор | `get_configs(config_type: type) -> list` | варианты типа, отсортированные по `suite_name`; пустой список, если вариантов нет |
| все | `all_configs() -> list` | всё обнаруженное (диагностика) |
| фильтр кейса | `filter_by_case(configs, case_ids: tuple[str, ...]) -> list` | варианты, чей `case_conflu` пересекается с `case_ids` |

Интеграция с pytest — хелпер `parametrize_by_annotation(metafunc, param="config")`,
вызываемый из `pytest_generate_tests` conftest'а: аннотация теста — конкретный класс
конфига → `metafunc.parametrize("config", get_configs(T), ids=suite_name)` с marks
`case_conflu` из каждого конфига.

## `async_runner.py`

`run_async(coro_factory) -> Any` — запуск async-сценария из sync-теста (единый
event loop, корректное закрытие; исключения пробрасываются без маскировки).

## `waiters.py`

`wait_until(condition: Callable[[], bool], timeout_s: float, poll_interval_s: float,
description: str) -> None` — polling-ожидание условия; таймаут → исключение с
`description` (какая точка контроля не подтверждена). БЕЗ `time.sleep`-синхронизации
в вызывающем коде; удержание значений — зона ответственности действий конфига.

## `allure_fixtures.py`

`apply_hierarchy(node, *, parent_suite: str, suite: str, story: str | None,
parameter: str | None)` — установка иерархии Allure для варианта теста (R6).

## `env_fixtures.py`

Фабрика `make_env_fixture(name="env")` — фикстура загрузки `.env` через
`sdku_test_tools.utils.env` (переменные процесса приоритетнее; секреты — только env).

## `slots.py` — точки расширения (FR-011)

| Слот | Поведение сейчас | Задача плана |
|---|---|---|
| `health_check_slot()` | no-op (возвращает `True`) | 0.12 |
| `cleanup_slot()` | no-op | 0.11 |
| маржи ожиданий | константы-слоты (`data-model`) | 0.17 |

No-op не влияет на выполнение тестов и не маскирует провалы (FR-011).

## Правила контракта

- Совместимость: изменения API библиотеки не должны требовать правок сценариев/тестов
  (только conftest-сборка); обратное — нарушение контракта.
- Юниты (`sdku-test-tools/tests/`) покрывают только основную логику `config_registry`
  (discovery/подбор/фильтр `--case`) на синтетических конфигах, без assert на точные
  тексты сообщений (R12).
- Потребление в репо автотестов: локально `pip install -e ../sdku-test-tools`;
  в CI — образ `sdku_test_tools:<tag>` (фиксация `SDKU_TEST_TOOLS_TAG`).
