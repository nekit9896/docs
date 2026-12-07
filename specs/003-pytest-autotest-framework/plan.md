# Implementation Plan: Каркас автотестов на pytest (инфраструктура написания тестов)

**Branch**: `003-pytest-autotest-framework` | **Date**: 2026-12-02 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/003-pytest-autotest-framework/spec.md`

## Summary

Каркас автотестов pytest в двух репозиториях. **`sdku-test-tools`** получает модуль
`sdku_test_tools/fixtures/` — доменно-независимые обвязки: ядро конфиг-движка
(автодискавер `*_CONFIG`, подбор вариантов по аннотации типа, фильтр по кейсу),
`run_async`, `wait_until`, allure-иерархия, env-фикстура, no-op слоты
health-check/cleanup. **`hydro-backend-tests`** — структура слоёв (configs / models /
scenarios / constants / utils + тестовые директории), тонкие conftest'ы (корневой +
per-kind), авто-маркировка (`case_conflu` из конфига, уровневые по директории),
Allure-группировка, опция `--case`, конвенции именования и документация. Модель:
«конфиг = вариант проверки» (frozen dataclass: действия `WriteTag`/`ImitateTimeline`,
точки контроля REST/WS, тайминги, ID кейсов) — похожие тесты пишутся заполнением
конфига, значения подставляются в сценарий. Health-check/cleanup/waiters — только
слоты (0.11/0.12/0.17); демо-эталон теста отложен (решение владельца).

## Technical Context

**Language/Version**: Python 3.12 (`requires-python` обоих репозиториев); типизация, датаклассы.

**Primary Dependencies**: pytest 9.x, allure-pytest 2.16 (уже в `pyproject.toml` hydro-backend-tests); `sdku-test-tools` (клиенты `HmiClient`/`HotlinkClient`/`HttpClient`, утилиты env/allure) — локально `pip install -e ../sdku-test-tools`, в CI — образ `sdku_test_tools:<tag>`. Новых зависимостей не вводим (R9: `pytest-asyncio` не нужен).

**Storage**: N/A (конфиги — Python-модули в git; секреты/адреса — env-переменные).

**Testing**: юниты ядра движка — `sdku-test-tools/tests/` (только основная логика registry); валидация каркаса — `quickstart.md` S1–S3 локально (линт, `--collect-only`, юниты), S4–S6 в CI.

**Target Platform**: Linux-контейнер CI `evoscada_docker/sdku_test_tools:<tag>` (GitLab CI `evoscada`); локальная разработка — Windows (только код, линт, коллекция).

**Project Type**: фреймворк/каркас автотестов (pytest) + библиотека обвязок; изменения в двух git-репозиториях: `sdku-test-tools` (generic) и `hydro-backend-tests` (доменное); планирование — `docs/specs/003-*`.

**Performance Goals**: не критичны (последовательные прогоны на одном стенде); процессная цель — новый вариант проверки ≤ 15 минут (SC-004), добавление варианта = 0 правок вне конфига (SC-001).

**Constraints**: прогоны автотестов — только из CI (политика `04-testing-policy.mdc`); никаких `time.sleep`-синхронизаций и магических таймингов (waiters + константы/конфиг); новые зависимости — только по согласованию; секреты — только env; версии sdku-test-tools не меняем (первая версия ещё не выпускалась, R11).

**Scale/Scope**: ~20 новых файлов в `sdku-test-tools` (модуль `fixtures/` + юниты) и ~15 в `hydro-backend-tests` (слои, conftest'ы, константы, документация); потребители — все будущие тесты гидроуклона (185 кейсов каталога: HY-CALC/HY-HIST/HY-SYS).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` — незаполненный шаблон → формальные гейты
отсутствуют. Фактические правила проекта — `.clinerules/02-code-quality.mdc`,
`04-testing-policy.mdc`, `03-global-guard.mdc` (гидроуклон/СДКУ):

| Правило (`.clinerules`) | Соответствие дизайна |
|---|---|
| Слои: клиенты → модели → конфиги/датасеты → сценарии → тесты → утилиты; conftest общий + per-kind | ✅ Project Structure, R13 |
| Generic (клиенты, фикстуры, `.env`, waiters) — в `sdku-test-tools`; доменное — в `hydro-backend-tests` | ✅ R8, fixtures-contract |
| Маркеры: `case_conflu` обязателен на каждом тесте; уровневые `integration`/`system`/`scenario`; регистрация в `pyproject.toml` | ✅ R6 (автоиз конфига); правка `[tool.pytest.ini_options]` |
| `case`-маркер зарезервирован за TestOps — не использовать | ✅ не используется |
| Ожидания — только waiters; дефолт 10 с; таймауты — константы/конфиг, не магические числа | ✅ R4/R10, `wait_until` |
| Никаких `time.sleep` для синхронизации | ✅ удержание — механизм `ImitateTimeline`, ожидания — polling |
| Новые зависимости — только по согласованию | ✅ новых зависимостей нет (R9) |
| Python 3.12; black/isort/flake8 (конфиги в корне репо) | ✅ |
| Секреты — только конфигурация/`.env`, не в логах | ✅ env-фикстура |
| Тесты — только из CI; локально код + инструкция прогона | ✅ R12, quickstart S1–S3 / S4–S6 |
| Docstrings, аннотации типов, SRP, функции ≤ 50–70 строк | ✅ соблюдаются при реализации |

Нарушений нет. **Post-design re-check** (после Phase 1): артефакты дизайна не вводят
новых зависимостей, секретов и магических таймингов — гейты пройдены повторно.

## Project Structure

### Documentation (this feature)

```text
specs/003-pytest-autotest-framework/
├── plan.md              # Этот файл (/speckit.plan)
├── research.md          # Phase 0: решения grilling-интервью (R1–R14)
├── data-model.md        # Phase 1: сущности конфиг-движка и тайминги
├── quickstart.md        # Phase 1: сценарии валидации S1–S6
├── contracts/
│   ├── authoring-contract.md   # Phase 1: контракт автора тестов
│   └── fixtures-contract.md    # Phase 1: API sdku_test_tools.fixtures
└── tasks.md             # Phase 2 (/speckit.tasks) — создаётся следующей командой
```

### Source Code (репозитории `sdku-test-tools` и `hydro-backend-tests`)

```text
sdku-test-tools/sdku_test_tools/
├── fixtures/                      # СОЗДАТЬ: переиспользуемые обвязки (R8)
│   ├── __init__.py
│   ├── config_registry.py         # СОЗДАТЬ: discovery *_CONFIG, подбор по типу, фильтр кейса
│   ├── async_runner.py            # СОЗДАТЬ: run_async (R9)
│   ├── waiters.py                 # СОЗДАТЬ: wait_until (polling)
│   ├── allure_fixtures.py         # СОЗДАТЬ: apply_hierarchy (R6)
│   ├── env_fixtures.py            # СОЗДАТЬ: make_env_fixture
│   └── slots.py                   # СОЗДАТЬ: no-op health_check/cleanup (0.11/0.12)
└── tests/
    └── test_config_registry.py    # СОЗДАТЬ: юниты основной логики (R12)

hydro-backend-tests/
├── conftest.py                    # СОЗДАТЬ содержимое: сборка фикстур, --case, авто-маркеры, allure
├── pyproject.toml                 # ИЗМЕНИТЬ: [tool.pytest.ini_options] — регистрация маркеров
├── README.md                      # ИЗМЕНИТЬ: структура, добавление конфига/теста, команды
├── docs/
│   └── architecture.md            # СОЗДАТЬ: слои, конвенции, маптаблица «кейс → файлы»
├── configs/
│   ├── __init__.py
│   ├── base.py                    # СОЗДАТЬ: BaseCaseConfig, Action/WriteTag/ImitateTimeline, ExpectedResult
│   ├── integration/hydro_calc/    # СОЗДАТЬ: темы конфигов (<тема>.py, *_CONFIG)
│   ├── integration/hydro_mod_hist/
│   └── system/
├── models/                        # СОЗДАТЬ: доменные модели (заготовки, docstrings)
├── scenarios/                     # СОЗДАТЬ: сценарии тем (runner действий + проверки)
│   ├── hydro_calc/
│   ├── hydro_mod_hist/
│   └── system/
├── constants/
│   └── timeouts.py                # СОЗДАТЬ: DEFAULT_WAIT_TIMEOUT_S, маржи-слоты (R10)
├── utils/                         # СОЗДАТЬ: доменные утилиты (заготовки)
├── integr_hydro_calc_tests/
│   ├── conftest.py                # ИЗМЕНИТЬ: вид-специфичные фикстуры
│   └── test_<тема>.py             # СОЗДАТЬ по мере тем (первая живая тема — демо-эталон, отложено)
├── integr_hydro_mod_hist_tests/conftest.py  # ИЗМЕНИТЬ
└── system_tests/conftest.py       # ИЗМЕНИТЬ
```

**Structure Decision**: изменения в двух репозиториях с жёстким разделением: generic
обвязки — только в `sdku-test-tools` (`sdku_test_tools/fixtures/`, домена не знает),
доменное — только в `hydro-backend-tests` (слои configs/models/scenarios/constants/
utils + конфиг-модели `configs/base.py`). Деревья тем параллельные с совпадающими
именами (`configs/<вид>/<тема>.py` ↔ `scenarios/<вид>/<тема>.py` ↔
`<вид>_tests/test_<тема>.py`, R13). Существующие пустые conftest'ы (корневой и три
per-kind) получают содержимое; `pyproject.toml` — регистрация маркеров. Маптаблица
«кейс каталога → файлы» — в `hydro-backend-tests/docs/architecture.md`. Планировочные
артефакты живут в `docs/specs/003-pytest-autotest-framework/` (конвенция speckit, D10).

## Complexity Tracking

> **Fill ONLY if Constitution Check has violations that must be justified**

Нарушений конституции/гейтов нет — таблица не заполняется.
