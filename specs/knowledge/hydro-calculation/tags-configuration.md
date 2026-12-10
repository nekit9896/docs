---
id: KB-CALC-TAGSCFG-001
title: "Конфигурация тегов data-manager (tags_configuration): модель данных, где искать теги и их описания"
service: hydro-calculation
group: tags
source: docs/tags_configuration/ (objects.csv, objectTypes.csv, addressAttrs.csv, alarmHdlAttrs.csv, routeAttrs.csv, smoothAttrs.csv); карта — docs/tags_configuration/INDEX.md
requires: []
related: [KB-CALC-TAGS-LU-001, KB-CALC-TAGS-KIP-001, KB-CALC-TAGS-UR-001, KB-CALC-MODEL-001, KB-HMI-TAG-001]
status: verified
---

# Конфигурация тегов data-manager (tags_configuration)

> `verified` (2026-12-08): перенесено из CSV-выгрузки `docs/tags_configuration/`
> (предоставлена владельцем). CSV — источник, не изменять. Назначение фрагмента —
> объяснить, как устроена конфигурация, чтобы агент мог найти нужный тег,
> его описание и настройки для написания понятных шагов автотестов.

## Модель данных (6 CSV, разделитель `;`)

Выгрузка из data-manager (конфигурация ЕВО/ИМ) описывает **объекты стенда**,
их **типы** и **настройки конкретных тегов**:

| Файл | Что описывает | Ключ |
|---|---|---|
| `objects.csv` (828 объектов) | иерархия объектов: `parent;name;label;type` | дерево parent→name; label — человекочитаемое имя (напр. «11,52 км; на выходе НПС Ухта») |
| `objectTypes.csv` (17 типов) | теги-атрибуты типов: `State`/`Alm`/`TI`/`TU`-папки | у каждого атрибута — **label (описание!)** и valueAttrType (BOOL/INT/FLOAT/STRING/DYN_*) |
| `addressAttrs.csv` | привязка тега к OPC-UA | `object;parameter` + `reference` (`ns=2;s=...`), `driver` (`opcua-client-hydro`), `direction` |
| `alarmHdlAttrs.csv` | обработка алармов | entries: пороги `lLimit/uLimit`, **тексты `text`/`wentText`**, `alertClass`, `importance`, `hyst` |
| `routeAttrs.csv` | маршрутизация в Kafka | `topic` (`tnsv-hydro-main`), `descentRule` (`rcv`) |
| `smoothAttrs.csv` | сглаживание значений | `smoothType`, `valueDiff`, `timeDiff` |

## Формирование имени тега

**Тег = `<проект>:<name объекта>` + `<путь атрибута>`** (проект — `name` из
`projects.csv`, на стенде `TNSVHYDRO`; всегда с префиксом, как в реальных
WS-запросах):

1. Объект берётся из `objects.csv` (напр. `UU_MN__LU_UU` — ТУ Уса-Ухта, тип LU).
2. Путь атрибута — из его типа в `objectTypes.csv`: атрибуты вложены папками
   `State`/`Alm`/`TI`/`TU` (напр. у LU: `.State.Control`, `.Alm.AlmDevHeadCarrier`,
   `.Timer.ControlAutoTimeLeft`, `.TU.SetControlOn`).
3. Итог: `UU_MN__LU_UU.State.Control` — тот же тег в attrs-файлах задаётся
   парой `object;parameter` (`UU_MN__LU_UU` + `.State.Control`).

Типы значений: `BOOL` (true/false), `INT`, `FLOAT`, `STRING`, `TIME`,
`DYN_FLOAT`/`DYN_STRING` (массивы), `FOLDER` (папка атрибутов, не тег).

## Где искать для написания шагов автотестов

- **Что означает тег** — `objectTypes.csv`, колонка label (напр. «Индикатор
  контроля», «Количество датчиков на связи»). Это описание — основа для
  понятных шагов и ожиданий.
- **Тексты алармов** (что видит диспетчер) — `alarmHdlAttrs.csv`, поля
  `text`/`wentText` (напр. «Превышена скорость изменения давления.УСТАНОВЛЕН»).
- **Пороги и уставки** — `alarmHdlAttrs.csv` (`lLimit`/`uLimit`) и атрибуты-лимиты
  в `objectTypes.csv` (напр. `.TI.PressRangeMax`).
- **Откуда приходит значение** — `addressAttrs.csv` (OPC-UA reference).
- **Куда публикуется** — `routeAttrs.csv` (топик Kafka).
- **Навигация по объектам** — `INDEX.md` в этой же папке (дерево объектов с
  типами и метками, генерируется `gen_tags_config_index.py`).

## Типы объектов (справочно)

`KIP` (датчик давления, 276), `ZDV` (задвижка, 228), `KP` (контролируемый пункт,
118), `GRZDV` (группа задвижек, 91), `SGLU` (сегмент ЛУ, 75), `NPS` (19),
`LU` (линейный участок, 4), `PLTM` (плотномер, 4), `MT` (магистральный
трубопровод, 3), `UR` (расходомер, 3) + служебные (`_IMITATOR`, `_Konfig`,
`_Player`, `_DIAG`, `SRV`, `RP`, `SGMTT`).

## ⚠️ Тестовые имена vs реальные теги (открытый вопрос)

Тест-план оперирует **синтетическими именами стенда** (`MT1.LU1.KIP1...`), их
**нет** в конфигурации data-manager — реальные имена другие (`UU_MN__LU_UU`,
`USA_NPS___-Pout`, `USSN_LU_003_ZDV_3-Pin`). Соответствие «тест-план ↔ реальные
теги» и вопрос «обновлять ли теги тест-плана на реальные из data-manager» —
**не решены** (решение владельца ожидается после изучения этой конфигурации).
До решения: канон имён в кейсах — код `hydro-calculation` (G51).

## Дополнение (2026-12-08): новые CSV и валидность

- projects.csv — проекты стенда (TNSV, TNSVHYDRO, TNSVSMT); наш — TNSVHYDRO. На фронте: проект → тип объекта → объект.
- generalAttrs.csv — единицы измерения (Unit), order сортировки.
- responsibilityAreaAttrs.csv — зоны ответственности (ТУ: HYDRO/HYRO:edit, МН: ALL).
- Валидность НЕ в конфигурации: 537 и 555 KIP идентичны, но 537 невалиден на практике — invalid приходит от датчика. Выбор тега — опытным путём (пробная запись/чтение). Рабочий тег пилота 001-004: TNSVHYDRO:PRNK_LU_555_ZDV_75-Pin.
