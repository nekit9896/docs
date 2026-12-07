# Tasks: Каркас автотестов на pytest (инфраструктура написания тестов)

**Input**: Design documents from `/specs/003-pytest-autotest-framework/`

**Prerequisites**: plan.md (required), spec.md (required for user stories), research.md, data-model.md, contracts/, quickstart.md

**Tests**: включены только явно заказанные спецификацией проверки (FR-013) — юниты основной логики `config_registry`; остальное — сценарии валидации quickstart.md (S1–S6). Прогоны автотестов — только в CI (политика `04-testing-policy.mdc`).

**Organization**: задачи сгруппированы по user story для независимой реализации и проверки. Контекст: пути от корней `sdku_tests/`; незадекларированные `[P]`-задачи зависят от незавершённых предыдущих. Отложено владельцем: демо-эталон «конфиг → сценарий → тест» (отдельная итерация; влияет на полноту валидации US2/US4 по quickstart S6).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: можно выполнять параллельно (разные файлы, нет зависимостей)
- **[Story]**: user story из spec.md (US1…US5)
- Точные пути файлов в описании; ограничения data-model приведены дословно

## Path Conventions

- `sdku-test-tools/` — репозиторий библиотеки (generic-обвязки, юниты)
- `hydro-backend-tests/` — репозиторий автотестов (доменное)

---

## Phase 1: Setup (общая инфраструктура)

**Purpose**: каркасные файлы и конвенции, общие для всех story

- [x] T001 [P] Создать пакет обвязок `sdku-test-tools/sdku_test_tools/fixtures/__init__.py` с docstring: назначение модуля (переиспользуемые фикстуры/хелперы), библиотека не знает домен (FR-010)
- [x] T002 [P] Зарегистрировать маркеры в `hydro-backend-tests/pyproject.toml` (`[tool.pytest.ini_options]` markers): `case_conflu` (ID кейса каталога), `integration`, `system`, `scenario`; маркер `case` не регистрировать и не использовать (зарезервирован за TestOps)
- [x] T003 [P] Создать `hydro-backend-tests/constants/__init__.py` и `hydro-backend-tests/constants/timeouts.py`: `DEFAULT_WAIT_TIMEOUT_S = 10`, `EVENT_WAIT_MARGIN_S = 5`, `WS_WAIT_MARGIN_S = 10`, `KAFKA_WAIT_MIN_S = 30`; у маржей — комментарий «слоты, реализация фикстур ожиданий — задача 0.17» (R10)

---

## Phase 2: Foundational (блокирующие предпосылки)

**Purpose**: ядро моделей и обвязок, без которого невозможны никакие user story

**⚠️ CRITICAL**: ни одна user story не начинается до завершения этой фазы

- [x] T004 Создать `hydro-backend-tests/configs/__init__.py` и `hydro-backend-tests/configs/base.py`: frozen-датакласс `BaseCaseConfig` по data-model: поля `suite_name: str`, `case_conflu: tuple[str, ...]`, `description: str`, `actions: tuple[Action, ...]`, `expected: tuple[ExpectedResult, ...]`, `wait_timeout_s: float | None`, `skip_reason: str | None`; валидация дословно: «snake_case; уникально в пределах registry», «непустой; формат `HY-CALC-NNN` / `HY-HIST-NNN` / `HY-SYS-NNN`», «`> 0` если задано; `None` → `DEFAULT_WAIT_TIMEOUT_S`»
- [x] T005 [P] В `hydro-backend-tests/configs/base.py`: frozen-датаклассы действий по data-model — базовый `Action`; `WriteTag(tag: str, value: Any)`; `TimedValue(value: Any, duration_s: float)`; `ImitateTimeline(tag: str, steps: tuple[TimedValue, ...], resend_interval_s: float | None)`; валидация дословно: «`steps` непустой», «`duration_s > 0`», «`resend_interval_s > 0` если задан»
- [x] T006 [P] В `hydro-backend-tests/configs/base.py`: frozen-датаклассы точек контроля по data-model — базовый `ExpectedResult(timeout_s: float | None)`; `ExpectedTagValue(tag: str, value: Any, channel: "rest" | "ws")`; `ExpectedTagChange(tag: str, channel: "rest" | "ws")`; валидация дословно: «`timeout_s > 0` если задано», «`channel ∈ {"rest", "ws"}`»
- [x] T007 [P] Создать `sdku-test-tools/sdku_test_tools/fixtures/config_registry.py`: `discover_configs(package)` (сканирование `.py`-модулей через `pkgutil`, переменные с суффиксом `_CONFIG`, в registry — объекты, у которых `type(config)` — конкретный класс конфига; кэш на сессию), `get_configs(config_type)` (сортировка по `suite_name`), `all_configs()`, `filter_by_case(configs, case_ids)` (пересечение `case_conflu` с `case_ids`) — см. contracts/fixtures-contract.md
- [x] T008 [P] Создать `sdku-test-tools/sdku_test_tools/fixtures/async_runner.py`: `run_async(coro_factory)` — единый запуск async-сценариев из sync-тестов, корректное закрытие loop, исключения пробрасываются без маскировки (R9)
- [x] T009 [P] Создать `sdku-test-tools/sdku_test_tools/fixtures/waiters.py`: `wait_until(condition, timeout_s, poll_interval_s, description)` — polling-ожидание; таймаут → исключение с `description` (какая точка контроля не подтверждена); без `time.sleep`-синхронизации в вызывающем коде
- [x] T010 [P] Создать `sdku-test-tools/sdku_test_tools/fixtures/allure_fixtures.py`: `apply_hierarchy(node, *, parent_suite, suite, story, parameter)` — установка иерархии Allure для варианта теста (R6)
- [x] T011 [P] Создать `sdku-test-tools/sdku_test_tools/fixtures/env_fixtures.py`: фабрика `make_env_fixture(name="env")` поверх `sdku_test_tools.utils.env` (переменные процесса приоритетнее; секреты — только env)
- [x] T012 [P] Создать `sdku-test-tools/sdku_test_tools/fixtures/slots.py`: no-op слоты `health_check_slot()` (возвращает `True`) и `cleanup_slot()`; «отсутствие не должно влиять на выполнение тестов и не должно маскировать провалы» (FR-011)
- [x] T013 Наполнить `hydro-backend-tests/conftest.py`: сборка фикстур из фабрик библиотеки (env-фикстура, подключение слотов как no-op autouse), загрузка env при старте; без доменных знаний (конфиги/кейсы — в story-фазах)


**Checkpoint**: ядро готово — можно начинать user story

---

## Phase 3: User Story 1 - Новый вариант проверки через заполнение конфига (Priority: P1) 🎯 MVP

**Goal**: добавление нового варианта существующей проверки = создание одного объекта конфига, 0 правок в других файлах; тесты автоматически параметризуются всеми вариантами своего типа

**Independent Test**: добавить объект `*_CONFIG` в модуль темы → в `pytest --collect-only -q` появляется новый `id` = `suite_name`; полный прогон варианта — по quickstart S6 (после демо-эталона)

- [x] T014 [US1] В `sdku-test-tools/sdku_test_tools/fixtures/config_registry.py`: `parametrize_by_annotation(metafunc, param="config")` — аннотация теста обязана быть конкретным классом конфига (не базовым), варианты берутся из `get_configs(T)`, `id` = `suite_name`; каждый вариант передаётся с marks `case_conflu` из его `case_conflu` (tuple → по маркеру на ID); вариант с `skip_reason` передаётся с marks `skip(reason=skip_reason)` (FR-002, FR-003, FR-009)
- [x] T015 [US1] В `hydro-backend-tests/conftest.py`: подключить `pytest_generate_tests` → `parametrize_by_annotation` (автоподхват вариантов без регистрации вручную, FR-001/FR-002)
- [x] T016 [P] [US1] Создать `sdku-test-tools/tests/test_config_registry.py`: юниты основной логики на синтетических конфигах (отдельный временный пакет внутри теста) — discovery находит `*_CONFIG`, `get_configs` возвращает только варианты точного типа и сортирует по `suite_name`, `filter_by_case` оставляет только варианты нужных кейсов, `parametrize_by_annotation` проставляет marks `case_conflu` и `skip`; «без хрупких проверок на точные тексты служебных сообщений» (FR-013, R12)
- [x] T017 [US1] Валидация по quickstart S2: `cd hydro-backend-tests && poetry run pytest --collect-only -q` — тесты собираются, `id` вариантов = `suite_name`; и S3: `cd sdku-test-tools && poetry run python -m pytest tests -q` — юниты зелёные. Команды и результаты — в отчёт

---

## Phase 4: User Story 2 - Новый тест на новый кейс каталога (Priority: P1)

**Goal**: тройка файлов темы (конфиги/сценарий/тесты) работает без правок общих файлов каркаса; связь «тест ↔ кейс» и группировка отчёта — автоматические

**Independent Test**: создать тройку файлов новой темы с одним конфигом (по authoring-contract.md) → тест собирается, помечен ID кейса, попадает в нужную группу Allure; полное выполнение — после runner'а из US4 (см. «Зависимости story»)

- [x] T018 [US2] Создать пакеты тем в `hydro-backend-tests/`: `configs/integration/hydro_calc/__init__.py`, `configs/integration/hydro_mod_hist/__init__.py`, `configs/system/__init__.py`, `scenarios/__init__.py`, `scenarios/hydro_calc/__init__.py`, `scenarios/hydro_mod_hist/__init__.py`, `scenarios/system/__init__.py`, `models/__init__.py`, `utils/__init__.py` — docstring каждого пакета фиксирует конвенции именования темы и параллельных деревьев (`configs/<вид>/<тема>.py` ↔ `scenarios/<вид>/<тема>.py` ↔ `<вид>_tests/test_<тема>.py`, R13)
- [x] T019 [P] [US2] В `hydro-backend-tests/conftest.py` (+ `sdku-test-tools/sdku_test_tools/fixtures/allure_fixtures.py`): авто-иерархия Allure для варианта — `parent_suite` = вид тестов (`hydro-calc`/`hydro-mod-hist`/`system`, по директории), `suite` = тема (имя модуля конфигов), `story` = ID кейса из `case_conflu`, parameter = `suite_name` (R6, FR-003/FR-007)
- [x] T020 [US2] Валидация авторского контракта: создать синтетическую тройку темы в `hydro-backend-tests` (конфиг + сценарий-заглушка + тест с аннотацией типа) → `pytest --collect-only -q` подтверждает автоподхват, маркеры и отсутствие правок каркаса (authoring-contract.md, quickstart S6-шаги); **примечание**: живой демо-эталон отложен владельцем — после него S6 выполняется end-to-end

---

## Phase 5: User Story 3 - Запуск по смысловым группам и отладка (Priority: P2)

**Goal**: смысловые группы (интеграционные hydro-calculation / hydro-history-and-model / системные / все), выборка по ID кейса, одиночный запуск

**Independent Test**: quickstart S5 в CI — `pytest --case HY-CALC-014 -q` возвращает все и только тесты кейса; nodeid-запуск получает те же фикстуры/маркеры/отчёт

- [x] T021 [US3] В `hydro-backend-tests/conftest.py`: авто-назначение уровневых маркеров по директории теста (`pytest_collection_modifyitems`): `integr_hydro_calc_tests/` → `integration`, `integr_hydro_mod_hist_tests/` → `integration`, `system_tests/` → `system`; ручная маркировка не требуется (FR-007, R6)
- [x] T022 [US3] В `hydro-backend-tests/conftest.py`: опция `--case HY-CALC-014[,...]` (`pytest_addoption`) + фильтрация в `pytest_collection_modifyitems` по маркеру `case_conflu` — выбираются все тесты кейсов из всех модулей (FR-006, R7)
- [ ] T023 [US3] Валидация по quickstart S5 (команды для CI): `pytest --case HY-CALC-014 -q`, `pytest integr_hydro_calc_tests -m integration -q`, `pytest system_tests -m system -q`, `pytest -q`, одиночный nodeid; локально — `pytest --collect-only -m integration -q` (маркеры видны в выборке); команды — в отчёт

---

## Phase 6: User Story 4 - Действия на «трубе» и проверка результата (Priority: P2)

**Goal**: сценарий-раннер исполняет действия конфига (`WriteTag`, `ImitateTimeline`) через клиентов библиотеки и подтверждает точки контроля (`ExpectedTagValue`, `ExpectedTagChange`)

**Independent Test**: конфиг описывает запись тега и ожидаемое значение другого → сценарий выполняет действия и фиксирует вердикт по точкам контроля (quickstart S4/S6 в CI)

- [x] T024 [US4] Создать `hydro-backend-tests/scenarios/runner.py`: исполнение действий конфига — `WriteTag` → `HmiClient.set(tag, value)` (разовая запись, далее ожидание); `ImitateTimeline` → последовательные шаги `TimedValue` (значение удерживается `duration_s`, при заданном `resend_interval_s` переотправляется каждые N с — динамика «на ходу»); длительности шагов — таймеры async-раннера (`run_async`), не `time.sleep` в тестах (R4, FR-004)
- [x] T025 [US4] В `hydro-backend-tests/scenarios/runner.py`: проверка точек контроля — `ExpectedTagValue`: REST `HmiClient.get/history_one` либо WS `HotlinkClient.wait_value` (по `channel`); `ExpectedTagChange` — ожидание изменения тега (`wait_value`/`last_value`); таймаут = `wait_timeout_s` конфига или `DEFAULT_WAIT_TIMEOUT_S`; таймаут → исключение с указанием конкретной неподтверждённой точки контроля (FR-005, FR-008, edge case spec)
- [ ] T026 [US4] Валидация по quickstart S4/S6 в CI (команды в отчёт): прогоны действий и точек контроля на стенде; локально — линт и `--collect-only`. **Примечание**: полный e2e с живой темой — после отложенного демо-эталона (напоминание)

---

## Phase 7: User Story 5 - Документация и соглашения (Priority: P3)

**Goal**: инженер по документации добавляет конфиг и запускает тест, не читая код каркаса; маптаблица «кейс каталога → файлы»

**Independent Test**: инженер по README + architecture.md добавляет конфиг существующей темы и получает прогоняемый тест-вариант за одну сессию

- [x] T027 [P] [US5] Обновить `hydro-backend-tests/README.md`: структура проекта (слои), порядок добавления конфига/теста (ссылка на contracts/authoring-contract.md), команды запуска (смысловые группы, `--case`, nodeid — quickstart S4/S5), конвенции именования (кейсы, темы, `*_CONFIG`, `suite_name`, тесты `test_<что_произойдёт>_при_<условии>`)
- [x] T028 [P] [US5] Создать `hydro-backend-tests/docs/architecture.md`: слои автоматизации (клиенты → модели → конфиги → сценарии → тесты → утилиты, conftest общий + per-kind), конвенции именования, маптаблица «кейс каталога → файлы» (каркас таблицы: кейс → тема → модули конфигов/сценариев/тестов)
- [x] T029 [P] [US5] Обновить `sdku-test-tools/README.md` (раздел «Состав»): модуль `fixtures/` — config_registry, async_runner, waiters, allure_fixtures, env_fixtures, slots; контракт потребления (FR-010)

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: финальная проверка, линт, сверка с контрактами

- [x] T030 [P] Линт обоих репозиториев по quickstart S1: `poetry run black --check .`, `poetry run isort --check-only .`, `poetry run flake8` (в `sdku-test-tools` и `hydro-backend-tests`); исправить замечания
- [x] T031 [P] Полная валидация quickstart S1–S3 локально (линт, `--collect-only`, юниты registry); команды прогона S4–S6 для CI — в отчёт (политика «код + инструкция по прогону в CI»)
- [x] T032 Сверить итоговое состояние с контрактами `contracts/authoring-contract.md` и `contracts/fixtures-contract.md` и FR/SC спецификации (SC-001…SC-006); зафиксировать отложенный демо-эталон в отчёте (напоминание владельцу)
- [x] T033 Обновить маптаблицу «кейс → файлы» в `hydro-backend-tests/docs/architecture.md` по фактически созданным темам; если тем нет (демо отложено) — оставить каркас таблицы с описанием порядка заполнения

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: без зависимостей — старт немедленно (все задачи [P])
- **Foundational (Phase 2)**: после Setup — БЛОКИРУЕТ все user story
- **User Story фазы (Phase 3–7)**: после Foundational; порядок фаз — по приоритетам spec (US1/US2 — P1, US3/US4 — P2, US5 — P3)
- **Polish (Phase 8)**: после выбранных story

### User Story Dependencies

- **US1 (P1)**: после Foundational; независима (движок конфигов)
- **US2 (P1)**: после Foundational; полное e2e-выполнение тройки темы зависит от runner'а US4; независимая проверка — сборка/маркеры/Allure (T020, collect-only)
- **US3 (P2)**: после Foundational; независима (фильтры и маркеры в conftest); использует marks `case_conflu` из US1 (T014)
- **US4 (P2)**: после Foundational; опирается на модели действий/точек контроля (T005/T006) и `run_async` (T008)
- **US5 (P3)**: после US1–US4 (документирует фактические сущности); задачи [P] между собой

### Within Each User Story

- Модели (Foundational) → движок/сервисы → conftest-интеграция → валидация по quickstart
- Валидационные задачи фазы (S*) выполняются последними в фазе

### Parallel Opportunities

- Все задачи Setup и Foundational с [P] — параллельно (разные файлы)
- T016 (юниты registry) — параллельно с T014/T015
- T019 (Allure) — параллельно с T018
- T027–T029 (документация) — параллельно между собой
- T030–T031 — параллельно

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Phase 1 (Setup) + Phase 2 (Foundational)
2. Phase 3 (US1) — движок «конфиг = вариант»
3. **STOP and VALIDATE**: quickstart S2/S3 (коллекция + юниты) — добавление конфига подхватывается автоматически
4. MVP каркаса готов к наполнению темами

### Incremental Delivery

1. Setup + Foundational → ядро
2. + US1 → движок конфигов (MVP)
3. + US2 → структура тем и авторский контракт
4. + US3 → смысловые группы и `--case`
5. + US4 → действия и точки контроля (полный цикл «конфиг → сценарий → тест»)
6. + US5 → документация и маптаблица

---

## Notes

- `[P]` — разные файлы, нет зависимостей; `[Story]` — трассируемость к spec.md
- Ограничения data-model в описаниях задач приведены дословно — реализация не должна от них отклоняться
- Юниты — только на основную логику `config_registry` (FR-013); никаких assert на точные тексты сообщений (R12)
- Прогоны автотестов — только из CI; в отчёте по каждой фазе — команды прогона (04-testing-policy.mdc)
- 📌 Отложено владельцем: демо-эталон «конфиг → сценарий → тест» — отдельная итерация после фичи (влияет на T020/T026: полный e2e quickstart S6)

## Статус реализации (2026-12-02)

- T001–T022, T024–T025, T027–T033 — выполнено; локальная валидация S1–S3 зелёная
  (black/isort/flake8 в обоих репо, 151 юнит `config_registry`+библиотеки,
  `--collect-only` с `id` вариантов/маркерами/`--case` на синтетической тройке темы).
- T023, T026 — остаются открытыми: требуют прогона S4–S6 на стенде в CI
  (локальные части выполнены, команды — в отчёте реализации).
- Синтетическая тройка темы (T020) удалена после валидации: постоянный живой
  пример появится с демо-эталоном (отложено, напоминание выдано).


---
