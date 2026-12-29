# Изоляция секретов сборки образа и разбор третьего прогона (2026-12-23)

Статус: принято. Источник: замечания владельца по ревью и разбор
`log_pipe3.txt`. Авторы: владелец проекта и агент DeepSeek Harness (соавтор).
Область: `sdku-test-tools` (скрипты и Dockerfile). Продолжение D-серии
(последняя — D105).

## Решения

| # | Решение |
|---|---|
| D106 | **Полная изоляция секретов сборки.** `docker_auth.sh` поддерживает `DOCKER_CONFIG`; `build_and_push.sh` пишет docker-config во временный `DOCKER_CONFIG` внутри `SECRET_DIR` (не в `~/.docker/config.json`), после записи делает `unset DOCKER_AUTH_CONFIG`, после записи MVN-секретов — `unset MVN_REPO_USER MVN_REPO_PASSWORD`; временный каталог удаляется EXIT-trap. `local_build_and_push.sh` сохраняет существующий `~/.docker/config.json`, но тоже сбрасывает MVN-переменные. В Dockerfile после pip/poetry RUN добавлены `unset` секретных shell-переменных. `install`/`venv.tar.gz` схема сохранена. |
| D107 | **Ожидания head-тестов не меняются.** Расхождение в `log_pipe3.txt` объясняется остаточными `State.Manual=True`, `HeightCorrection=130` и delta-значениями от предыдущих прогонов: backend считал по фактическому ручному режиму, а ожидание — по конфигурации теста. Владелец решил не переделывать ожидания, а импортировать дефолтную конфигурацию в setup всего прогона; детали источника/формата и реализации будут согласованы отдельно. |

## Затронутые файлы

- `sdku-test-tools/Dockerfile`
- `sdku-test-tools/README.md`
- `sdku-test-tools/scripts/docker_auth.sh`
- `sdku-test-tools/scripts/build_and_push.sh`
- `sdku-test-tools/scripts/local_build_and_push.sh`
