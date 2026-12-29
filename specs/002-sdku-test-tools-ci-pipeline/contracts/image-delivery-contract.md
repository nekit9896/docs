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
| `DOCKER_AUTH_CONFIG` | docker-config JSON с учёткой Nexus: docker pull/push (кладётся в `~/.docker/config.json`) и креды pip/poetry (извлечение из auth-записи) | да (в CI); локально — существующий `~/.docker/config.json` |
| `TRANSNEFT_CA_CHAIN` / `CERTIFICATE_TN_GLOBAL` / `SUB_CERTIFICATE_TN` | file-переменные с CA-цепочкой Transneft (путь к файлу с PEM) — для шага CA в `Dockerfile` | да (уже заведены в GitLab) |
| `DOCKER_BUILDKIT` | `1` (секреты сборки) | да (устанавливается job'ом) |

**Выход**: `0` и строка `==> готово: <полная ссылка образа>` в stdout; ненулевой код при ошибке входа/сборки/публикации (частичный результат не публикуется).

**Побочные эффекты**: запись `DOCKER_AUTH_CONFIG` в `~/.docker/config.json` job-контейнера, `docker build`, `docker push`. Секреты передаются в сборку только через `docker build --secret` (не через `--build-arg`).

## C3. Контракт CI-переменных (окружение job'ов)

| Переменная | Тип | Дефолт в YAML | Назначение |
|---|---|---|---|
| `EVOSCADA_DOCKER_REPOSITORY` | config | `evoscada-docker.artifacts...ru` (полный хост) | реестр публикации |
| `DOCKER_BUILD_IMAGE` | config | `evoscada-docker.artifacts...ru/docker:20.10.17-evoscada` | образ job'а сборки |
| `DOCKER_DIND_IMAGE` | config | `evoscada-docker.artifacts...ru/docker:20.10.17-dind-evoscada` | dind-сервис (имя уточнить) |
| `PYTHON_IMAGE` | config | `base-docker.artifacts...ru/python:3.12-slim-bookworm-checked` | образ lint/test; `BASE_IMAGE` Dockerfile |
| `DOCKER_AUTH_CONFIG` | secret (masked) | — | docker-config JSON: pull/push образов + креды pip/poetry (одна учётка на всё - D65) |
| `TRANSNEFT_CA_CHAIN` / `CERTIFICATE_TN_GLOBAL` / `SUB_CERTIFICATE_TN` | file | — | CA-цепочка Transneft (путь к файлу с PEM) для шага в `Dockerfile`; уже заведены в GitLab |

Учётка одна (решение D65): `DOCKER_AUTH_CONFIG` покрывает docker pull/push и
pip/poetry (креды извлекаются из auth-записи). Секреты существуют только как
masked CI variables уровня группы/проекта; в файлах репозитория и слоях образа
отсутствуют (FR-006).

## C4. Контракт триггеров пайплайна (поведение)

| Событие | `lint` | `test` | `build` | `scan` |
|---|---|---|---|---|
| MR / push в ветку | ✅ | ✅ | ❌ | ❌ (зарезервирована) |
| Тег `X.Y.Z` | ✅ | ✅ | ✅ | ❌ (зарезервирована) |
| Тег неверного формата | ✅ | ✅ | ❌ | ❌ |

Нарушение формата тега = отсутствие job'а публикации (не ошибка пайплайна качества).