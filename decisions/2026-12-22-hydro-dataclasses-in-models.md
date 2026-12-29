# hydro-backend-tests: датаклассы — в models/, helpers — только функции (2026-12-22)

Статус: принято. Источник: уточнение владельца. Авторы: владелец проекта и
агент DeepSeek Harness (соавтор). Область: `hydro-backend-tests`. Продолжение
D-серии (последняя — D103).

## Контекст

Владелец уточнил правило размещения: `utils/helpers/` содержит только код
функций; датаклассы, как и константы, хранятся в специальных местах —
константы в `constants/`, датаклассы в `models/`. В
`utils/helpers/head_calc_helpers.py` находились `_HeadInputs` и `_DeltaInputs`.

## Принятые решения

| # | Решение |
|---|---|
| D104 | **В `hydro-backend-tests` датаклассы живут в `models/`; `utils/helpers/` — только функции.** `_HeadInputs`/`_DeltaInputs` перенесены в `models/head_calc.py` как `HeadInputs`/`DeltaInputs` (поля, типы и поведение не менялись); `head_calc_helpers.py` импортирует их. Правила папок `models/`, `utils/` и структура в корневом AGENTS обновлены. Датаклассы конфигов остаются в `configs/` — это их специальное место; правило касается хелперов. |

## Затронутые файлы

- `hydro-backend-tests/models/head_calc.py`
- `hydro-backend-tests/utils/helpers/head_calc_helpers.py`
- `docs/harness/agents/hydro-backend-tests/AGENTS.md`, `models/AGENTS.md`,
  `utils/AGENTS.md` (и сгенерированные AGENTS репозитория)
