# Индекс ТЗ system_analitics и правило расхождений (2026-12-29)

Статус: принято. Источник: указание владельца и ответы в grilling (раунды 1–3;
владелец подтвердил, в т.ч. вариант (b) — тест фиксирует фактическое поведение
кода). Авторы: владелец проекта и агент DeepSeek Harness (соавтор). Область:
`docs/system_analitics`, `docs/meta`, канон `docs/harness/`, описания 10 тестов
`hydro-backend-tests`. Продолжение D-серии (последняя — D119).

## Контекст

Владелец добавил `docs/system_analitics/` — ТЗ (системная аналитика) на
`hydro-calculation`: 74 `.md` (69 страниц алгоритмов, 3 внешних контракта,
2 внутреннего устройства) и `tree`; `hydro-history-and-model/` пока пуста.
Задача — проиндексировать ТЗ, чтобы по заданию «тесты на алгоритм» агент сразу
видел, какие `HY-CALC-*` кейсы относятся к алгоритму, где лежит ТЗ, какие
`KB-*`/классы кода с ним связаны и какие есть расхождения.

Grilling: проведён, владелец подтвердил общее понимание (раунды 1–3).

## Решение

| # | Решение |
|---|---|
| D120 | **Индекс ТЗ.** `docs/system_analitics/INDEX.md` — одна таблица: `TZ-ID` → страница ТЗ (ссылка) → класс(ы) кода → KB → HY-CALC → `G##` расхождения. ID: `TZ-CALC-ALG-001…069` (69 алгоритмов, по порядку `tree`), `TZ-CALC-API-001…003` (внешние контракты), `TZ-CALC-INT-001…002` (внутреннее устройство). Исходные страницы ТЗ не редактируются; ID живут только в индексе и производных. Привязка ТЗ→класс — `verified`; `candidate` — по названию (сейчас таких нет). `hydro-history-and-model` — заглушка «ТЗ не наполнено». |
| D121 | **Тест фиксирует фактическое поведение кода.** ТЗ — источник формулировок и контекста; при расхождении ТЗ ↔ код (прямая ошибка, мелочь, иное описание при верном результате) ожидание НЕ подгоняется под ТЗ и тест не ломается: расхождение словами пишется в `description` теста блоком `Дополнительная информация: …` в самом конце описания (после «Ожидаемый расчет»), самодостаточно, без ссылок на `docs`/`G##`/`TZ-ID`. Реализация: необязательное поле `additional_info` конфига; тест выводит его в конце Allure-описания. Неполная реализация по ТЗ — не автоматически «ошибка». |
| D122 | **Журнал и реестр расхождений.** Новые записи G-серии — `docs/meta/discrepancies-2026-12-29.md` (G60–G67, по итогам сверки ТЗ↔код по `KipHeadAlg`). Живой статус — `docs/meta/discrepancy-registry.md`: `G##`, вид (`поведение`/`порог/граница`/`формулировка`/`пробел ТЗ`), TZ-ID, класс, кейсы, `open`/`closed`, основание; «История аудитов». Старые журналы не переписываются; реестр ведётся с G60. Аудит по присланному git diff бэкенда — скилл `discrepancy-audit`: diff применяется к снимку кода в дампе, открытые расхождения перепроверяются, закрытые уходят из колонки индекса и из блока description (история остаётся в реестре), поведение изменилось — тест остаётся зелёным на новом коде. |
| D123 | **Встраивание и проверки.** `new-test-case` и `code-change`: сначала `system_analitics/INDEX.md`, страницы ТЗ, затем класс кода целиком и связанные кейсы; сверка ТЗ ↔ код ↔ кейс, расхождения — в отчёт и в блок `Дополнительная информация: …`. Правила репозитория/папок обновлены (канон `docs/harness/`). `docs/scripts/validate_docs.py` проверяет: все страницы ТЗ покрыты `INDEX.md`, `TZ-ID` уникальны, ссылки на `G##` есть в реестре. |

## Затронутые файлы

- `docs/system_analitics/INDEX.md` (новый)
- `docs/meta/discrepancies-2026-12-29.md` (новый), `docs/meta/discrepancy-registry.md` (новый)
- `docs/harness/core.md`
- `docs/harness/skills/new-test-case/SKILL.md`, `docs/harness/skills/code-change/SKILL.md`
- `docs/harness/skills/discrepancy-audit/SKILL.md` (новый)
- `docs/harness/agents/hydro-backend-tests/AGENTS.md`,
  `docs/harness/agents/hydro-backend-tests/configs/AGENTS.md`
- `docs/README.md`, `docs/AGENTS.md`, `docs/specs/INDEX.md`
- `docs/scripts/validate_docs.py`
- сгенерированные `sdku_tests/AGENTS.md`, `sdku_tests/.dsh/skills/**`,
  `hydro-backend-tests/AGENTS.md`, `hydro-backend-tests/configs/AGENTS.md` (через `sync_harness.py`)
- `hydro-backend-tests/configs/integration/hydro_calc/head_calc.py` — `additional_info`
  10 тестов; `hydro-backend-tests/configs/base.py` — поле `additional_info`;
  `hydro-backend-tests/integr_hydro_calc_tests/test_hydro_calc_head.py` — вывод блока в конце
- `docs/decisions/2026-12-29-system-analitics-index.md`
