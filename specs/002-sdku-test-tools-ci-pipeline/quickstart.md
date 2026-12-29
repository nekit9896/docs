# Quickstart: Валидация пайплайна sdku-test-tools (Phase 1)

**Date**: 2026-11-30 | **Назначение**: runnable-сценарии проверки «пайплайн работает end-to-end». Запуск — из CI (`.clinerules/04`: тесты гоняются в корпоративном CI). Ссылки: [spec.md](./spec.md), [data-model.md](./data-model.md), [contract](./contracts/image-delivery-contract.md).

## Предусловия

1. В GitLab (проект `sdku-test-tools`) доступна CI variable `DOCKER_AUTH_CONFIG` (docker-config JSON с учёткой Nexus, уровень группы); CA Nexus — file-переменные `TRANSNEFT_CA_CHAIN` / `CERTIFICATE_TN_GLOBAL` / `SUB_CERTIFICATE_TN` (уже заведены).
2. Runner `scada-main-runner` подключён к проекту.
3. Замёрджен PR с изменениями `.gitlab-ci.yml`, `Dockerfile`, `scripts/build_and_push.sh`.

## S1. Проверки качества на MR (FR-001/002, SC-001)

1. Открыть MR с любым изменением кода.
2. **Ожидание**: пайплайн запускает job'ы `lint` (black/isort/flake8) и `test` (pytest `tests/`) — оба зелёные.
3. Негативная проверка: добавить в MR строку с нарушением форматирования → job `lint` падает с указанием файла/строки; вернуть — зелёный.
4. **Ожидание по времени**: пайплайн качества ≤ 10 минут (SC-006).

## S2. Релизный тег → образ в Nexus (FR-003/004/007, SC-002/003)

1. Убедиться, что `version` в `pyproject.toml` = будущему тегу (soft-guard: при расхождении — warning, не блокер).
2. В Bitbucket создать и запушить тег `X.Y.Z` (например `0.1.0`); дождаться переноса зеркалом в GitLab *(проверка допущения о зеркалировании тегов)*.
3. **Ожидание**: в пайплайне стартуют `lint`, `test`, `build`; job `build` печатает `==> готово: evoscada-docker.artifacts...ru/sdku-test-tools:X.Y.Z`.
4. Проверка доступности образа (из контура):
   ```bash
   docker pull evoscada-docker.artifacts...ru/sdku-test-tools:X.Y.Z
   docker run --rm evoscada-docker.artifacts...ru/sdku-test-tools:X.Y.Z python -c "import sdku_test_tools; print('ok')"
   ```
5. Негативная проверка формата: тэг `v0.1.0` или `0.1` → job публикации не запускается.
6. Проверка секретов (SC-005): `docker history evoscada-docker.artifacts...ru/sdku-test-tools:X.Y.Z` и `docker inspect ...` не содержат паролей/логинов.

## S3. Потребление репозиторием автотестов (FR-011, SC-004)

1. В `.gitlab-ci.yml` тестового репозитория задать `SDKU_TEST_TOOLS_TAG: "X.Y.Z"` и `image: evoscada-docker.artifacts...ru/sdku-test-tools:${SDKU_TEST_TOOLS_TAG}`.
2. Запустить его пайплайн → **ожидание**: job'ы стартуют в образе этой версии (`python -c "import sdku_test_tools"` внутри job'а успешен).
3. Ручной запуск (Run pipeline) с переменной `SDKU_TEST_TOOLS_TAG=0.1.0` при зафиксированной `0.2.0` → **ожидание**: job'ы используют `0.1.0`, файлы репозитория не менялись.

## S4. Мягкий guard версий (FR-005)

1. Создать тег `X.Y.Z`, не совпадающий с `version` в `pyproject.toml`.
2. **Ожидание**: в логе job'а `build` предупреждение о расхождении; сборка и публикация завершаются успешно.

## S5. Диагностика dind (резервный сценарий, R4)

Если job `build` падает на шаге `docker build` с ошибкой демона:
1. Убрать в `.gitlab-ci.yml` блок `services: [docker:dind]` и `DOCKER_HOST`.
2. Повторить S2 — публикация должна работать через docker.sock раннера (логика `build_and_push.sh` не меняется).

## Ожидаемый итог

Все сценарии S1–S4 зелёные; S5 — только при отказе dind. После этого фича считается валидированной, образ `sdku-test-tools:<X.Y.Z>` доступен потребителям.