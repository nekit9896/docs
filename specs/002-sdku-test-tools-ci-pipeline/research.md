# Research: Пайплайн сборки sdku-test-tools (Phase 0)

**Date**: 2026-11-30 | **Источник**: гриллинг-сессия (раунды 1–3) + референсы пайпов бэка (`docs/файлы пайпов бэка из разных репозиториев проекта evoscada/`), D9/D41.

Все неизвестные Technical Context разрешены; `[NEEDS CLARIFICATION]` — 0.

## R1. Триггеры и стадии

- **Decision**: `lint` + `test` — на MR и ветках/мастере; `build` (guard → сборка → push) — только на версионных тегах `X.Y.Z`; стадия `scan` зарезервирована без реализации.
- **Rationale**: качество кода — суть задачи, проверки должны работать на каждый коммит; сборка образа — релизное действие. Соответствует `.clinerules/02` (линт-джоба на каждый MR) и `.rules.yml` бэка (`release-tag`).
- **Alternatives considered**: сборка на каждом коммите (лишняя нагрузка, мусор в реестре); ручной запуск сборки (лишнее действие, теряется связка «тег = версия»); security-scan сразу (отложено — D41/решение гриллинга Q8.1).

## R2. Формат тега и источник версии

- **Decision**: тег `X.Y.Z` (три числа, без `v`/суффиксов, regex `^\d+\.\d+\.\d+$`); источник истины — git-тег; имя тега образа = git-тег. Мягкий guard: `version` из `pyproject.toml` != тег → warning в лог, сборка продолжается.
- **Rationale**: черновик пайплайна и D41 используют `<semver>` без `v`; детерминированный тег упрощает потребление (SC-002/004). Мягкий guard — решение раунда 3 (не блокировать релиз из-за служебного поля, но показать расхождение; внутри образа `pip show` может отставать от имени тега — осознанный компромисс).
- **Alternatives considered**: `vX.Y.Z` (конвенция бэкенд-релизов `REGEX_RELEASE_VERSION` — не принята, чтобы не смешивать конвенции тегов бэка и тулзов); жёсткий guard (отклонён на раунде 3 — излишняя жёсткость); `pyproject` как источник истины (отклонён — тег релиза привычнее и виден в истории git).

## R3. Имя образа и реестр

- **Decision**: `evoscada-docker.artifacts...ru/sdku-test-tools:<X.Y.Z>` — рядом с `hmi-backend` и др.; путь `sdku-test-tools` (дефисы, как имя репозитория).
- **Rationale**: решение раунда 2 (Q3): канон бэка `<host>/<имя>:<тег>`; `evoscada_docker/sdku_test_tools` из D41 — заглушка-пример, заменена.
- **Alternatives considered**: `evoscada_docker/sdku_test_tools` (D41, отклонена как пример); `<host>/redos7c/...` (префикс для базовых образов ОПИКПО — не применим к прикладным).

## R4. Механика сборки на раннере

- **Decision**: dind-модель — job в образе `${DOCKER_BUILD_IMAGE}` (`.../docker:20.10.17-evoscada`), сервис `docker:dind`, `DOCKER_BUILDKIT=1`. Резерв — docker.sock (убрать `services`/`DOCKER_HOST`, логика публикации не меняется). Проверка на первом прогоне.
- **Rationale**: это стандарт GitLab; файлы бэка (деплой-джобы, readme про докер) механику сборки не раскрывают — единственный открытый факт, поэтому зафиксирован дефолт с явным резервом (решение раунда 3, Q2).
- **Alternatives considered**: сначала найти job сборки в `evoscada/templates/ci.git` (ID 1361) и копировать точно — не закрыто материалами; kaniko/Buildah (не используется на бэке, лишняя новизна).

## R5. Секреты и авторизация

- **Decision**: переиспользовать существующие GitLab CI variables `EVOSCADA_DOCKER_LOGIN_RW`/`EVOSCADA_DOCKER_PASSWORD_RW` — для `docker login` (push) и для pip/poetry-прокси (прокси требует пароль). Внутрь сборки — только BuildKit `--secret` (монтируется на время шага; в слои/`docker history`/`ENV` не попадает). Ничего не создаём. *(устарело D52: единственная переменная `DOCKER_AUTH_CONFIG`)*
- **Rationale**: переменные уже используются деплой-джобами бэка (`.gitlab-ci.yml` деплоя, строки `docker login ... $EVOSCADA_DOCKER_PASSWORD_RW`); RW-креды покрывают запись в реестр; пользователь подтвердил использование тех же кредов для прокси (раунд 2/3). Текущие `ARG NEXUS_PYPI_USERNAME/PASSWORD` в Dockerfile — утечка в слои при прокидывании через ARG → заменены secret-механизмом.
- **Alternatives considered**: отдельные RO-креды для pip (`EVOSCADA_NEXUS_RAW_LOGIN_RO` — существуют для raw-репо; отклонено: пользователь выбрал единые RW); анонимный прокси (отклонено — прокси требует авторизацию); креды в URL/ARG (запрещено — утечка в слои и `docker inspect`).

## R6. Окружение lint/test (курица-яйцо)

> **Устарело (D52, 2026-12-15)**: канон `PYTHON_IMAGE` — `python:3.12-slim-bookworm-checked`
> (в `Dockerfile` ставятся `.deb`-пакеты Debian — alpine физически несовместим).

- **Decision**: lint/test крутятся в `base-docker.artifacts...ru/python:3.12-alpine3.23-checked` (через переменную `PYTHON_IMAGE`), `poetry install` по `poetry.lock` с GitLab-кешем (ключ = хеш `poetry.lock`). В публикуемом образе — только smoke-проверка `import sdku_test_tools`.
- **Rationale**: проверки не должны зависеть от уже опубликованного образа (первый запуск/смена зависимостей); базовый образ найден пользователем в Nexus (раунд 2, Q6), соответствует конвенции «проверенные образы». Зависимости — чистый Python (musl/alpine безопасен).
- **Alternatives considered**: гонять lint/test в публикуемом образе (черновик — курица-яйцо, отклонено); `python:3.12-slim` из Docker Hub (контур закрыт — ходим только в корпоративные реестры).

## R7. Установка зависимостей через прокси

- **Decision**: poetry направляется на Nexus-прокси командой `poetry source add --priority=primary` на этапе сборки (URL не хардкодится в `pyproject.toml`); авторизация — `POETRY_HTTP_BASIC_*` из BuildKit-секрета; `pip install poetry` — с netrc-секретом.
- **Rationale**: `pyproject.toml` остаётся переносимым (D5: версии/зависимости в манифесте), корпоративный прокси подставляется средой сборки; `PIP_INDEX_URL` с кредами в `ENV` — утечка в конфиг образа → исключена.
- **Alternatives considered**: `[[tool.poetry.source]]` в `pyproject.toml` (хардкод корпоративного URL в репо); креды в `PIP_INDEX_URL`/ARG (утечка); `pip install -r requirements` вместо poetry (нарушает D5/`poetry.lock`).

## R8. Потребление репозиториями автотестов

- **Decision**: в `.gitlab-ci.yml` потребителя — `variables: SDKU_TEST_TOOLS_TAG: "X.Y.Z"` + `image: .../sdku-test-tools:${SDKU_TEST_TOOLS_TAG}`; переопределение — при ручном запуске пайплайна (Run pipeline / API). Job публикации печатает итоговый адрес образа в лог.
- **Rationale**: доставка Docker-only (D41) — версия образа живёт в пайплайне потребителя, а не в `pyproject`; одно место правки + кастомные запуски без изменения файлов (требование пользователя, раунд 2, Q2).
- **Alternatives considered**: пин в `pyproject.toml` (не применимо — образ, не pip-пакет); `artifacts:reports:dotenv` + триггер downstream-пайплайнов (избыточно — тег детерминирован, триггеры не согласованы D9).

## R9. Root-пользователь в образе

- **Decision**: образ работает от root, с комментарием-обоснованием в Dockerfile.
- **Rationale**: образ — рабочее окружение job'ов GitLab (D41: job берёт его как `image:`); раннер пишет чекаут в `/builds` от root, uid 1000 не сможет писать отчёты/кэш. Конвенция «не-root» из readme бэка относится к сервисным образам (раунд 3, Q3).
- **Alternatives considered**: не-root `scada` по конвенции бэка (отклонено — падение job'ов на правах); не-root + переопределение пользователя раннером (лишняя настройка вне репозитория).

## R10. Конвенции Dockerfile

- **Decision**: порядок слоёв по readme бэка (ARG → FROM → ENV → WORKDIR → COPY → CMD), параметризация `BASE_IMAGE`; smoke-проверка `import sdku_test_tools` + `pytest --version` на сборке.
- **Rationale**: единый стиль docker-файлов evoscada, упрощение ревью бэкендерами.
- **Alternatives considered**: оставить текущий стиль Dockerfile (работает, но расходится с конвенцией).

## R11. Взаимодействие с Nexus по эталону python-qa (доработка 2026-11-30)

Источник: `docs/пример реализации других тестов в пайпах/` (python-qa из `elmt/ci` — рабочий паттерн тестовиков в той же системе).

- **Decision (креды)**: гибрид — pip/poetry ходят в прокси с `NEXUS_USER`/`NEXUS_PASSWORD` (**пароль в base64**, корпоративное соглашение python-qa: base64-строка маскируется в GitLab без проблем; decode — `base64 -d`), docker login/push — с `EVOSCADA_DOCKER_LOGIN_RW/PASSWORD_RW` (бэкенд-деплой). Пароль перед сборкой раскодируется и кладётся в секрет `nexus_password` (raw), логин — в `nexus_user`; внутрь сборки — только `--mount=type=secret`. *(устарело D52: одна учётка в `DOCKER_AUTH_CONFIG`)*
- **Rationale**: имена `NEXUS_*` взяты из рабочего паттерна python-qa (могут отсутствовать в evoscada CI — сверить/создать); RW-креды бэка нужны именно для записи в реестр. URL-кодирование кредов при подстановке в URL индекса (урок их `.create-pipconf.yml`: `urllib.parse.quote` — спецсимволы пароля не ломают URL).
- **Alternatives considered**: единые креды на всё (утратили бы base64-соглашение и смешали права чтения/записи); оставить `NEXUS_PYPI_USERNAME/PASSWORD` build-arg'ами (утечка в слои — исключено).

- **Decision (шаблоны)**: каталог `ci-templates/` с блоками `!reference` — `.create-pipconf.yml`, `.poetry-config.yml`, `.set-timezone-msk.yml`, `.add-ssh-key.yml`, `.add-known-hosts.yml` (по образцу python-qa, **без сертификатной обвязки** — `trusted-host`/`certificates.nexus.cert`/`update-ca-certificates` не актуальны). Вместо констант `SERVER_IP_*` — переменная `KNOWN_HOSTS_SERVERS`.
- **Rationale**: переиспользование проверенной логики; «море полезных настроек» для автотестов (ssh, MSK-таймзона) уже готово к include.
- **Alternatives considered**: инлайн-скрипты в каждом job (дублирование); полный include `elmt/ci` (там чужие PROJECT_TYPE/секреты).

- **Decision (poetry)**: источник для установки — `poetry source add --priority=default nexus` (пишет `[[tool.poetry.source]]` в рабочий pyproject job'а); авторизация — `poetry config -- http-basic.nexus` (в job'е) / `POETRY_HTTP_BASIC_NEXUS_*` env на время RUN (в Dockerfile). `poetry config repositories.nexus` — НЕ используется для установки: по документации Poetry `repositories.*` влияет только на publish.
- **Rationale**: их `.poetry-config.yml` использует `repositories.nexus` + `http-basic.nexus`; для установки всё равно нужен источник — `poetry source add` добавляет его явно (закрытый контур, fallback на pypi.org отключён `priority=default`).
- **Alternatives considered**: их вариант без `source add` (не работает для install); `poetry config http-basic` в Dockerfile (записал бы пароль в файл внутри слоя образа — утечка).

- **Decision (образ)**: в `sdku-test-tools` образ добавлены `openssh-client` + `tzdata` (TZ=Europe/Moscow), smoke-проверка `ssh -V`; vault-бинарник — позже (отдельная задача).
- **Rationale**: их runner-образ `pytest-runner:...-poetry-ssh-...` — тот же профиль: автотестам нужны ssh (очистка/остановка МС на стенде) и MSK-время.
- **Alternatives considered**: нести ssh в job'ах автотестов (дублирование); vault сейчас (неизвестен источник бинарника в нашем контуре).

- **Decision (не взято)**: `secret detection`/`dependency scanning` (встроенные шаблоны GitLab) — НЕ включаем (доступность в инстансе evoscada не подтверждена); стадия `scan` остаётся зарезервированной. `GIT_STRATEGY: fetch` взят.