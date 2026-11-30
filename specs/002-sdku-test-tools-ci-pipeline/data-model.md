# Data Model: Поставка инструментов sdku-test-tools (Phase 1)

**Date**: 2026-11-30 | **Spec**: [spec.md](./spec.md) | **Research**: [research.md](./research.md)

Пайплайн не держит постоянных данных; «модель» — сущности поставки и правила их связей (см. Key Entities в спеке).

## Сущности

### 1. ReleaseVersion (версия релиза)

| Поле | Тип | Правило | Источник |
|---|---|---|---|
| `version` | string | regex `^\d+\.\d+\.\d+$` (X.Y.Z, без `v`/суффиксов) | git-тег (`CI_COMMIT_TAG`) |
| `manifest_version` | string | semver; сравнивается с `version` (мягкий guard) | `pyproject.toml` `[project].version` |
| `commit_sha` | string | полный SHA коммита тега | git (`CI_COMMIT_SHA`) |

**Инварианты**:
- `version` неизменяема после публикации (повторный выпуск — новый номер).
- Имя тега Docker-образа всегда равно `version` (детерминизм, FR-007).
- `manifest_version != version` → warning, состояние релиза не блокируется (FR-005).

**Переходы**: `draft` (нет тега) → `tagged` (тег создан, пайплайн запущен) → `published` (образ в Nexus) → `consumed` (подхвачен репозиторием автотестов).

### 2. DockerImageRef (ссылка на образ)

| Поле | Тип | Правило | Пример |
|---|---|---|---|
| `registry` | string | хост корпоративного реестра (`EVOSCADA_DOCKER_REPOSITORY`) | `evoscada-docker.artifacts...ru` |
| `repository` | string | константа `sdku-test-tools` | `sdku-test-tools` |
| `tag` | string | = `ReleaseVersion.version` | `0.2.0` |

**Сборка ссылки**: `${registry}/${repository}:${tag}` → `evoscada-docker.artifacts...ru/sdku-test-tools:0.2.0`.
**Инварианты**: публикация только по валидной `version` (FR-003); полная ссылка выводится в лог job'а (FR-007).

### 3. CiSecrets / CiVariables (переменные CI)

| Переменная | Назначение | Тип | Источник |
|---|---|---|---|
| `EVOSCADA_DOCKER_LOGIN_RW` | логин Nexus (docker login + pip/poetry auth) | secret | существующая CI variable (группа) |
| `EVOSCADA_DOCKER_PASSWORD_RW` | пароль Nexus | secret | существующая CI variable (группа) |
| `EVOSCADA_DOCKER_REPOSITORY` | хост Docker Registry | config | дефолт в YAML (канон бэка) |
| `DOCKER_BUILD_IMAGE` | образ для docker-сборки | config | дефолт `.../docker:20.10.17-evoscada` |
| `PYTHON_IMAGE` | базовый python-образ lint/test и `BASE_IMAGE` | config | дефолт `base-docker.artifacts...ru/python:3.12-alpine3.23-checked` |

**Инварианты**: секреты существуют только как masked CI variables; передаются в сборку только BuildKit `--secret`; не попадают в слои/`docker history`/логи (FR-006, SC-005).

### 4. ConsumerPin (фиксация версии у потребителя)

| Поле | Тип | Правило |
|---|---|---|
| `SDKU_TEST_TOOLS_TAG` | string | значение = `ReleaseVersion.version`; одно место правки в `.gitlab-ci.yml` потребителя |
| override | string | передаётся при ручном запуске пайплайна; имеет приоритет над значением из файла (FR-011) |

**Связь**: `ConsumerPin` указывает на `DockerImageRef.tag`; смена одного значения переключает версию инструментов (SC-004).

## Правила валидации (из требований)

| Правило | Источник | Поведение при нарушении |
|---|---|---|
| Тег строго `^\d+\.\d+\.\d+$` | FR-003 | job публикации не запускается |
| `manifest_version == version` | FR-005 | warning, сборка продолжается |
| Секреты только из CI variables | FR-006 | нарушение — блокер ревью (SC-005) |
| Образ доступен по точному адресу версии | FR-007/SC-003 | проверяется `docker pull` в quickstart |

## Состояния сборки (job `build`)

`guard` (сверка версий) → `build` (docker build с секретами) → `push` (docker push) → `report` (печать `DockerImageRef` в лог). Ошибка на любом шаге — job падает до публикации частичного результата.