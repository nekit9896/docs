---
id: KB-PLAT-CI-001
title: "Пайпы автотестов python-qa (elmt/ci): стадии, джобы, запуск e2e"
service: platform
group: ci
source: пример реализации других тестов в пайпах/.gitlab-ci.yml (шапка «python-qa/.gitlab-ci.yml»); из репы автотестов .gitlab-ci.yml
requires: []
related: [KB-PLAT-CI-002, KB-PLAT-TESTOPS-001, KB-PLAT-ROADMAP-001]
status: verified
---

# Пайпы автотестов python-qa (образец CI для репозиториев тестов)

> `verified` (2026-12-08): перенесено из коллекции «пример реализации других
> тестов в пайпах» (исходники не изменялись). Это внешний образец корпоративного
> CI автотестов (проект `elmt/ci`); канон для наших пайпов — после согласования
> триггеров с разработчиками (D20). Имена и значения даны как в источнике.

## Механизм подключения

Репозиторий автотестов подключает общий пайп include-ом из проекта CI-шаблонов
и переключает набор джоб переменной `PROJECT_TYPE`:

```yaml
include:
  - project: "elmt/ci"
    ref: "python-qa-2.6.6"
    file: "python-qa/.gitlab-ci.yml"
variables:
  PROJECT_TYPE: "tests-poetry"
```

Значения `PROJECT_TYPE`: `tests-poetry` (автотесты на poetry),
`flask-poetry` (flask-приложение), `lib-pip` (библиотека на pip).

## Стадии и джобы

Стадии: `static-analysis` → `install` → `execute`.

| Джоба | Стадия | Когда | Что делает |
|---|---|---|---|
| `python lint` | static-analysis | всегда, кроме schedule | `black --check`, `isort --check-only`, `flake8 --max-line-length=120`; версии линтеров читаются из `pyproject.toml`, иначе дефолт `black==24.2.0 isort==5.13.2 flake8==6.0.0` |
| `secret detection` | static-analysis | после lint | шаблон `.secret_detection` |
| `dependency scanning` | static-analysis | после secret detection | шаблон `.dependency_scanning` |
| `install with pip` | install | только `lib-pip` | `pip install -r requirements.txt` |
| `install with poetry` | install | `flask-poetry`, `tests-poetry` | `poetry install --no-interaction --no-root`; артефакт `.venv/` на 7 дней |
| `check is library` | execute | только `lib-pip` | установка + `python main.py install` |
| `run e2e tests` | execute | `tests-poetry`: schedule — auto, иначе manual | прогон pytest (см. ниже) |
| `click redis cleanup and stop ms` | execute | manual, вне schedule, `STAND_SETUP=true` | очистка Redis и остановка МС: `poetry run python -m utils.ci.click_redis_cleanup_and_stop_ms` |

## Запуск e2e-тестов (`run e2e tests`)

- Переменные джобы: `STAND_NAME` (обязательна, иначе exit 1), `TEST_PATH`
  либо `SMOKE_PATH` (ровно одна из двух), `DESCRIPTION`.
- Команды: `poetry run pytest $TEST_PATH` либо
  `poetry run pytest tests/test_smoke.py --suites=$SMOKE_PATH`.
- Образ: `PYTHON_AUTOTEST_IMAGE` (`lds-autotests/pytest-runner:3.10.18-slim-poetry-ssh-v1.0.1`)
  — python-slim с poetry и ssh.
- Подготовка окружения в `before_script`: сертификат стенда
  (`.update-stg-cert`), ssh-ключ и known_hosts (`.add-ssh-key`, `.add-known-hosts`),
  часовой пояс MSK (`.set-timezone-msk`) — см. KB-PLAT-CI-002.
- `timeout: 12h`; артефакты: `imitator.log` на 30 дней.
- `click redis cleanup and stop ms`: переменные `STAND_SETUP`,
  `RUN_WITHOUT_TESTOPS`, `STAND_NAME`, `TU_ID` (обязательна).

## Общие переменные шаблона (`.common.gitlab-ci.yml`)

`PYTHON_DEFAULT_IMAGE` (python:3.10.13-slim), `DOCKER_IMAGE`
(docker:26.1.4-cli), `PYTHON_AUTOTEST_IMAGE`/`PYTHON_AUTOTEST_VERSION`,
`DEFAULT_PYTHON_LINTERS`, `POETRY_VIRTUALENVS_IN_PROJECT: "true"`,
`EXECUTABLE_SCRIPT: "main.py"`; секретные — `VAULT_ADDR`,
`LDS_AUTO_VAULT_ROLE`, `LDS_AUTO_VAULT_SECRET` (только имена, значения —
в CI variables проекта).