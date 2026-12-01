# Contract: Поставка образа sdku-test-tools (Phase 1)

**Date**: 2026-11-30 | **Охват**: интерфейсы между `sdku-test-tools` (поставщик), Nexus (реестр) и репозиториями автотестов (потребители).

## C1. Контракт образа (поставщик ↔ Nexus ↔ потребители)

**Ссылка на образ**: `${EVOSCADA_DOCKER_REPOSITORY}/sdku-test-tools:<X.Y.Z>`

| Элемент | Формат | Пример |
|---|---|---|
| registry | хост корпоративного реестра | `evoscada-docker.artifacts...ru` |
| repository | `sdku-test-tools` (константа) | `sdku-test-tools` |
| tag | `^\d+\.\d+\.\d+$` = git-тег релиза | `0.2.0` |

**Гарантии поставщика**:
- G1: после зелёного job'а публикации образ доступен по полной ссылке (`docker pull` успешен).
- G2: тег детерминирован = git-тег; полная ссылка печатается в логе job'а публикации.
- G3: теги неизменяемы: повторная публикация того же тега не поддерживается (только новый номер версии).
- G4: в образе есть python 3.12, установленные по `poetry.lock` зависимости, пакет `sdku_test_tools` (импортабелен) и pytest.

**Обязательства потребителя**:
- P1: фиксировать версию одним значением `SDKU_TEST_TOOLS_TAG` в `variables:` своего `.gitlab-ci.yml`.
- P2: использовать образ через `image: ${EVOSCADA_DOCKER_REPOSITORY}/sdku-test-tools:${SDKU_TEST_TOOLS_TAG}` (либо полный литерал ссылки с тегом).
- P3: для кастомного запуска переопределять `SDKU_TEST_TOOLS_TAG` при запуске пайплайна (Run pipeline / API), не меняя файлы.

**Пример для потребителя** (`.gitlab-ci.yml` репозитория автотестов):

```yaml
variables:
  SDKU_TEST_TOOLS_TAG: "0.2.0"   # ← одно место правки версии инструментов

autotests:
  image: evoscada-docker.artifacts...ru/sdku-test-tools:${SDKU_TEST_TOOLS_TAG}
  script:
    - pytest <suite> -q
```

## C2. CLI-контракт `scripts/build_and_push.sh`

**Вызов**: `scripts/build_and_push.sh <X.Y.Z>` (из корня `sdku-test-tools`).

**Входные переменные окружения** (в CI — GitLab CI variables; локально — экспорт):

| Переменная | Назначение | Обязательна |
|---|---|---|
| `EVOSCADA_DOCKER_REPOSITORY` | хост Docker Registry Nexus | да |
| `EVOSCADA_DOCKER_LOGIN_RW` | логин Docker Registry (docker login/push) | да |
| `EVOSCADA_DOCKER_PASSWORD_RW` | пароль Docker Registry | да |
| `NEXUS_PYPI_URL` | URL pip/poetry-прокси Nexus (без кредов в URL) | да |
| `NEXUS_USER` | логин pip/poetry-прокси | да |
| `NEXUS_PASSWORD` | пароль прокси **в base64** (раскодируется в скрипте) | да |
| `DOCKER_BUILDKIT` | `1` (секреты сборки) | да (устанавливается job'ом) |

**Выход**: `0` и строка `==> готово: <полная ссылка образа>` в stdout; ненулевой код при ошибке входа/сборки/публикации (частичный результат не публикуется).

**Побочные эффекты**: `docker login` (креды в `~/.docker/config.json` job-контейнера), `docker build`, `docker push`. Секреты передаются в сборку только через `docker build --secret` (не через `--build-arg`).

## C3. Контракт CI-переменных (окружение job'ов)

| Переменная | Тип | Дефолт в YAML | Назначение |
|---|---|---|---|
| `EVOSCADA_DOCKER_REPOSITORY` | config | `evoscada-docker.artifacts...ru` | реестр публикации |
| `DOCKER_BUILD_IMAGE` | config | `evoscada-docker.artifacts...ru/docker:20.10.17-evoscada` | образ job'а сборки |
| `DOCKER_DIND_IMAGE` | config | `evoscada-docker.artifacts...ru/docker:20.10.17-dind-evoscada` | dind-сервис (имя уточнить) |
| `PYTHON_IMAGE` | config | `base-docker.artifacts...ru/python:3.12-alpine3.23-checked` | образ lint/test; `BASE_IMAGE` Dockerfile |
| `EVOSCADA_DOCKER_LOGIN_RW` | secret (masked) | — | docker login/push |
| `EVOSCADA_DOCKER_PASSWORD_RW` | secret (masked) | — | docker login/push |
| `NEXUS_PYPI_URL` | config | — | URL pip/poetry-прокси |
| `NEXUS_USER` | secret (masked) | — | логин pip/poetry-прокси |
| `NEXUS_PASSWORD` | secret (masked) | — | пароль прокси в base64 |

Креды гибридные (решение 2026-11-30 по эталону python-qa): pip/poetry — `NEXUS_*`,
docker push — `EVOSCADA_DOCKER_*_RW`. Секреты существуют только как masked CI
variables уровня группы/проекта; в файлах репозитория и слоях образа отсутствуют (FR-006).

## C4. Контракт триггеров пайплайна (поведение)

| Событие | `lint` | `test` | `build` | `scan` |
|---|---|---|---|---|
| MR / push в ветку | ✅ | ✅ | ❌ | ❌ (зарезервирована) |
| Тег `X.Y.Z` | ✅ | ✅ | ✅ | ❌ (зарезервирована) |
| Тег неверного формата | ✅ | ✅ | ❌ | ❌ |

Нарушение формата тега = отсутствие job'а публикации (не ошибка пайплайна качества).