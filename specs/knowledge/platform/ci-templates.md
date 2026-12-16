---
id: KB-PLAT-CI-002
title: "CI-шаблоны python-qa: before_script-модули, авторизация Nexus, стенда; адаптация в sdku-test-tools"
service: platform
group: ci
source: пример реализации других тестов в пайпах/ (.add-ssh-key.yml, .add-known-hosts.yml, .create-pipconf.yml, .poetry-config.yml, .set-timezone-msk.yml, .update-nexus-cert.yml, .update-stg-cert.yml, dockerfile); sdku-test-tools/ci-templates/
requires: [KB-PLAT-CI-001]
related: [KB-PLAT-CI-003]
status: verified
---

# CI-шаблоны python-qa и их адаптация в sdku-test-tools

> `verified` (2026-12-08): перенесено из коллекции «пример реализации других
> тестов в пайпах» + сверка с `sdku-test-tools/ci-templates`. Исходники не
> изменялись. Канон для автотестов СДКУ — `sdku-test-tools/ci-templates`
> (адаптированная версия); исходные шаблоны python-qa — внешний референс.

## Шаблоны before_script (исходные, python-qa)

| Шаблон | Что делает | Переменные (CI variables) |
|---|---|---|
| `.add-ssh-key` | ssh-agent + приватный ключ в `~/.ssh/id_rsa` (chmod 600) | `SSH_PRIVATE_KEY` |
| `.add-known-hosts` | `ssh-keyscan` стенда-серверов в `known_hosts` | `SERVER_IP_DEV1..3`, `SERVER_IP_TEST1..4`, `SERVER_IP_REDIS` |
| `.create-pipconf` | `pip.conf` с индексом Nexus (base64-пароль декодируется, URL-энкодится) | `NEXUS_HOST`, `NEXUS_USER`, `NEXUS_PASSWORD` (base64) |
| `.poetry-config` | poetry → Nexus: репозиторий, сертификат, http-basic | `NEXUS_HOST`, `NEXUS_USER`, `NEXUS_PASSWORD` (base64) |
| `.set-timezone-msk` | часовой пояс `Europe/Moscow` (время логов = время стенда) | — |
| `.update-nexus-cert` | CA-сертификаты Nexus в системный trust store | `NEXUS_CERTIFICATE` |
| `.update-stg-cert` | сертификат стенда в `stg.pem` + `REQUESTS_CA_BUNDLE`/`SSL_CERT_FILE` | `STG_CERT` |

Вызов в job: `before_script: - !reference [.имя-шаблона, before_script]`.

## Dockerfile тест-раннера (образец)

`python:3.10.18-slim-bookworm` + `.deb`-пакеты ssh-инструментов (openssh-client,
libfido2 и зависимостями; порядок установки важен) + бинарник `vault` +
`pip install certifi poetry` через Nexus (креды — build secrets
`nexus_user`/`nexus_password`, CA — bind mount `cacert.pem`).

## Адаптация в `sdku-test-tools/ci-templates` (канон СДКУ)

Те же имена шаблонов, но отличия:

- авторизация единая (D65): `DOCKER_AUTH_CONFIG` (docker-config JSON) —
  креды pip/poetry извлекаются из auth-записи, вместо пар
  `BASE_DOCKER_LOGIN`/`BASE_DOCKER_PASSWORD` (base64) и `NEXUS_*`;
  список хостов — переменной `KNOWN_HOSTS_SERVERS` вместо жёстких `SERVER_IP_*`;
- обязательные переменные валидируются (отсутствие → `exit 1` с сообщением);
- вместо `pip.conf`-файла — экспорт `PIP_INDEX_URL`, `PIP_TRUSTED_HOST`
  (`PIP_TRUSTED_HOST` — временная мера до вердикта probe по CA, D65);
- каждая шапка шаблона документирована: назначение, переменные, способ вызова;
- `.update-nexus-cert` удалён (D65): вердикт по CA Nexus — за постоянным
  manual-probe-job'ом в `.gitlab-ci.yml` `sdku-test-tools`; если CA в образе
  `*-checked` нет — источник `NEXUS_CERTIFICATE` = `/data/certs/ca.pem` со стенда.

⚠️ Расхождение исходных и адаптированных шаблонов зафиксировано
(креды, механика pip) — при сверке использовать
`sdku-test-tools/ci-templates` как канон (G48, `meta/discrepancies-2026-12-08.md`;
уточнение D65 — `decisions/2026-12-15-ci-constants-and-auth.md`).