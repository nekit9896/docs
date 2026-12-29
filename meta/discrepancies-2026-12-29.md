# Расхождения 2026-12-29 (индексация ТЗ system_analitics, сверка KipHeadAlg)

Источник: ТЗ `docs/system_analitics/hydro-calculation` (74 страницы) и код
`docs/real_repo_dump/hydro-calculation-repo` в редакции дампа на 2026-12-29.
Сверка выполнена по страницам ТЗ алгоритма `KipHeadAlg` — 10 тестов
`head_calc` / `head_delta_schedule` (`configs/integration/hydro_calc/head_calc.py`,
кейсы HY-CALC-001…004, HY-CALC-080). По остальным страницам ТЗ аудит не
проводился (см. `system_analitics/INDEX.md`).

Продолжение G-серии (до G59 — `discrepancies-2026-11-17.md`,
`discrepancies-2026-12-08.md` и др.). Живые статусы и аудит по diff —
`discrepancy-registry.md`.

Правило (уточнено владельцем 2026-12-29): тест фиксирует **фактическое поведение
кода** и остаётся на нём зелёным. **Расхождение — только противоречие явно
заданному требованию ТЗ.** Если ТЗ ничего не описывает — требования нет,
эталон — реализация бэка; согласованные/незначительные отличия записи
(единицы/коэффициент, имена тегов — конфигурация на проде) не считаются
расхождением и в description не пишутся. Настоящее расхождение — словами в
`description` теста, блок «Дополнительная информация: …», без `G##`, `TZ-ID`
и путей `docs`; полная запись — здесь.

> После отчёта владелец уточнил границу (см. выше): G60–G63 и G65–G67 признаны
> не расхождениями и переведены в `closed`; открыт только G64. Блоки
> `additional_info` в тестах владелец сократил сам: остался только
> `HEAD_INVALID_PRESS_CONFIG` (нейтральная пометка о пробеле ТЗ).

| # | Расхождение / находка | Что делать |
|---|---|---|
| G60 | **Формула напора: ТЗ — коэффициент 10^4 при давлении в кгс/см², код — 101970 (МПа).** 12 ТЗ-страниц (TZ-CALC-ALG-002, 004, 017, 018, 019, 026, 027, 057, 058, 060, 064, 066) пишут `h = P/p·10^4 + H` (на части страниц степень потеряна: «104»), `P` — кгс/см². Код `BaseAlgorithm.calculateHead` (`BaseAlgorithm.java:153`): `(pressure/density)*101970 + height`; 101970 соответствует давлению в МПа (канон — KB-CALC-FORMULA-001, ранее G19). При давлении в МПа результат совпадает; расхождение — в единицах/записи формулы. | В тестах ожидание — по коду (101970). Пометка в `description` («Дополнительная информация: …»). Уточнить у авторов ТЗ единицы/запись формулы. |
| G61 | **Отсутствующая/невалидная плотность → 500: ТЗ описывает только «меньше 500».** TZ-CALC-ALG-002: «если плотность … меньше 500 кг/м3, в качестве плотности используется значение 500». Код (`KipHeadAlg.calcByKipEvents` → `getFiniteValueOrNull` → `BaseAlgorithm.calculateHead`, строки 142–148): при `Ro = null`/invalid тоже берётся `MIN_DENSITY = 500`. Тест HY-CALC-003 `HEAD_RO_MISSING` проверяет именно отсутствие плотности. | Тест фиксирует фактическое поведение (500). Пометка в `description`. Уточнить у авторов ТЗ. |
| G62 | **Невалидные/отсутствующие входы: ТЗ молчит, код делает Head невалидным.** TZ-CALC-ALG-002 не описывает невалидное/отсутствующее давление (и Height/HeightCorrection). Код: `getFiniteValueOrNull(Press)` → null → `calculateHead` → null → `setValueAndInvalid(Head, NaN, true)` (`KipHeadAlg.java:293-302`); Height/HeightCorrection берутся через `getValue()` без проверки invalid (`KipHeadAlg.java:109`), при null height — тоже невалидный Head. Тест HY-CALC-004 `HEAD_INVALID_PRESS` проверяет невалидный Press. | Тест фиксирует фактическое поведение (Head invalid). Пометка в `description`. Уточнить у авторов ТЗ. |
| G63 | **Нет ТЗ-страниц для `HeadDeltaScheduleMax/Min` (без Range).** ТЗ описывает только границы коридора `HeadDeltaScheduleRangeMax/Min` (TZ-CALC-ALG-057/058; родительская TZ-CALC-ALG-056 пустая). Полей/страниц для `PressDeltaScheduleMax → HeadDeltaScheduleMax` и `…Min` в ТЗ нет (grep по `system_analitics`). Код `KipHeadAlg.calcHeadDeltaRangeSchedule` (`KipHeadAlg.java:255-273`) считает все четыре поля одной формулой (×101970, height = 0, плотность RoSchedule → Ro). Тесты HY-CALC-080 `HEAD_DELTA_SCHEDULE_MAX/MIN`. | Тесты фиксируют фактическое поведение. Пометка в `description`. Запросить у авторов ТЗ описание Max/Min. |
| G64 | **Алармы по `HeadDeltaRange*` заявлены в ТЗ, в коде не найдены.** TZ-CALC-ALG-026 (верхняя граница отклонений напора) обещает аларм при `HeadDeltaRangeMax > [LU].TI.CarrierHeadDef`; TZ-CALC-ALG-027 (нижняя) — при `[KIP].TI.HeadRangeMin < [LU].Height`. По коду `HeadDeltaRange*` только пишутся (`KipHeadAlg.calcHeadDeltaRange`, строки 244–253, без алармов); `LU_ALMDEVRANGEHEADCARRIER` / `LU_ALMDEVRANGEHEADELEVATION` пишутся для `HeadRangeMax/Min` (`KipHeadAlg.java:183,187`, `LuControlSetAlg.java:378` и др.). | Уточнить у разработки/авторов ТЗ: аларм по `HeadDeltaRange*` должен быть или это описка ТЗ. В тестах не проверяем — реализации нет. |
| G65 | **Описки в формулировках ТЗ (HeadRangeMin ↔ PressRangeMin, скобки).** TZ-CALC-ALG-018: «значение свойства [KIP].TI.PressRangeMin (нижняя граница коридора допустимых значений напора)» — по смыслу `HeadRangeMin`; TZ-CALC-ALG-027: «[KIP].TI.HeadRangeMin меньше [LU].Height» в описании нижней границы отклонений — по смыслу `HeadDeltaRangeMin`. TZ-CALC-ALG-017/018: формула записана `…*10000/текущая плотность ([KIP].TI.Ro+[KIP].Height)` без скобок — читается как деление на сумму `Ro + Height`; код: `(P/Ro)*101970 + Height` (`BaseAlgorithm.java:153`). | Уточнить у авторов ТЗ. Тесты на эти границы в текущие 10 не входят. |
| G66 | **Плановые напоры: страницы 060 и 064 расходятся между собой.** TZ-CALC-ALG-060 задаёт fallback «при отсутствии RoSchedule использовать Ro»; TZ-CALC-ALG-064 того же назначения fallback не упоминает (только «меньше 500 → 500»). Код `KipHeadAlg.getKipScheduleDensityWithFallback` (строки 132–138): RoSchedule → Ro, затем минимум 500, то есть соответствует 060, а 064 неполная. | Уточнить у авторов ТЗ. Тесты на HeadSchedule в текущие 10 не входят. |
| G67 | **Обозначения тегов в ТЗ расходятся с кодом.** TZ-CALC-ALG-002 называет плотность `[KIP].Ro`, в коде тег `.TI.Ro` (`KipParameters.java`). TZ-CALC-ALG-066: `[KIP].TI.LimitMaxPressCSPA` → в коде `.TI.PressLimitMaxCSPA`; `[KIP].TI.LimitMaxHeadCSPA` → `.TI.HeadLimitMaxCSPA`. Те же перестановки уже отмечены для старого тест-плана (G51); в новом ТЗ повторяются. | В тестах — кодовые имена; пометка в `description`. Исправить ТЗ. |

## Связи «тест ↔ расхождение» (первичная сверка 10 тестов, `head_calc` / `head_delta_schedule`)

| Тест / конфиг | HY-CALC | TZ-ID | Расхождения |
|---|---|---|---|
| `test_head_calc` / `HEAD_CALC_CONFIG` | HY-CALC-001 | TZ-CALC-ALG-002 | G60, G67 |
| `test_head_calc` / `HEAD_MANUAL_CONFIG` | HY-CALC-002 | TZ-CALC-ALG-002 | G60, G62, G67 |
| `test_head_calc` / `HEAD_MIN_DENSITY_CONFIG` | HY-CALC-003 | TZ-CALC-ALG-002 | G60, G67 |
| `test_head_calc` / `HEAD_RO_MISSING_CONFIG` | HY-CALC-003 | TZ-CALC-ALG-002 | G60, G61, G67 |
| `test_head_calc` / `HEAD_INVALID_PRESS_CONFIG` | HY-CALC-004 | TZ-CALC-ALG-002 | G60, G62, G67 |
| `test_head_delta_schedule` / `HEAD_DELTA_SCHEDULE_MAX_CONFIG` | HY-CALC-080 | TZ-CALC-ALG-056, 057 | G60, G63 |
| `test_head_delta_schedule` / `HEAD_DELTA_SCHEDULE_MIN_CONFIG` | HY-CALC-080 | TZ-CALC-ALG-056, 058 | G60, G63 |
| `test_head_delta_schedule` / `HEAD_DELTA_SCHEDULE_RANGE_MAX_CONFIG` | HY-CALC-080 | TZ-CALC-ALG-057 | G60 |
| `test_head_delta_schedule` / `HEAD_DELTA_SCHEDULE_RANGE_MIN_CONFIG` | HY-CALC-080 | TZ-CALC-ALG-058 | G60 |
| `test_head_delta_schedule` / `HEAD_DELTA_SCHEDULE_ROSCHEDULE_CONFIG` | HY-CALC-080 | TZ-CALC-ALG-057 | G60, G63 |

Первично блок «Дополнительная информация: …» был добавлен в `description` всех
10 тестов. После уточнения владельца (2026-12-29) владелец сам сократил блоки:
остался только `HEAD_INVALID_PRESS_CONFIG` — «ТЗ не описывает невалидное или
отсутствующее давление; код записывает Head невалидным (NaN, invalid = true)».
Таблица выше — первичная сверка; живые статусы — в реестре (все строки `closed`,
кроме G64).
