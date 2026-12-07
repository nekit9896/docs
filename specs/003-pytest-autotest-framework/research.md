# Research: Каркас автотестов на pytest

**Phase 0 output (/speckit.plan)** | **Date**: 2026-12-02 | **Spec**: [spec.md](./spec.md)

Источники: grilling-интервью с владельцем (4 раунда, 2026-12-02), анализ эталона
`training` (lds-autotests), фактическое API `sdku-test-tools` (HmiClient/HotlinkClient/
HttpClient), политики `.clinerules/02-code-quality.mdc`, `04-testing-policy.mdc`.

## R1. Формат конфигов — Python-датаклассы

**Decision**: конфиги вариантов — неизменяемые (`frozen=True`) датаклассы в модулях
`configs/`; переменная конфига — суффикс `_CONFIG`; автодискавер через `pkgutil`.
**Rationale**: типизация и автодополнение IDE, enum'ы и properties, docstrings,
проверенный в `training` паттерн; никакой отдельной валидации формата.
**Alternatives considered**: YAML/JSON/TOML (нет типов/enum/свойств, нужен валидатор,
потеря docstrings); генерация конфигов внешним инструментом — нет потребности.

## R2. Гранулярность: конфиг = вариант проверки (не «набор данных»)

**Decision**: 1 объект конфига = 1 вариант исполнения проверки (входные данные +
действия + тайминги + точки контроля + ID кейсов). Кейс каталога (`HY-*-NNN`) —
группа тестов; вариации одного алгоритма — несколько конфигов в модуле темы.
**Rationale**: в парадигме «трубы с тегами» нет готовых наборов данных — тест
действиями запускает алгоритм; «похожие тесты» различаются именно значениями;
добавление варианта = один объект («обвязки везде», минимум правок).
**Alternatives considered**: конфиг = кейс с вложенными вариациями (монолит, мешает
точечным скипам); конфиг = скрипт шагов сценария (движок с YAML-мозгом внутри
Python — сложный дебаг/ревью; при необходимости можно вырастить позже).

## R3. Авто-параметризация тестов по аннотации типа

**Decision**: тест объявляет `config: <КонкретныйТипКонфига>`; общий
`pytest_generate_tests` (собирается из `sdku_test_tools.fixtures`) параметризует тест
всеми конфигами этого типа из registry, `id` = `suite_name`.
**Rationale**: ноль правок при добавлении варианта; видимость вариантов в выводе
pytest; тип аннотации — всегда конкретный класс (не базовый), путаницы нет.
**Alternatives considered**: явный декоратор `@parametrize_configs(T)` (правка на
каждом тесте); ручной `pytest.mark.parametrize` (регистрация вручную — нарушает
«обвязки везде»).

## R4. Модель действий: `Action` + `WriteTag` + `ImitateTimeline`

**Decision**: базовый `Action`; `WriteTag(tag, value)` — разовая запись (запуск
расчёта), дальше сценарий ждёт; `ImitateTimeline(tag, steps: tuple[TimedValue, ...],
resend_interval_s)` — имитация во времени: шаги «значение → длительность», при
заданном интервале текущее значение переотправляется (динамика «на ходу»).
Удержание одного значения = timeline из одного шага.
**Rationale**: два наблюдаемых режима («записал и ждём» / «имитируем в динамике»)
выражаются минимальным набором типов; новый тип действия = наследник `Action`.
Исполнение — сценарий-раннер в `scenarios/`, в конфиге только данные.
**Alternatives considered**: три типа `WriteTag`/`HoldValue`/`ImitateSeries`
(дублирование механики); действия в коде сценария (варианты не переиспользуются).

## R5. Точки контроля: `ExpectedResult` + REST/WS-типы

**Decision**: абстрактный `ExpectedResult(timeout_s)`; `ExpectedTagValue(tag, value,
channel="rest"|"ws")`, `ExpectedTagChange(tag, channel, timeout_s)`. Kafka/алармы —
позже, интерфейс расширяем (новый подтип в одном месте).
**Rationale**: стартовое направление — hydro-calculation, действий/проверок хватает
REST+WS (`HmiClient.get/history`, `HotlinkClient.wait_value/wait_alarm`).
**Alternatives considered**: единый словарь ожиданий (нет типизации); сразу все
каналы (Kafka/Redis/алармы) — преждевременно, документации alarm-service нет (G28).

## R6. Маркировка и Allure — полностью автоматические

**Decision**: `case_conflu` (`tuple[str,...]`) — из конфига через `pytest.param` marks;
уровневые `integration`/`system`/`scenario` — по директории теста
(`pytest_collection_modifyitems`); Allure: `parent_suite` = вид тестов (hydro-calc /
hydro-mod-hist / system), `suite` = тема (имя модуля конфигов), `story` = ID кейса.
Ручная маркировка не требуется; `case`-маркер зарезервирован за TestOps (политика).
**Rationale**: связь «тест ↔ кейс» не может потеряться (SC-002/SC-003);
регистрация маркеров — `pyproject.toml [tool.pytest.ini_options]`.
**Alternatives considered**: ручные маркеры на тестах (ошибки, рассинхрон с конфигом).

## R7. Запуск: смысловые группы + `--case` + nodeid

**Decision**: смысловые группы — по директориям/авто-маркерам
(`pytest integr_hydro_calc_tests`, `pytest system_tests`, `pytest -q`);
фильтр `--case HY-CALC-014[,...]` — по маркеру `case_conflu` (все тесты кейса из всех
модулей); один тест — nodeid. `--suites` не делаем (наборов данных нет).
**Rationale**: кейс покрыт группой тестов в разных модулях — иначе отладка кейса
невозможна без знания nodeid.
**Alternatives considered**: фильтр по имени конфига (`-k` покрывает); без `--case`.

## R8. Разделение generic/доменного: фабрики в `sdku_test_tools.fixtures`

**Decision**: в `sdku-test-tools` — модуль `sdku_test_tools/fixtures/` (фабрики/хелперы:
env, allure-иерархия, async-раннер, waiters, config_registry, no-op слоты
health-check/cleanup); в `hydro-backend-tests` — тонкие conftest'ы, явно собирающие
фикстуры; без pytest-плагина с entry-point.
**Rationale**: переиспользование всеми будущими репозиториями тестов (политика
разделения репо); без магии entry-point — проще дебаг/ревью.
**Alternatives considered**: pytest-plugin `pytest11` (скрытая магия); всё в conftest
hydro (не переиспользуемо, дублирование в будущих репо).

## R9. Асинхронность: sync-тесты + `run_async` внутри сценариев

**Decision**: тесты синхронные; async-сценарии гоняются единым хелпером `run_async`
(обёртка над event loop), как в `training`, но вынесенным в библиотеку.
**Rationale**: WS-клиенты библиотеки async; простые стек-трейсы; нет новых
зависимостей (`pytest-asyncio` не тащим — новые deps только по согласованию).
**Alternatives considered**: `pytest-asyncio` (новая зависимость, магия фикстур).

## R10. Тайминги: константы + явные поля конфига

**Decision**: `constants/timeouts.py`: `DEFAULT_WAIT_TIMEOUT_S = 10`, маржи-слоты
(`EVENT_WAIT_MARGIN_S = 5`, `WS_WAIT_MARGIN_S = 10`, `KAFKA_WAIT_MIN_S = 30`) с
комментарием «реализация waiters — задача 0.17»; в конфиге — `wait_timeout_s`
(переопределение), в `ImitateTimeline` — длительности шагов. Магических чисел в
сценариях нет.
**Rationale**: политика «ожидания только через waiters, таймауты — константы/конфиг».
**Alternatives considered**: глобальный конфиг таймингов (избыточно на старте).

## R11. Версии sdku-test-tools не трогаем

**Decision**: код пишется в текущем состоянии репо; публикация образа
`sdku_test_tools:<tag>` — по release-flow репозитория, вне фичи; в
`hydro-backend-tests` версия фиксируется `SDKU_TEST_TOOLS_TAG` в `.gitlab-ci.yml`
(когда образ будет опубликован).
**Rationale**: первая версия ещё не выпускалась (владелец ждёт доступы); цифрами
версий не занимаемся (решение владельца).

## R12. Валидация: линт + коллекция + юниты ядра; прогоны — только CI

**Decision**: локально — `black --check`, `isort --check`, `flake8`,
`pytest --collect-only` (hydro-backend-tests) и юниты `config_registry` в
`sdku-test-tools/tests/`; прогоны автотестов — командами для CI (политика).
Юниты — только на основную логику (обнаружение, подбор, фильтр `--case`) без
хрупких assert на точные тексты сообщений (урок: правка пары символов в логе роняла
тесты — бессмысленно).
**Rationale**: стенда локально нет; ядро движка — единственное место с логикой,
доступной для локальной проверки.
**Alternatives considered**: юниты на всё подряд (хрупкость); без юнитов (ядро без
проверок).

## R13. Раскладка тем: параллельные деревья

**Decision**: `configs/<вид>/<тема>.py` ↔ `scenarios/<вид>/<тема>.py` ↔
`<вид>_tests/test_<тема>.py` — совпадающие имена тем; маптаблица «кейс каталога →
файлы» — в архитектурном доке `hydro-backend-tests/docs/architecture.md`.
**Rationale**: механическая навигация (US5, SC-006).

## R14. Границы фичи (зафиксированы владельцем)

**Decision**: health-check / cleanup / расширенные waiters — только no-op слоты
(задачи 0.12/0.11/0.17); демо-эталон «конфиг → сценарий → тест» — отложен отдельной
итерацией (напоминание выдано в отчёте). В рамках фичи authoring-сценарии US1/US2
проверяются на синтетических конфигах в юнитах registry и коллекцией; полный e2e
авторинга — после демо-эталона.


