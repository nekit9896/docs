# hydro-backend-tests: integration_hydro_calc всегда создаётся, запускается вручную (2026-12-22)

Статус: принято. Источник: уточнение владельца. Авторы: владелец проекта и
агент DeepSeek Harness (соавтор). Область: `hydro-backend-tests`. Продолжение
D-серии (последняя — D102). Пересматривает часть D89 о триггерах тестовых
джоб.

## Контекст

По D89 тестовая джоба `integration_hydro_calc` существовала и запускалась
автоматически только в пайплайне, созданном вручную через Run pipeline
(`CI_PIPELINE_SOURCE == "web"`); на push/MR/tag/schedule её не было. Владелец
хочет видеть джобу в каждом пайплайне, но пока запускать её только вручную.
Выбран вариант блокирующей manual-джобы, чтобы падение тестов не маскировалось
(D51/D89).

## Принятые решения

| # | Решение |
|---|---|
| D103 | **`integration_hydro_calc` создаётся во всех пайплайнах, но запускается только вручную.** В `integration_hydro_calc` правила заменены на безусловное `rules: - when: manual` (push, MR, tag, web/Run pipeline, schedule и т.п.); скрытый `.test-job` получает `allow_failure: false`, поэтому до ручного запуска пайплайн находится в статусе blocked, а после запуска падение тестов переводит пайплайн в failed; `retry: 0` сохранён. Для запуска по-прежнему нужна обязательная переменная `STAND` (CI variable проекта или Run pipeline с переменной). `lint` и `smoke_image` не меняются. README hydro и канон AGENTS обновлены. |

## Затронутые файлы

- `hydro-backend-tests/.gitlab-ci.yml`
- `hydro-backend-tests/README.md`
- `docs/harness/agents/hydro-backend-tests/AGENTS.md` (и сгенерированный
  `hydro-backend-tests/AGENTS.md`)
