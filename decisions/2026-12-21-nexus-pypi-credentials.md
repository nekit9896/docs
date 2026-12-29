# Раздельные учётки Nexus: MVN_REPO_* для PyPI, DOCKER_AUTH_CONFIG для Docker (2026-12-21)

Статус: принято. Источник: уточнение владельца. Авторы: владелец проекта и
агент DeepSeek Harness (соавтор). Область: `sdku-test-tools` (сборка образа и
CI). Продолжение D-серии (последняя — D96).

## Контекст

По D65 была принята единая учётка `DOCKER_AUTH_CONFIG` (docker-config JSON) на
все операции Nexus: docker pull/push и pip/poetry. Probe 2026-12-15 показал,
что у этой учётки нет прав на PyPI-репозиторий Nexus `group-base-pypi`
(401 анонимно → 403 с авторизацией; ранее в конфигурациях использовался
`base-pypi`),
поэтому `poetry install`/`pip install` в CI и при сборке образа не работают.
Администраторы выдали отдельную учётку на все `base-*` и `group-base-*`
репозитории Nexus: переменные CI `MVN_REPO_USER` и `MVN_REPO_PASSWORD`.

## Принятые решения

| # | Решение |
|---|---|
| D97 | **Разделение учёток Nexus.** `MVN_REPO_USER` / `MVN_REPO_PASSWORD` (сырые masked CI variables; base64 не декодируем — формат проверяем первым прогоном) используются только для pip/poetry: `.create-pipconf.yml` (экспортирует `NEXUS_USER`/`NEXUS_PASSWORD` из MVN-переменных), poetry-джобы CI и сборка образа (BuildKit-секреты `mvn_repo_user`/`mvn_repo_password` в `Dockerfile`, `scripts/build_and_push.sh`, `scripts/local_build_and_push.sh`). `DOCKER_AUTH_CONFIG` остаётся только для docker pull/push (в CI — `~/.docker/config.json`; локально — существующий config.json). PyPI-репозиторий — `group-base-pypi` (замена `base-pypi` → `group-base-pypi` во всех наших конфигурациях); Poetry 2.5.1 требует `poetry source add --priority=primary` (значение `default` удалено — было падение `'DEFAULT'`/exit 1); `NEXUS_HOST` и остальные константы не меняются; в `probe` добавляется проверка наличия MVN-переменных; локальные build-скрипты требуют `MVN_REPO_USER`/`MVN_REPO_PASSWORD` в окружении. Частично пересматривает D65 («одна учётка на всё»). Если сырое значение `MVN_REPO_PASSWORD` не подойдёт — вернуться к вопросу декодирования (base64) отдельной правкой. |

## Затронутые файлы

- `sdku-test-tools/ci-templates/.create-pipconf.yml`
- `sdku-test-tools/Dockerfile`
- `sdku-test-tools/scripts/build_and_push.sh`, `scripts/local_build_and_push.sh`,
  `scripts/docker_auth.sh`
- `sdku-test-tools/.gitlab-ci.yml`, `sdku-test-tools/README.md`
- `hydro-backend-tests` не меняется (там только pull образа тулзов по
  `DOCKER_AUTH_CONFIG`).
