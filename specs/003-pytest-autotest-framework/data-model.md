# Data Model: Каркас автотестов на pytest

**Phase 1 output (/speckit.plan)** | **Date**: 2026-12-02 | **Spec**: [spec.md](./spec.md) | **Research**: [research.md](./research.md) (R2–R6, R10)

Модель конфиг-движка: модули `configs/**` экспортируют объекты `*_CONFIG` →
registry обнаруживает их и группирует по **точному типу** → тест с аннотацией
`config: <Тип>` автоматически параметризуется всеми вариантами этого типа
(`id` = `suite_name`). Все сущности — неизменяемые (`frozen=True`) датаклассы Python.

## Сущности конфигов

### `BaseCaseConfig` — базовый класс конфига варианта

| Поле | Тип | Назначение | Правила |
|---|---|---|---|
| `suite_name` | `str` | уникальное имя варианта (id параметра pytest, Allure parameter) | snake_case; уникально в пределах registry |
| `case_conflu` | `tuple[str, ...]` | ID кейсов каталога (1 вариант может покрывать несколько кейсов) | непустой; формат `HY-CALC-NNN` / `HY-HIST-NNN` / `HY-SYS-NNN` |
| `description` | `str` | человекочитаемое описание варианта (Allure) | непустое |
| `actions` | `tuple[Action, ...]` | действия сетапа (порядок исполнения = порядок в кортеже) | допускается пустой (проверка без подготовки) |
| `expected` | `tuple[ExpectedResult, ...]` | точки контроля (все должны подтвердиться) | допускается пустой (только негативные проверки) |
| `wait_timeout_s` | `float \| None` | переопределение стандартного ожидания для варианта | `> 0` если задано; `None` → `DEFAULT_WAIT_TIMEOUT_S` |
| `skip_reason` | `str \| None` | причина пропуска варианта (FR-009) | `None` → вариант выполняется |

### Действия (`Action` — базовый)

| Тип | Поля | Семантика |
|---|---|---|
| `WriteTag` | `tag: str`, `value: Any` | разовая запись значения тега (`HmiClient.set`) — запуск расчёта; сценарий далее ждёт |
| `ImitateTimeline` | `tag: str`, `steps: tuple[TimedValue, ...]`, `resend_interval_s: float \| None` | имитация во времени: каждый шаг — значение, удерживаемое `duration_s`; при заданном `resend_interval_s` текущее значение переотправкается каждые N с (динамика «на ходу»); удержание одного значения = один шаг |
| `TimedValue` | `value: Any`, `duration_s: float` | шаг timeline; `duration_s > 0` |

Валидация: `steps` непустой; `resend_interval_s > 0` если задан; новый тип действия —
наследник `Action` (расширение в одном месте).

### Точки контроля (`ExpectedResult` — базовый: `timeout_s: float | None`)

| Тип | Поля | Канал проверки |
|---|---|---|
| `ExpectedTagValue` | `tag: str`, `value: Any`, `channel: "rest" \| "ws"` | ожидаемое значение тега: REST `HmiClient.get/history_one` или WS `HotlinkClient.wait_value` |
| `ExpectedTagChange` | `tag: str`, `channel: "rest" \| "ws"` | ожидаемое изменение тега (любое/конкретное значение) |

Валидация: `timeout_s > 0` если задано; `channel ∈ {"rest", "ws"}`. Расширение
(Kafka, алармы) — новый подтип `ExpectedResult` (пока вне scope, R5).

## Registry и подбор вариантов

- **Discovery**: сканирование `.py`-модулей пакета конфигов (`pkgutil`), переменные
  с суффиксом `_CONFIG`; в registry попадают объекты, у которых `type(config)` —
  **конкретный** класс (не базовый `BaseCaseConfig`), как в эталоне `training`.
- **Подбор**: `get_configs(config_type)` → список вариантов типа, отсортированный по
  `suite_name` (стабильный порядок); кэш на сессию.
- **Параметризация**: `pytest_generate_tests` по аннотации `config` теста; тип
  аннотации обязан быть конкретным классом конфига.

## Маркеры и группировка отчёта

| Что | Источник | Значение |
|---|---|---|
| `case_conflu` | конфиг (`case_conflu`, tuple) | маркер ставится на каждый параметр (`pytest.param(..., marks=...)`) |
| `integration` / `system` / `scenario` | директория теста | авто (`pytest_collection_modifyitems`) |
| Allure `parent_suite` | вид тестов (директория) | `hydro-calc` / `hydro-mod-hist` / `system` |
| Allure `suite` | тема (модуль конфигов) | имя темы |
| Allure `story` | `case_conflu` | ID кейса каталога |
| Allure parameter | `suite_name` | имя варианта |

## Клиенты (используются сценариями, без изменений)

- `HmiClient` (REST V2): `set(tag, value)`, `set_batch(items)`, `get(tag)`,
  `get_batch(tags)`, `history_one(tag, start_ms, end_ms)`; конфиг — `from_env()`.
- `HotlinkClient` (WS `/v2/hotlink`): `subscribe(tags)`, `wait_value(...)`,
  `wait_alarm(...)`, `last_value(tag)`, `tag_set(items)`.
- `run_async(coro)` — единый запуск async-сценариев из sync-тестов (R9).

## Тайминги (приоритет: `wait_timeout_s` конфига > константа)

| Константа | Значение | Назначение |
|---|---|---|
| `DEFAULT_WAIT_TIMEOUT_S` | 10 | стандартное ожидание (политика) |
| `EVENT_WAIT_MARGIN_S` | 5 | маржа ожидания события (слот, 0.17) |
| `WS_WAIT_MARGIN_S` | 10 | маржа WS-ожидания (слот, 0.17) |
| `KAFKA_WAIT_MIN_S` | 30 | минимум Kafka-ожидания (слот, 0.17) |

Переходы состояний (сессии, режимы) — домен тестов, вне модели каркаса.
