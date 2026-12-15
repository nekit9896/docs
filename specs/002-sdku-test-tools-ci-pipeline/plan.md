# Implementation Plan: Пайплайн сборки sdku-test-tools с проверками качества кода

**Branch**: `new_deploy_data` | **Date**: 2026-11-30 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-sdku-test-tools-ci-pipeline/spec.md`

## Summary

Пайплайн GitLab CI для репозитория `sdku-test-tools`: проверки качества (black/isort/flake8 + pytest) на MR и ветках/мастере; на версионных тегах `X.Y.Z` — сборка Docker-образа `evoscada-docker.artifacts...ru/sdku-test-tools:<X.Y.Z>` (dind + BuildKit) и публикация в Nexus. Итоговый тег детерминирован (= git-тег); репозитории автотестов фиксируют его одним значением `SDKU_TEST_TOOLS_TAG` в своём `.gitlab-ci.yml` и могут переопределить при ручном запуске. Секреты — только из существующих GitLab CI variables; в слои образа не попадают (BuildKit `--secret`).

## Technical Context

**Language/Version**: Python 3.12 (`requires-python` в `pyproject.toml`); скрипты — Bash; оркестрация — GitLab CI (YAML).

**Primary Dependencies**: poetry 2.x (установка зависимостей по `poetry.lock`), black / isort / flake8 / pytest (уже в `pyproject.toml`); Docker + BuildKit (сборка образа); корпоративный Nexus (Docker Registry + pip/poetry-прокси).

**Storage**: N/A (хранилище артефактов — Nexus Docker Registry; локального состояния пайплайн не держит).

**Testing**: pytest — юнит-тесты `sdku-test-tools/tests/`; валидация пайплайна — сценариями `quickstart.md` (запуск из CI).

**Target Platform**: Linux-контейнеры (база `base-docker.artifacts...ru/python:3.12-slim-bookworm-checked`), GitLab CI runner `scada-main-runner`.

**Project Type**: библиотека инструментов + инфраструктура сборки (CI/CD); изменения — в репозитории `sdku-test-tools` (отдельный git-репозиторий), планирование — в `docs/specs/002-*`.

**Performance Goals**: пайплайн качества на MR — до 10 минут (SC-006); сборка образа — разовая на релиз, время не критично.

**Constraints**: секреты — только GitLab CI variables (FR-006); никаких Docker Hub/внешних реестров — только корпоративные (`base-docker`, `evoscada-docker`); теги `X.Y.Z` неизменяемы; пароли не попадают в слои/`docker history`/логи.

**Scale/Scope**: 3 изменяемых файла в `sdku-test-tools` (`.gitlab-ci.yml`, `Dockerfile`, `scripts/build_and_push.sh`); потребители — будущие репозитории автотестов (контракт в `contracts/`).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` — незаполненный шаблон → формальные гейты отсутствуют. Фактические правила проекта — `.clinerules/02-code-quality.mdc`, `.clinerules/04-testing-policy.mdc`:

| Правило (`.clinerules`) | Соответствие дизайна |
|---|---|
| Линт-джоба (`black --check`, `isort --check`, `flake8`) на каждый MR | ✅ FR-001, стадия `lint` |
| Форматирование/линт — black, isort, flake8 (конфиги в корне репо) | ✅ используются существующие `.flake8`, `[tool.black]`, `[tool.isort]` |
| Версии зависимостей — в `pyproject.toml`/`poetry.lock`; сборка из Nexus | ✅ установка по `poetry.lock`, кеш по его хешу |
| Секреты — только конфигурация, не код; не выводить в логи | ✅ FR-006, BuildKit `--secret`, masked CI variables |
| Тесты запускаются из CI (GitLab, `evoscada`) | ✅ стадия `test` |
| Python 3.12 | ✅ базовый образ python:3.12-* |

Нарушений нет. **Post-design re-check** (после Phase 1): артефакты design не вводят новых зависимостей и секретов — гейты пройдены повторно.

## Project Structure

### Documentation (this feature)

```text
specs/002-sdku-test-tools-ci-pipeline/
├── plan.md              # Этот файл (/speckit.plan)
├── research.md          # Phase 0: решения гриллинга, рационал, альтернативы
├── data-model.md        # Phase 1: сущности поставки (версия, образ, переменные)
├── quickstart.md        # Phase 1: сценарии валидации end-to-end
├── contracts/
│   └── image-delivery-contract.md  # Phase 1: контракт образа и потребления
└── tasks.md             # Phase 2 (/speckit.tasks) — создаётся следующей командой
```

### Source Code (репозиторий `sdku-test-tools`, корень)

```text
sdku-test-tools/
├── .gitlab-ci.yml               # ПЕРЕПИСАТЬ: стадии lint/test/build(/scan), rules, кеш
├── Dockerfile                   # ПЕРЕПИСАТЬ: база из base-docker, BuildKit secrets, конвенции
├── scripts/
│   └── build_and_push.sh        # ПЕРЕПИСАТЬ: имя sdku-test-tools, канон переменных, secrets
├── pyproject.toml               # БЕЗ ИЗМЕНЕНИЙ (версия — мягкий guard)
├── poetry.lock                  # БЕЗ ИЗМЕНЕНИЙ (ключ кеша CI)
└── sdku_test_tools/ tests/      # БЕЗ ИЗМЕНЕНИЙ
```

**Structure Decision**: изменения изолированы в трёх файлах корня `sdku-test-tools`; код библиотеки и тесты не затрагиваются. Планировочные артефакты живут в `docs/specs/002-sdku-test-tools-ci-pipeline/` (согласно конвенции speckit и D10).

## Complexity Tracking

Нарушений конституции/гейтов нет — таблица не заполняется.