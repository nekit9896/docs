# CI-константы, имя образа и единая учётка Nexus (2026-12-15)

Статус: принято. Источник: интервью (grilling) с владельцем проекта, раунды Q1–Q6.
Область: `sdku-test-tools`, `hydro-backend-tests`, `docs`. Продолжение D-серии:
D49–D51 — `2026-12-07-ci-hydro-backend-tests.md`, D52–D64 —
`2026-12-08-agent-work-practices.md`; это решение — **D65**.

## Контекст

Пайплайн падал на pull образа (`invalid reference format` на строке
`base-docker.artifacts.tn.tngrp.ru./python:...`), затем на guard'е
`NEXUS_CERTIFICATE`. Разбор показал: причина — битое имя образа (склейка
`${BASE_DOCKER_REPOSITORY}.${NEXUS_HOST}` при пустом/лишнем `NEXUS_HOST`),
а не отсутствие сертификата; сертификаты и авторизация — следующие слои,
разобраны отдельно. Константы «константы бэка» из деревьев деплоя — это
GitLab CI/CD Variables уровня группы/проекта + include шаблонов
`evoscada/templates/ci`, а не файлы репозиториев.

## Принятые решения (D65, единым пакетом)

| Аспект | Решение |
|---|---|
| Имена/константы | **Полные хосты, без склейки через точку**: `EVOSCADA_DOCKER_REPOSITORY`/`BASE_DOCKER_REPOSITORY` берутся из переменных группы `evoscada` (там уже полные хосты; в репозиториях не дублируются — уточнение после ревью), `NEXUS_HOST: "artifacts.tn.tngrp.ru"` — фиксированная константа YAML (только для pip/poetry URL); в `scripts/*.sh` константы — `env`-с-дефолтом (env имеет приоритет). `${РЕПОЗИТОРИЙ}.${NEXUS_HOST}` убрано везде (код, скрипты, README). Склейка породила оба сбоя: пустой `NEXUS_HOST` → `...ru./python` (invalid reference format), литерал вместо переменной → удвоенный хост (x509 mismatch; `BASE_DOCKER_REPOSITORY` и тогда уже содержал полный хост из группы). |
| Python-образ | **Канон — `python:3.12-slim-bookworm-checked`**: в `Dockerfile` ставятся `.deb`-пакеты Debian 12 — alpine физически несовместим. Спеки `specs/002-*` приведены в соответствие (бывший канон `alpine3.23-checked` отменён). |
| Учётка | **Единая учётка — `DOCKER_AUTH_CONFIG`**: единственная секретная переменная (docker-config JSON с одной учёткой Nexus) покрывает docker pull/push (пишется в `~/.docker/config.json` job-контейнера) и pip/poetry (креды извлекаются из auth-записи: base64 `user:pass`, деление по первому `:`). Пары `BASE_DOCKER_LOGIN`/`BASE_DOCKER_PASSWORD` (base64-конвенция) и `EVOSCADA_DOCKER_*_RW` как переменные CI упразднены; `docker login` в скриптах убран (CI — config.json из переменной; локально — существующий `~/.docker/config.json`). Исключение — только по факту 401 на `base-pypi` (заведение отдельной read-пары). |
| Сертификаты | **`.update-nexus-cert`/`NEXUS_CERTIFICATE` удалены полностью** (это и было текущее падение); CA ставит шаблон `.add-nexus-ca.yml` из file-переменных `TRANSNEFT_CA_CHAIN` / `CERTIFICATE_TN_GLOBAL` / `SUB_CERTIFICATE_TN` (уже заведены в GitLab). Шаг CA в `Dockerfile` питается теми же переменными (секрет `nexus_certificate`). `PIP_TRUSTED_HOST` удалён — полная проверка TLS ||
| Диагностика | **probe-job — постоянная manual-джоба** в `sdku-test-tools/.gitlab-ci.yml`: наличие переменных, ключи `auths` `DOCKER_AUTH_CONFIG` (без значений), явная TLS-проверка CA системным хранилищем образа (не через pip — `PIP_TRUSTED_HOST` замаскировал бы ответ), `poetry install` без cert-шага (заодно проверка прав учётки на `base-pypi`). Запуск только вручную. |
| Стендовые серты | **`.update-stg-cert`/`STG_CERT` — не трогаем**: отключён с обоснованием (на стендах нет свежих сертификатов, SSL-верификация в клиентах отключена — `sdku_test_tools/utils/tls.py`) до появления сертификатов стендов. |

## Итоги probe (первый прогон, 2026-12-15)

| Вопрос | Вердикт |
|---|---|
| Уровень переменных | `EVOSCADA_DOCKER_REPOSITORY`/`BASE_DOCKER_REPOSITORY` — переменные **группы `evoscada`** (полные хосты), `DOCKER_AUTH_CONFIG` — доступна проекту; в YAML репозиториев хосты не дублируются (уточнение D65) |
| Ключи `auths` | `evoscada-docker.artifacts.tn.tngrp.ru`, `base-docker.artifacts.tn.tngrp.ru` — оба реестра покрыты одной учёткой |
| CA в образе `*-checked` | **НЕТ** (`unable to get local issuer certificate`) — poetry без CA не работает |
| Права учётки на `base-pypi` | lint упал с `from versions: none` **без** SSL-ошибок и без 401 в логе pip — индекс отдал 200 без версий |

## Итоги probe (второй прогон, 2026-12-15) — уточнения

| Вопрос | Вердикт |
|---|---|
| CA из TLS-хендшейка | **Не работает как единственный источник**: хендшейк отдал 1 сертификат (листовой), его добавления недостаточно — OpenSSL строит цепочку до самоподписанного корня. Шаблон дополнен дозагрузкой issuer'ов по AIA и явной проверкой доверия в конце; если AIA не даст корень — нужен `NEXUS_CERTIFICATE` (`/data/certs/ca.pem` со стенда) |
| `from versions: none` при выключенном TLS | Подтверждено, что это **не сертификаты**: lint (где `PIP_TRUSTED_HOST` обходил TLS) даёт то же пустое «from versions: none» без сетевых ошибок. Значит Nexus отвечает 200, но без версий пакета. Шаг 5 probe переведён на непроверяемый TLS и сравнивает: пакет/корневой индекс, с авторизацией/без, content-type и href'ы ответа |

## Итоги probe (третий прогон, 2026-12-15) — финальные вердикты

| Вопрос | Вердикт |
|---|---|
| CA — финал | **CA нужен, но заводить его не требуется.** В GitLab уже есть file-переменные с CA-цепочкой Transneft: `TRANSNEFT_CA_CHAIN` (цепочка), `CERTIFICATE_TN_GLOBAL` (корень JSCTransNeftGlobal), `SUB_CERTIFICATE_TN` (промежуточный JSCTransNeft); тип file — значение переменной это путь к файлу с PEM. Шаблон `.add-nexus-ca.yml` ставит их в trust store; `NEXUS_CERTIFICATE` остаётся запасным вариантом (PEM текстом). Стендовый `/data/certs/ca.pem` и задача девопсам больше не нужны |
| `base-pypi` — финал | **Учётка `DOCKER_AUTH_CONFIG` без прав на `base-pypi`**: `401` анонимно → `403` с авторизацией (учётка принята, доступ запрещён). «from versions: none» в lint — pip молча подавляет 401/403 на индексах. Доступ к docker-репозиториям у той же учётки есть (pull образов работает) |
| Обход `PIP_TRUSTED_HOST` | Больше не маскирует картину: диагностика шага 5 probe идёт на непроверяемом TLS и различает права/прокси/логин |

## Действия (за человеком/админами)

1. **Проверить доступность CA-переменных** (probe, шаг 1): `TRANSNEFT_CA_CHAIN` /
   `CERTIFICATE_TN_GLOBAL` / `SUB_CERTIFICATE_TN` должны быть видны проектам
   (уровень группы/проекта — на усмотрение админов; file-тип). Если probe
   показывает «НЕ задана» — задача админам: расшарить их на группу `evoscada`.
2. **Права на `base-pypi`** — на выбор: (а) попросить админов Nexus выдать учётке из `DOCKER_AUTH_CONFIG` роль чтения `base-pypi` (предпочтительно: ничего не меняем в коде, D65 остаётся «одна учётка на всё»); (б) если политически нельзя — отдельная read-пара (исключение D65: заведение `BASE_PIPY_LOGIN`/`BASE_PIPY_PASSWORD` + правка `.create-pipconf.yml`).

## Финал (2026-12-15)

CA закрыт file-переменными Transneft: `.add-nexus-ca.yml` ставит их в trust
store, `NEXUS_CERTIFICATE` удалён отовсюду (шаблон, скрипты, Dockerfile-комментарии,
README, спеки). `PIP_TRUSTED_HOST` удалён из `.create-pipconf.yml` — полная
проверка TLS. Исторические вердикты probe выше сохранены как есть.

## Связанные изменения

- `sdku-test-tools/.gitlab-ci.yml`, `ci-templates/.create-pipconf.yml`,
  `ci-templates/.poetry-config.yml` (`.update-nexus-cert.yml` удалён),
  `scripts/docker_auth.sh` (новый), `scripts/build_and_push.sh`,
  `scripts/build_and_push_deps.sh`, `scripts/local_build_and_push.sh`,
  `Dockerfile`, `README.md`.
- `hydro-backend-tests/.gitlab-ci.yml`, `README.md`.
- `docs`: `specs/002-*` (D53, устаревание R6/R7 отмечено), `specs/knowledge/platform/ci-templates.md`.
