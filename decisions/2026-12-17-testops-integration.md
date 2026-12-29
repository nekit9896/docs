# Интеграция автотестов с TestOps: загрузка allure-results и ссылка на прогон (2026-12-17)

Статус: принято. Источник: grilling владельца и агента (раунды 1–2, Q1–Q12).
Авторы: владелец проекта и агент DeepSeek Harness (соавтор, действует от лица
владельца). Область: `hydro-backend-tests`, `sdku-test-tools` (группа
`sdku_tests`). Продолжение D-серии (последняя — D82).

## Контекст

Первая задача разработки после перехода на DSH-харнесс: после прогона тестов
на раннере `allure-results` упаковываются в `allure-results.tar.gz` и
отправляются в TestOps; внизу лога джобы печатается ссылка на созданный
прогон. Рабочая машина владельца вне корпоративной сети; эталон
`lds-autotest` локально — это репозиторий `training` («LDS Autotests»).

## Факты TestOps (по коду `testops`)

- `POST /upload`, multipart, поле формы `files`; принимается один `*.tar.gz`
  (у нас `allure-results.tar.gz`), внутри обязательны `*-result.json` /
  `*-container.json`; авторизации нет; лимит 50 МБ.
- Успех: HTTP 201, `{"success": true, "run_id": <int>, "message": "..."}`.
  `run_id` — id созданного прогона; ссылка `/reports/{run_id}`.
- `stand` и `description` сервер берёт из `allure-results/environment.properties`
  внутри архива (понимает `key=value` и JSON); отдельных полей формы нет.
  `stand`/`description` необязательны для сервера, но по ТЗ владельца
  `stand` пишем всегда, `description` — если задан.
- Эталон `training` (`clients/testops_client.py`) пишет `environment.properties`
  (JSON), создаёт `allure-results.tar.gz` (внутри `allure-results/`) и шлёт
  `POST /upload` из `pytest_sessionfinish`; `run_id`, fallback-ссылки, таймаута
  и печати ссылки в нём нет.

## Принятые решения

| # | Решение |
|---|---|
| D83 | **TestOps API как контракт интеграции:** `POST https://<TESTOPS_HOST>/upload`, multipart поле `files`, один архив `allure-results.tar.gz` с `allure-results/` внутри; успех строго при HTTP 2xx, JSON-объекте, `success` = `True` (строго булево) и `run_id` — целом числе (не bool) > 0; иначе fallback-ссылка `https://<TESTOPS_HOST>/reports/`. Авторизации нет, ретраев нет (чтобы не создавать дубли прогонов). |
| D84 | **Гибридное размещение:** универсальный доменно-независимый публикатор (`environment.properties`, tar.gz, загрузка, разбор ответа, fallback, CLI) — модуль `sdku_test_tools/testops.py` в `sdku-test-tools` с офлайн-юнит-тестами; версия тулзов остаётся `0.1.0` (не выкачена), зависимости не меняются. Доменные константы стендов/хостов/TestOps и CI-обвязка — в `hydro-backend-tests`. |
| D85 | **Загрузка — шаг той же тестовой джобы после pytest** (не отдельная джоба, не `pytest_sessionfinish`): скрипт `hydro-backend-tests/scripts/run_tests.py` валидирует `STAND`, применяет подстановки URL, запускает pytest, запоминает его код, всегда запускает публикацию, печатает ссылку последней строкой и выходит с исходным кодом pytest. Ошибка загрузки не меняет статус джобы; ссылка при успехе — `https://<TESTOPS_HOST>/reports/{run_id}`, при любой ошибке — `https://<TESTOPS_HOST>/reports/`. |
| D86 | **`STAND` и `DESCRIPTION`:** `STAND` — обязательная переменная запуска (короткий ключ, например `dev03`), проверяется до тестов (нет/неизвестен — понятная ошибка, тесты не запускаются). `environment.properties` пишется в формате `key=value`: `stand=<STAND>` всегда, `description=<DESCRIPTION>` только если непустой (переводы строк заменяются пробелом). |
| D87 | **`TESTOPS_HOST`:** константа в `hydro-backend-tests/constants/testops.py` со значением `testops.dev-03.scada.local`; если задана env/CI-переменная `TESTOPS_HOST` — приоритет у неё. Схема `https` и пути `/upload`, `/reports/` — константы. Из `STAND` хост TestOps не выводится. |
| D88 | **Словарь стендов и конструктор хостов** — `hydro-backend-tests/constants/stand.py`: `STAND_HOSTS = {"dev03": "dev-03.scada.local"}` (пополняется по стендам), имена сервисов — константы, `build_service_url(service, path="")` → `https://<service>.<stand-host>/<path>`. При заданном `STAND` недостающие `HMI_BACKEND_URL`, `WS_URL`, `HYDRO_CALC_URL`, `HYDRO_HIST_URL`, `ALARM_SERVICE_URL` вычисляются конструктором; явные значения `.env`/CI имеют приоритет. `WS_URL` — https-базовый URL (клиент сам переводит схему в wss). Подстановка применяется в `conftest.py` при старте pytest. |
| D89 | **CI-джобы:** общий скрытый шаблон тестовой джобы + отдельные джобы по видам тестов. Автозапуск бэкенд-тестов не настраивается: триггеры и расписание не используются (авто-запуск тестов — только unit-тесты `sdku-test-tools` в их репозитории). Тестовая джоба существует и запускается автоматически только в пайплайне, созданном вручную (Run pipeline, `CI_PIPELINE_SOURCE == "web"`) с обязательной `STAND`; в пайплайнах push/MR/tag/schedule её нет. Ретраи тестовой джобы отключены (`retry: 0`); падение тестов — failed пайплайна, `allow_failure` не маскирует. Сейчас включается `integration_hydro_calc` (единственный набор с тестами); будущие `integration_*` и `system` подключаются по тому же шаблону. `allure-results.tar.gz` прикладывается артефактом джобы (`when: always`, `expire_in: 7 days`). |
| D90 | **«Обязательные поля для репортов»:** обязательных полей формы, кроме файла в `files`, нет; внутри архива обязательны `*-result.json`/`*-container.json`; `stand` (всегда) и `description` (если задан) пишутся в `environment.properties`; отдельные поля формы не передаём. |
| D91 | **Настройка allure и гигиена:** `--alluredir=allure-results --clean-alluredir` в `addopts` `hydro-backend-tests/pyproject.toml`; `allure-results/` и `allure-results.tar.gz` — в `.gitignore`; обновляются `.env.example` и README кодовых репозиториев (самодостаточно для команды, без отсылок к `docs`/решениям/правилам). |
| D92 | **Проверки и безопасность:** TestOps-запрос в публикаторе использует TLS-политику пакета (`utils/tls.py`, проверка сертификатов отключена); таймаут запроса 20 с; хост/ответ не логируются как секреты; реальные прогоны — только в CI, локально — линтеры, импорты, `pytest --collect-only`, юнит-тесты тулзов. |

## Затронутые файлы

- `sdku-test-tools/sdku_test_tools/testops.py` (новый), `sdku-test-tools/tests/test_testops.py` (новый),
  `sdku-test-tools/README.md`.
- `hydro-backend-tests/constants/stand.py`, `hydro-backend-tests/constants/testops.py` (новые),
  `hydro-backend-tests/scripts/__init__.py`, `hydro-backend-tests/scripts/run_tests.py` (новые),
  `hydro-backend-tests/conftest.py`,
  `hydro-backend-tests/pyproject.toml`, `hydro-backend-tests/.gitignore`,
  `hydro-backend-tests/.env.example`, `hydro-backend-tests/.gitlab-ci.yml`,
  `hydro-backend-tests/README.md`.
- Знания о контракте TestOps стоит отразить в `docs/specs/knowledge/platform/`
  при ближайшем impact-анализе (источник — код `testops`).

## Отложено

- Пилот speckit vs grilling-only на большой задаче `sdku-test-tools` (D80).
- Тестовые джобы для `integration_hydro_mod_hist` и `system` — по мере появления тестов (запуск такой же ручной через Run pipeline).
