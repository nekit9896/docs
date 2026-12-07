# CI hydro-backend-tests: линт и smoke в образе тулзов (2026-12-07)

Статус: принято. Источник: интервью (grilling) с владельцем проекта, раунды Q1–Q12.
Область: `hydro-backend-tests`, `docs` (проект `evoscada`). Продолжение журналов
`2026-11-19-hmi-client-contract.md` (D38–D44) и `2026-11-25-hmi-backend-source-of-truth.md`
(D45–D48); в коде цитируется как «решение D-2026-12-07».

## Контекст

Реализация `sdku-test-tools` готова (D41: Docker-only доставка, CI тулзов
собирает и публикует образ). Настраиваем GitLab CI репозитория
`hydro-backend-tests` для переиспользования инструментов: стягивание образа
тулзов и линтеры. Мержим в Bitbucket, GitLab — зеркало + CI (D9). Образ
`sdku-test-tools:0.1.0` на момент решения ещё не опубликован (ждём доступа
к Nexus) — публикация `scripts/build_and_push.sh` по тегу `0.1.0` является
предусловием работоспособности пайплайна.

## Принятые решения

| # | Решение |
|---|---|
| D49 | **CI `hydro-backend-tests` включается частично**: активны джобы `lint` и `smoke_image`; тестовые джобы (integration/system) остаются закомментированными до согласования триггеров (D20 не отменялась). Образ джобов — фактический **`evoscada-docker.${NEXUS_HOST}/sdku-test-tools:${SDKU_TEST_TOOLS_TAG}`**: черновиковой `evoscada_docker/sdku_test_tools:<semver>` не существует (расхождение имён дефис/подчёркивание исправлено; уточняет D41). Версия инструментов фиксируется одной переменной `SDKU_TEST_TOOLS_TAG` (сейчас `0.1.0`) и переопределяется при ручном запуске пайплайна без правки файлов. |
| D50 | **Линт репо тестов — линтерами из образа тулзов**: `black --check` + `isort --check-only` + `flake8` по всему репо (не ruff/mypy — D5); линт-пакеты уже в образе `sdku-test-tools`. Линтинг самих тулзов остаётся в CI `sdku-test-tools` при их пуше. Джоба `smoke_image` = проверка стыковки «образ тулзов + чекаут репо тестов»: импорт `sdku_test_tools`, `pytest --version`, `pytest --collect-only`; exit code 5 («тестов пока нет») засчитывается успехом. |
| D51 | **Провал джобы — красный статус и только**: гейтов на MR/мерж не строим (мержим в Bitbucket, GitLab — зеркало + CI, D9). Триггеры `lint`/`smoke_image`: merge request, ветки, теги. CI variables проекта: `NEXUS_HOST`, `EVOSCADA_DOCKER_LOGIN_RW`, `EVOSCADA_DOCKER_PASSWORD_RW`; pull образа — через `DOCKER_AUTH_CONFIG` (по образцу пайплов бэкенд-репозиториев проекта `evoscada`). |

## Связанные изменения

- `hydro-backend-tests/.gitlab-ci.yml`: lint/smoke_image включены, тест-джобы
  закомментированы с исправленным именем образа (раскомментирование после
  согласования триггеров — события/расписание, наборы, кред стенда).
- `hydro-backend-tests/README.md`: раздел «CI (GitLab)», исправлено имя образа.
- Предусловие (вне этого изменения): публикация
  `evoscada-docker.<NEXUS_HOST>/sdku-test-tools:0.1.0` (`scripts/build_and_push.sh`
  по тегу `0.1.0` в репо `sdku-test-tools`) и заведение CI variables проекта.