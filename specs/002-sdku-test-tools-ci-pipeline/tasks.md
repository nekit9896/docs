# Tasks: Пайплайн сборки sdku-test-tools с проверками качества кода

**Phase 2 output (/speckit.tasks)** | **Date**: 2026-11-30 | **Design**: [plan.md](./plan.md), [research.md](./research.md), [contracts](./contracts/image-delivery-contract.md)

**Контекст**: изменения в репозитории `sdku-test-tools` (пути указаны от корня `sdku_tests/`); артефакты дизайна — здесь, в `docs/specs/002-sdku-test-tools-ci-pipeline/`. MVP = фаза US1 (качество на MR работает без публикации образов). Незадекларированные `[P]`-задачи зависят от незавершённых предыдущих. Статусы валидации — по сценариям [quickstart.md](./quickstart.md).

## Phase 1: Setup (базовые файлы, параллельно)

- [x] T001 [P] Переписать скелет пайплайна в `sdku-test-tools/.gitlab-ci.yml`: stages `lint`, `test`, `build`, `scan` (scan — пустая зарезервированная стадия, FR-010); шаблон `.default` (tags `scada-main-runner` (FR-009), retry 2, timeout 60m, interruptible); глобальные переменные с дефолтами: `EVOSCADA_DOCKER_REPOSITORY: "evoscada-docker.artifacts...ru"`, `DOCKER_BUILD_IMAGE: "evoscada-docker.artifacts...ru/docker:20.10.17-evoscada"`, `PYTHON_IMAGE: "base-docker.artifacts...ru/python:3.12-alpine3.23-checked"` (C3); заголовок-комментарий со статусом и моделью доставки (D41)
- [x] T002 [P] Переписать `sdku-test-tools/scripts/build_and_push.sh` по контракту C2: вызов `build_and_push.sh <X.Y.Z>` с валидацией аргумента regex `^\d+\.\d+\.\d+$` (FR-003); переменные `EVOSCADA_DOCKER_REPOSITORY`, `EVOSCADA_DOCKER_LOGIN_RW`, `EVOSCADA_DOCKER_PASSWORD_RW`, `NEXUS_PYPI_URL` (обязательные, `: "${VAR:?...}"`); `IMAGE="sdku-test-tools"` (R3, вместо `evoscada_docker/sdku_test_tools`); `docker login` через `--password-stdin`; `docker build` с `--secret` (нет паролей в `--build-arg`, FR-006); `docker push`; финальная строка `==> готово: <registry>/sdku-test-tools:<X.Y.Z>` (FR-007)
- [x] T003 [P] Переписать `sdku-test-tools/Dockerfile` по R7/R9/R10: `ARG BASE_IMAGE=base-docker.artifacts...ru/python:3.12-alpine3.23-checked` → `FROM ${BASE_IMAGE}` (FR-008); порядок слоёв ARG → FROM → ENV → WORKDIR → COPY → CMD (конвенция readme бэка); root-пользователь с комментарием-обоснованием (R9: образ — CI-окружение job'ов, `/builds` пишется от root); авторизация pip/poetry только через BuildKit `--secret` (netrc-монтирование, `POETRY_HTTP_BASIC_*` из секрета; никаких `ARG NEXUS_PYPI_USERNAME/PASSWORD`, FR-006); `poetry source add --priority=primary` на прокси во время сборки (R7, URL не в `pyproject.toml`); установка по `poetry.lock` (`poetry install --no-root --with dev`, затем `--only-root`); smoke-проверка `python -c "import sdku_test_tools"` и `python -m pytest --version`; `CMD ["python", "-m", "pytest", "tests", "-q"]`

## Phase 2: Foundational (блокирует US1/US2)

- [x] T004 Добавить в `sdku-test-tools/.gitlab-ci.yml` шаблон кэша зависимостей: `key: files: [poetry.lock]`, пути к кэшу poetry/venv, `policy: pull-push` для полных прогонов (кэширование lint/test по R6; ключ — хеш `poetry.lock`)

## Phase 3: US1 — Качество кода до мержа (P1, MVP)

- [x] T005 [US1] Реализовать job `lint` в `sdku-test-tools/.gitlab-ci.yml`: `image: ${PYTHON_IMAGE}`, extends `.default` и кэш; установка зависимостей по `poetry.lock` с авторизацией прокси из CI-переменных (C3); script: `poetry run black --check sdku_test_tools tests`, `poetry run isort --check-only sdku_test_tools tests`, `poetry run flake8 sdku_test_tools tests` (FR-001, конфиги `.flake8`/`[tool.black]`/`[tool.isort]` уже в корне); rules: MR + ветки/мастер
- [x] T006 [US1] Реализовать job `test` в `sdku-test-tools/.gitlab-ci.yml`: `image: ${PYTHON_IMAGE}`, extends `.default` и кэш; script: `poetry run python -m pytest tests -q` (FR-002); rules — как у `lint` (MR + ветки/мастер)
- [ ] T007 [US1] Валидация по quickstart S1: MR с корректным изменением → зелёный `lint`+`test`; MR с нарушением форматирования → `lint` падает с файлом/строкой; упавший тест → `test` падает с именем теста; время ≤ 10 мин (SC-001, SC-006) — `docs/specs/002-sdku-test-tools-ci-pipeline/quickstart.md`

## Phase 4: US2 — Релиз одним действием (P2)

- [x] T008 [US2] Реализовать job `build` в `sdku-test-tools/.gitlab-ci.yml`: rules только на тег `^\d+\.\d+\.\d+$` (FR-003); `image: ${DOCKER_BUILD_IMAGE}`, `services: [docker:dind]`, `DOCKER_BUILDKIT: "1"` (R4); `needs: [lint, test]` (качество — фильтр перед публикацией); мягкий guard: сверка `version` из `pyproject.toml` с `$CI_COMMIT_TAG` → warning при расхождении, продолжение (FR-005); вызов `scripts/build_and_push.sh "$CI_COMMIT_TAG"` (FR-004/007)
- [ ] T009 [US2] Валидация по quickstart S2+S4: тег в Bitbucket → зеркало → публикация `evoscada-docker.artifacts...ru/sdku-test-tools:<X.Y.Z>`; `docker pull` + `import sdku_test_tools` успешны (SC-003); тег `v0.1.0`/`0.1` → job публикации не запускается; `docker history`/`docker inspect` без паролей (SC-005); тег с расхождением версий → warning, публикация успешна — `docs/specs/002-sdku-test-tools-ci-pipeline/quickstart.md`

## Phase 5: US3 — Потребление репозиториями автотестов (P3)

- [x] T010 [P] [US3] Добавить в `sdku-test-tools/README.md` раздел «Использование в репозиториях автотестов» по контракту C1: сниппет `variables: SDKU_TEST_TOOLS_TAG` + `image: .../sdku-test-tools:${SDKU_TEST_TOOLS_TAG}` (P1/P2 контракта), правило переопределения при ручном запуске пайплайна (P3, FR-011)
- [ ] T011 [US3] Валидация по quickstart S3 на тестовом репозитории автотестов: фиксация версии в одном месте → job'ы в образе этой версии; ручной запуск с `SDKU_TEST_TOOLS_TAG=<другой>` → используется указанная версия, файлы не менялись (SC-004) — `docs/specs/002-sdku-test-tools-ci-pipeline/quickstart.md`

## Phase 6: Polish & Cross-Cutting

- [x] T012 [P] Обновить `sdku-test-tools/README.md`: инструкция релиза (поднять `version` в `pyproject.toml` → MR → тег `X.Y.Z` в Bitbucket; неизменяемость тегов) и чек-лист обязательных CI-переменных по C3 (без значений секретов)
- [x] T013 Сверить итоговое состояние с контрактом C1–C4 в `docs/specs/002-sdku-test-tools-ci-pipeline/contracts/image-delivery-contract.md`: формат тега, гарантии G1–G4, отсутствие секретов в слоях, матрица триггеров
- [ ] T014 Внести результаты валидации (S1–S5, статусы сценариев, замечания по dind/зеркалированию тегов) в `docs/specs/002-sdku-test-tools-ci-pipeline/quickstart.md`; при отклонении дефолтов R4 — пересобрать фиксации в `research.md`

## Phase 7: Доработка по эталону python-qa (R11, 2026-11-30)

Основание: анализ `docs/пример реализации других тестов в пайпах/` (python-qa, `elmt/ci`) — гибридные креды, base64, URL-кодирование, ssh/tzdata в образ, переиспользуемые шаблоны.

- [x] T015 [P] Создать `sdku-test-tools/ci-templates/.create-pipconf.yml`: авторизация pip в прокси (base64-decode пароля, URL-кодирование кредов, `PIP_INDEX_URL`, `PIP_ROOT_USER_ACTION=ignore`; БЕЗ сертификатной обвязки)
- [x] T016 [P] Создать `sdku-test-tools/ci-templates/.poetry-config.yml`: `poetry config -- http-basic.nexus` + `poetry source add --priority=default nexus` (установка — только через source; `repositories.*` — лишь publish)
- [x] T017 [P] Создать `sdku-test-tools/ci-templates/.set-timezone-msk.yml`, `.add-ssh-key.yml`, `.add-known-hosts.yml` (вместо констант `SERVER_IP_*` — `KNOWN_HOSTS_SERVERS`)
- [x] T018 Переписать `sdku-test-tools/.gitlab-ci.yml`: `include` шаблонов, `!reference` в `.poetry-env`, гибридные креды (C3), `GIT_STRATEGY: fetch`
- [x] T019 Переписать `sdku-test-tools/scripts/build_and_push.sh`: POSIX sh (нет bash в docker-CLI образе), секреты `nexus_user`/`nexus_password` (raw, пароль decode из base64), два `--secret` в docker build
- [x] T020 Переписать `sdku-test-tools/Dockerfile`: два `--mount=type=secret` (паттерн их dockerfile), URL-кодирование кредов в URL индекса, `openssh-client`+`tzdata`+`TZ=Europe/Moscow`, smoke `ssh -V`
- [x] T021 Обновить `sdku-test-tools/README.md` (CI-шаблоны, гибридные переменные, base64) и `docs/.../contracts/image-delivery-contract.md` C2/C3 + `research.md` R11
- [ ] T022 [US2] Валидация: первый прогон пайплайна (S1/S2) с новой схемой кредов; сверить имена `NEXUS_*` с заведёнными CI variables; при TLS-ошибке прокси вернуть `--trusted-host` (отмечено в `.create-pipconf.yml`)