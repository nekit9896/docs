# CI-константы, имя образа и единая учётка Nexus (2026-12-15)

Статус: принято. Источник: интервью (grilling) с владельцем проекта, раунды Q1–Q6.
Область: `sdku-test-tools`, `hydro-backend-tests`, `docs`. Продолжение журнала
`2026-12-07-ci-hydro-backend-tests.md` (D49–D51); в коде цитируется как «D52».

## Контекст

Пайплайн падал на pull образа (`invalid reference format` на строке
`base-docker.artifacts.tn.tngrp.ru./python:...`), затем на guard'е
`NEXUS_CERTIFICATE`. Разбор показал: причина — битое имя образа (склейка
`${BASE_DOCKER_REPOSITORY}.${NEXUS_HOST}` при пустом/лишнем `NEXUS_HOST`),
а не отсутствие сертификата; сертификаты и авторизация — следующие слои,
разобраны отдельно. Константы «константы бэка» из деревьев деплоя — это
GitLab CI/CD Variables уровня группы/проекта + include шаблонов
`evoscada/templates/ci`, а не файлы репозиториев.

## Принятые решения (D52, единым пакетом)

| Аспект | Решение |
|---|---|
| Имена/константы | **Полные хосты, без склейки через точку**: `EVOSCADA_DOCKER_REPOSITORY`/`BASE_DOCKER_REPOSITORY` берутся из переменных группы `evoscada` (там уже полные хосты; в репозиториях не дублируются — уточнение после ревью), `NEXUS_HOST: "artifacts.tn.tngrp.ru"` — фиксированная константа YAML (только для pip/poetry URL); в `scripts/*.sh` константы — `env`-с-дефолтом (env имеет приоритет). `${РЕПОЗИТОРИЙ}.${NEXUS_HOST}` убрано везде (код, скрипты, README). Склейка породила оба сбоя: пустой `NEXUS_HOST` → `...ru./python` (invalid reference format), литерал вместо переменной → удвоенный хост (x509 mismatch; `BASE_DOCKER_REPOSITORY` и тогда уже содержал полный хост из группы). |
| Python-образ | **Канон — `python:3.12-slim-bookworm-checked`**: в `Dockerfile` ставятся `.deb`-пакеты Debian 12 — alpine физически несовместим. Спеки `specs/002-*` приведены в соответствие (бывший канон `alpine3.23-checked` отменён). |
| Учётка | **Единая учётка — `DOCKER_AUTH_CONFIG`**: единственная секретная переменная (docker-config JSON с одной учёткой Nexus) покрывает docker pull/push (пишется в `~/.docker/config.json` job-контейнера) и pip/poetry (креды извлекаются из auth-записи: base64 `user:pass`, деление по первому `:`). Пары `BASE_DOCKER_LOGIN`/`BASE_DOCKER_PASSWORD` (base64-конвенция) и `EVOSCADA_DOCKER_*_RW` как переменные CI упразднены; `docker login` в скриптах убран (CI — config.json из переменной; локально — существующий `~/.docker/config.json`). Исключение — только по факту 401 на `base-pypi` (заведение отдельной read-пары). |
| Сертификаты | **`.update-nexus-cert`/`NEXUS_CERTIFICATE` убраны из job'ов lint/test** (это и было текущее падение); вердикт по CA — за probe. `NEXUS_CERTIFICATE` опционален и нужен только для шага CA в `Dockerfile` (сборка образа тулзов); без секрета шаг пропускается. Источник CA при необходимости — `/data/certs/ca.pem` со стенда (`CA_PATH` из деплой-дерева). `PIP_TRUSTED_HOST` остаётся временной мерой до вердикта: CA в образе `*-checked` есть → убрать (полная проверка TLS); нет — оставить и зафиксировать. |
| Диагностика | **probe-job — постоянная manual-джоба** в `sdku-test-tools/.gitlab-ci.yml`: наличие переменных, ключи `auths` `DOCKER_AUTH_CONFIG` (без значений), явная TLS-проверка CA системным хранилищем образа (не через pip — `PIP_TRUSTED_HOST` замаскировал бы ответ), `poetry install` без cert-шага (заодно проверка прав учётки на `base-pypi`). Запуск только вручную. |
| Стендовые серты | **`.update-stg-cert`/`STG_CERT` — не трогаем**: отключён с обоснованием (на стендах нет свежих сертификатов, SSL-верификация в клиентах отключена — `sdku_test_tools/utils/tls.py`) до появления сертификатов стендов. |

## Отложено до фактов probe (дописать в эту запись)

1. Уровень переменных (группа `evoscada` vs проект) — смотрим, где реально живёт
   `DOCKER_AUTH_CONFIG`/`NEXUS_CERTIFICATE`.
2. Права учётки на `base-pypi`: 401 → заводим отдельную read-пару (исключение из D54).
3. CA-вердикт → финальная судьба `PIP_TRUSTED_HOST` и CA-шага в `Dockerfile`.

## Связанные изменения

- `sdku-test-tools/.gitlab-ci.yml`, `ci-templates/.create-pipconf.yml`,
  `ci-templates/.poetry-config.yml` (`.update-nexus-cert.yml` удалён),
  `scripts/docker_auth.sh` (новый), `scripts/build_and_push.sh`,
  `scripts/build_and_push_deps.sh`, `scripts/local_build_and_push.sh`,
  `Dockerfile`, `README.md`.
- `hydro-backend-tests/.gitlab-ci.yml`, `README.md`.
- `docs`: `specs/002-*` (D53, устаревание R6/R7 отмечено), `specs/knowledge/platform/ci-templates.md`.
