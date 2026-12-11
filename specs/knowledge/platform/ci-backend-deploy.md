---
id: KB-PLAT-CI-003
title: "Пайпы и деплой бэкенда EVOSCADA: базовые шаблоны ci/base, джобы деплоя, compose-файлы сервисов"
service: platform
group: ci
source: файлы пайпов бэка из разных репозиториев проекта evoscada/ (readme.md, readme про докер.md, .project_config.yml, .variables.yml, .base-compose.yml, .gitlab-ci.yml, .gitlab-ci-deploy-hydro-calculation.yml, deploy.yml, hydro-calculation.yml, примеры джобы деплоя)
requires: []
related: [KB-PLAT-CI-001, KB-PLAT-C4-001, KB-CALC-CONFIG-001, KB-CALC-TESTSTAND-001]
status: verified
---

# Пайпы и деплой бэкенда EVOSCADA (контекст стенда)

> `verified` (2026-12-08): перенесено из коллекции «файлы пайпов бэка из
> разных репозиториев проекта evoscada». Исходники не изменялись. ⚠️ В
> исходниках есть реальные адреса, IP и значения секретов (`.env` — 167
> непустых значений; `примеры джобы деплоя` — реальный лог CI): в этом
> фрагменте только имена и плейсхолдеры (D3). Назначение — контекст стенда
> для автотестов (как сервисы деплоются и где живут), не инструкция по деплою.

## Базовые шаблоны GitLab CI (`ci/base/`, проект `evoscada/templates/ci`)

| Файл | Содержание |
|---|---|
| `.variables.yml` | глобальные переменные: `SCADA_GITLAB_RUNNER` (тег runner), `EVOSCADA_DOCKER_REPOSITORY`, `BASE_DOCKER_REPOSITORY`, `DOCKER_BUILD_IMAGE`, `TEST_IMAGE`, `LINT_IMAGE`, `REGEX_RELEASE_VERSION` (`v1.2.3`), `REGEX_RELEASE_BRANCH` (`release/*`), `DEFAULT_FORMAT_DOCKER_NAME` = `<repo>/<artifact>:<version>-<os>-<commit-sha>` |
| `.default.yml` | общие настройки job: `retry: 2`, `timeout: 60m`, `interruptible: true`, тег runner; артефакты `.artifacts-short` (1 день) |
| `.rules.yml` | шаблоны правил: `release-tag` (только релизные теги), `security-scan` (main/релизные ветки/теги) |
| `.cache.yml` | кэши технологий: `.cache-maven`, `.cache-maven-pull`, `.cache-npm`, `.cache-pnpm` |

Секреты — только в CI/CD Variables, пин образов обязателен.

## Деплой сервиса

- Джоба деплоя (пример `hydro-calculation`):
  `deploy-hydro-calculation->SDKU-TNSV` → `extends: .base_deploy`,
  переменные `APPLICATION: hydro-calculation`, `SERVERS: $SERVER_4 $SERVER_5`
  (переменные серверов — из `.project_config.yml`/`.env`, значения — плейсхолдеры).
- Лог CI-джобы («примеры джобы деплоя»): образ `alpine:*-mgmt-evoscada`,
  авторизация в Vault по approle (role-id/secret-id, роль — имя сервиса),
  `docker login` к реестру, ssh к серверам деплоя.

## Compose-файл сервиса (пример `hydro-calculation.yml`)

- Сеть `scada_app_network`; образ
  `<EVOSCADA_DOCKER_REPOSITORY>/hydro-calculation:<version>-<short-sha>-redos`;
  запуск `java -jar hydro-calculation.jar`, не-root `1000:1000`.
- Порты: `10421` (HTTP), `10422` (consensus-сервис, `EVO_SERVICES_CONSENSUS_SERVICE_*`).
- Healthcheck: `curl http://localhost:10421/actuator/health | grep UP`
  (30s/15s, 10 попыток).
- Ключевые env: `EVO_MANAGER_APP_ID`, `CSPA_TOPICS: ${HYDRO_TOPIC}`,
  `TAG_METADATA_TOPIC: ${REDIS_METADATA_TOPIC}`, `ALARM_SERVICE_URL`,
  `ALARM_TOPIC`, `DB_CONNECTION_STRING` (ClickHouse, ssl), Kafka/Redis SSL
  (keystore/truststore пароли), `JAVA_OPTS: -Xmx2048m`,
  `TN_SCADA_METADATA_LOAD_PROJECTS` / `TN_SCADA_METADATA_TARGET_PROJECT`.
- Тома: сертификаты (`cacerts`, `ca.pem`, `keystore.jks`), планы
  `/usr/var/hydrocalcPlans`; лимит памяти 8G.

## Переменные окружения стенда (`.env` — только имена)

Группы ключей (значения в исходнике, в документацию не переносятся):
серверы стенда (`SERVER_*`, `SERVER_IP_*`, `CLUSTER_IP`), Postgres
(`POSTGRES_*`: host/port/url/пользователи/БД scada|alarms|audit|userpreferences),
Kafka (`KAFKA_SERVERS*`, `KAFKA_SCHEMA_REGISTRY_URL*`, топики `MAIN_TOPIC`,
`MAIN_TOPIC_COMPACT`, `ALARM_TOPIC`, `ALARM_TOPIC_COMPACT`, `HYDRO_TOPIC`,
`HYDRO_TOPIC_COMPACT`, keystore/truststore пароли, таймауты producer/
consumer/streams), Redis (`REDIS_SERVERS*`, `REDIS_METADATA_TOPIC`,
`REDIS_ALERT_CLASS_TOPIC`, `REDIS_ALERT_HANDLER_TOPIC`, SSL-пароли),
ZooKeeper (`ZOO_SERVER_1..4`), ClickHouse (`CLICKHOUSE_IMAGE`,
`CLICKHOUSE_URL`, `CLICKHOUSE_SSL_URL`, `CLICKHOUSE_SERVER_1..3`), URL
сервисов (`HMI_FRONTEND_URL`, `HMI_BACKEND_URL`, `HMI_BACKEND_URL_WS`,
`ALARM_SERVICE_URL`, `ALARM_SERVICE_HYDRO_URL`, `ALARM_VIEW_SERVICE_URL`,
`DATA_MANAGER_URL_ROOT`, `NGINX_URL`, `USER_PREFERENCES_URL_ROOT`,
`REDU_SERVER_URL`), Keycloak (`KC_URL`, `KC_REALM`, `KC_SERVICE_*`), порты
сервисов и consensus-портов.

## Docker-стандарты («readme про докер»)

Универсальные параметризованные Dockerfile (без сервис-специфики; всё
специфичное — через `--build-arg`); порядок секций: `ARG` → `FROM` →
`ENV` (с дефолтами через `ARG`, например `JAVA_OPTS`) → `WORKDIR` → `COPY`
→ `EXPOSE` → `ENTRYPOINT` (не-root, `JAVA_OPTS` обязателен в команде
запуска); два подхода: сборка jar на раннере + упаковка, либо multi-stage
сборка внутри Docker.