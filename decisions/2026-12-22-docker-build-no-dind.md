# Сборка образа без dind: docker:20.10.17-evoscada-newcerts (2026-12-22)

Статус: принято. Источник: проверка Nexus владельцем перед сборкой образа.
Авторы: владелец проекта и агент DeepSeek Harness (соавтор). Область:
`sdku-test-tools`. Продолжение D-серии (последняя — D99).

## Контекст

В спеке 002 (R4) механика сборки была зафиксирована как предположение:
dind-модель с сервисом `docker:20.10.17-dind-evoscada`, а резервом —
docker.sock раннера. Проверка корпоративного Nexus показала: dind-образа
нет; есть `docker:20.10.17-evoscada` и более свежий
`docker:20.10.17-evoscada-newcerts`. В корпоративных CI-примерах
`DOCKER_BUILD_IMAGE` используется как образ джобы, а `docker build`
выполняется напрямую без `services`, т.е. через Docker-демон раннера.

## Принятые решения

| # | Решение |
|---|---|
| D100 | **Сборка образа `sdku-test-tools` — через Docker-демон раннера (docker.sock), без dind-сервиса.** `DOCKER_BUILD_IMAGE` = `${EVOSCADA_DOCKER_REPOSITORY}/docker:20.10.17-evoscada-newcerts` (более свежий тег с обновлёнными сертификатами), переменная `DOCKER_DIND_IMAGE` удалена, из джобы `build_and_push` убраны `services` и `DOCKER_HOST`/`DOCKER_TLS_CERTDIR`; `DOCKER_BUILDKIT=1` сохранён (нужен для `docker build --secret`). Логика `scripts/build_and_push.sh` не меняется. Если раннер не предоставит Docker-демон и сборка упадёт, вернуться к механике сборки отдельной задачей. |

## Затронутые файлы

- `sdku-test-tools/.gitlab-ci.yml`
- `sdku-test-tools/README.md`
