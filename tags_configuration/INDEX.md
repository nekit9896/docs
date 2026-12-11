# tags_configuration — карта конфигурации тегов (data-manager)

Навигация по CSV-выгрузке конфигурации тегов: какие объекты есть,
какие теги-параметры у них бывают (с описаниями), где искать
конкретные настройки тега. Источник — CSV в этой папке (не менять);
семантика конфигурации — KB-CALC-TAGSCFG-001.

Скелет карты генерируется: `python gen_tags_config_index.py > INDEX.md`
(секция «Модель данных» заполняется вручную и переносится при регенерации).

## Модель данных

Выгрузка из data-manager (конфигурация ЕВО/ИМ) — 9 CSV с разделителем `;`:

| Файл | Что описывает | Ключ |
|---|---|---|
| `objects.csv` | объекты стенда и их иерархия | `parent;name;label;type` — дерево parent→name; `type` — тип из objectTypes |
| `objectTypes.csv` | типы объектов и их теги-атрибуты | атрибуты вложены папками `State`/`Alm`/`TI`/`TU`; у каждого — label (описание) и valueAttrType |
| `addressAttrs.csv` | привязка к OPC-UA | `object;parameter` + `reference` (`ns=2;s=...`), `driver`, `direction` |
| `alarmHdlAttrs.csv` | обработка алармов | пороги `lLimit/uLimit`, тексты `text`/`wentText`, `alertClass`, `importance` |
| `routeAttrs.csv` | маршрутизация в Kafka | `object;parameter;descentRule;topic` (топик `tnsv-hydro-main`) |
| `smoothAttrs.csv` | сглаживание значений | `object;parameter;smoothType;valueDiff;timeDiff` |
| `projects.csv` | проекты стенда | `id;name;label` — `TNSV`, `TNSVHYDRO` (наш), `TNSVSMT`; имя проекта — префикс тега |
| `generalAttrs.csv` | свойства тегов | единицы измерения (`Unit`), `order` |
| `responsibilityAreaAttrs.csv` | зоны ответственности | ТУ: `["HYDRO","HYDRO:edit"]`, МН: `["ALL"]` |

**Тег = `<проект>:<name объекта>` + `<путь атрибута>`** (проект — `name` из
`projects.csv`, на стенде `TNSVHYDRO`; всегда с префиксом, как в реальных
WS-запросах). В attrs-файлах пара `object;parameter` — тот же тег без
префикса проекта. `OPERATION` (все `UPSERT`) — операция импорта.

⚠️ **Валидность живёт в данных, не в конфигурации** (537 и 555 KIP идентичны,
но 537 невалиден на практике) — тег для тестов выбирать опытным путём.
Рабочий тег пилота 001–004: `TNSVHYDRO:PRNK_LU_555_ZDV_75-Pin`.

⚠️ **Тестовые имена стенда (`MT1.LU1.KIP1`) в конфигурации отсутствуют** —
реальные имена data-manager другие. Соответствие — KB-CALC-TAGSCFG-001 и
словарь `GLOSSARY.md`.

## Типы объектов и атрибуты (из objectTypes.csv)

Путь атрибута — от типа; вложенные атрибуты (папки `State`/`Alm`/`TI`/`TU`)
показаны с отступом. Итоговый тег = `<объект><путь атрибута>`,
например `UU_MN__LU_UU` + `.State.Control`.

| Тип | Путь атрибута | Тип значения | Описание |
|---|---|---|---|
| GRZDV | `.Name` | STRING | Наименование группы |
| GRZDV | `.Status` | INT | Состояние группы задвижек (открыта, закрыта, недостоверно) |
| GRZDV | `.Part` | DYN_STRING | Состав группы |
| GRZDV | `.Type` | INT | Тип расположения задвижек в группе: параллельное или последовательное |
| _IMITATOR | `.MultiplicationFactor` | FLOAT | Задает скорость воспроизведения сценария |
| _IMITATOR | `.Running` | BOOL | Запустить/остановить имитатор |
| KIP | `.Name` | STRING | Наименование датчика |
| KIP | `.State` | FOLDER | Состояние |
| KIP | `  .Disable` | BOOL | Флаг ручного отключения датчика |
| KIP | `  .Manual` | BOOL | Отключение/включение пользовательской корректировки высоты |
| KIP | `  .Station` | BOOL | Признак стационарности для датчика |
| KIP | `  .Visible` | BOOL | Видимость датчика(по сегменту) |
| KIP | `  .DisableVTOR` | BOOL | Флаг отключения датчика по ВТОР |
| KIP | `  .RemontStatus` | INT | Статус вывода в ремонт |
| KIP | `.Km` | FLOAT | Километровая отметка (должна совпадать с километровой отметкой КП, к которому подключен датчик) |
| KIP | `.Alm` | FOLDER | Аварийные сигналы |
| KIP | `  .AlmDevRangeMax` | BOOL | Выход показаний датчика за максимальную границу коридора |
| KIP | `  .AlmMinElevation` | BOOL | Напор ниже профиля |
| KIP | `  .AlmDevRangeMin` | BOOL | Выход показаний датчика за минимальную границу коридора |
| KIP | `  .AlmDevRange` | BOOL | Выход показаний датчика за границы коридора |
| KIP | `  .AlmLimitHiCSPA` | BOOL | Превышена предельная уставка ЦСПА (вычисленная по эпюре предельных давлений на выходе-входе НПС) |
| KIP | `  .AlmFailOn` | BOOL |  |
| KIP | `  .AlmMaxElevation` | BOOL | Напор выше профиля |
| KIP | `  .AlmFailOff` | BOOL | Выключение датчика по достоверности значения давления, получаемого с СДКУ |
| KIP | `.TU` | FOLDER | Управление |
| KIP | `  .SetManualOn` | BOOL | Перевод в ручной режим ввода данных |
| KIP | `  .SetAuto` | BOOL | Перевод в автоматический режим ввода данных |
| KIP | `  .SetOff` | BOOL | Отключение использования значения датчика давления |
| KIP | `  .SetManualOff` | BOOL | Удаление корректировки высоты |
| KIP | `  .SetOn` | BOOL | Включение использования значения датчика давления |
| KIP | `.HeightCorrection` | FLOAT | Высотная отметка, введенная вручную |
| KIP | `.ARMTid` | STRING | id в АРМ технолога |
| KIP | `.Height` | FLOAT | Высотная отметка датчика |
| KIP | `.TI` | FOLDER | Телеизмерение |
| KIP | `  .HeadDeltaSchedule` | FLOAT | Отклонение напора от планового |
| KIP | `  .HeadSchedule` | FLOAT | Плановое значение напора |
| KIP | `  .PressRate` | FLOAT | Скорость изменения давления |
| KIP | `  .PressRateInterval` | FLOAT | Интервальное значение скорости изменения давления |
| KIP | `  .PressScheduleDelta` | FLOAT | Отклонение давления от планового значения |
| KIP | `  .HeadDeltaRangeMin` | FLOAT | Нижняя граница допустимого отклонения напора |
| KIP | `  .PressDeltaScheduleMin` | FLOAT | Нижняя граница отклонения давления от планового значения. |
| KIP | `  .TracesHeadDelta` | DYN_STRING | Следы отклонение напор |
| KIP | `  .Press` | FLOAT | Текущее давление |
| KIP | `  .PressRangeMax` | FLOAT | Максимальная граница коридоров давлений |
| KIP | `  .PressDeltaScheduleMax` | FLOAT | Верхняя граница отклонения давления от планового значения |
| KIP | `  .HeadRangeMin` | FLOAT | Минимальная граница коридоров напоров |
| KIP | `  .Head` | FLOAT | Текущий напор |
| KIP | `  .DevMinStation` | FLOAT | Отклонение в меньшую сторону максимальное для определения стационарности датчика |
| KIP | `  .PressStationaryMode` | FLOAT | Значение стационарного давления |
| KIP | `  .RoSchedule` | FLOAT | Плановая плотность |
| KIP | `  .PressDeltaRangeMin` | FLOAT | нижняя граница допустимого отклонения давления |
| KIP | `  .Ro` | FLOAT | Плотность, рассчитанная в точке расположения датчика |
| KIP | `  .HeadDeltaScheduleRangeMax` | FLOAT | Плановая верхняя граница допустимого отклонения напора |
| KIP | `  .HeadDeltaRangeMax` | FLOAT | Верхняя граница допустимого отклонения напора |
| KIP | `  .HeadDelta` | FLOAT | Отклонение напора |
| KIP | `  .TracesPressDelta` | DYN_STRING | Следы отклонение давления |
| KIP | `  .PressDeltaRangeMax` | FLOAT | верхняя граница допустимого отклонения давления |
| KIP | `  .DevMaxStation` | FLOAT | Отклонение в большую сторону максимальное для определения стационарности датчика |
| KIP | `  .PressDeltaSchedule` | FLOAT | Отклонение давления от планового |
| KIP | `  .PressDeltaScheduleRangeMax` | FLOAT | Плановая верхняя граница допустимого отклонения давления |
| KIP | `  .PressLimitMaxCSPA` | FLOAT | Максимальное предельное давление ЦСПА |
| KIP | `  .HeadDeltaScheduleRangeMin` | FLOAT | Плановая нижняя граница допустимого отклонения напора |
| KIP | `  .HeadLimitMaxCSPA` | FLOAT | Напор ЦСПА |
| KIP | `  .HeadDeltaScheduleMin` | FLOAT | Нижняя граница отклонения от планового значения |
| KIP | `  .PressDeltaScheduleRangeMin` | FLOAT | Плановая нижняя граница допустимого отклонения давления |
| KIP | `  .PressDelta` | FLOAT | Отклонение давления |
| KIP | `  .TracesHead` | DYN_STRING | Следы напор |
| KIP | `  .HeadRangeMax` | FLOAT | Максимальная граница коридоров напоров |
| KIP | `  .HeadStation` | FLOAT | Зарегистрированный напор |
| KIP | `  .TracesPress` | DYN_STRING | Следы давление |
| KIP | `  .HeadScheduleDelta` | FLOAT | Отклонение напора от планового значения |
| KIP | `  .HeadDeltaScheduleMax` | FLOAT | Верхняя граница отклонения напора от планового значения |
| KIP | `  .PressSchedule` | FLOAT | Плановое значение давления |
| KIP | `  .PressStation` | FLOAT | Зарегистрированное давление |
| KIP | `  .PressRangeMin` | FLOAT | Минимальная граница коридоров давлений |
| _Konfig | `.PumpingPlan` | STRING | Плановые значения из АРМ технолог |
| _Konfig | `.PumpingPlanMap` | STRING | Маппинг для получения плановых значений |
| KP | `.Name` | STRING | Наименование КП |
| KP | `.TimeOperOn` | TIME | Время ввода КП в эксплуатацию |
| KP | `.TimeOperOff` | TIME | Время вывода КП из эксплуатации |
| KP | `.Km` | FLOAT | Километр КП на МТ |
| LU | `.Height` | DYN_FLOAT | Высотная отметка |
| LU | `.NameTHU` | STRING | Наименование технологического участка |
| LU | `.Alm` | FOLDER | Аварийные сигналы |
| LU | `  .AlmDevHeadCarrier` | BOOL | Выход напора за несущую |
| LU | `  .AlmGravityPossible` | BOOL | Возможно возникновение самотека |
| LU | `  .AlmDevQavg` | BOOL | Отклонение за диапазон разницы усредненных расходов на расходомерах на концах участка за последний час |
| LU | `  .AlmRateLimitPress` | BOOL | Превышение скорости изменения давления на участке |
| LU | `  .AlmDevQavgStation` | BOOL | Отклонение за диапазон разницы усредненных расходов на расходомерах на концах участка после выхода на стационарный режим |
| LU | `  .AlmGravity` | BOOL | Возникновение самотека |
| LU | `  .AlmKIPAllLink` | BOOL | Нет датчиков на связи |
| LU | `  .AlmDevRangeHeadCarrier` | BOOL | Выход коридора за несущую при постановке на контроль |
| LU | `  .AlmCarrierOnUser` | BOOL | Ограничение несущей пользователем |
| LU | `  .AlmDevRangeHeadElevation` | BOOL | Выход коридора за профиль |
| LU | `  .AlmKIPCountLink` | BOOL | Количество датчиков на связи меньше допустимого |
| LU | `  .AlmPressDev` | BOOL | Наличие отклонения по двум и более смежным датчикам |
| LU | `  .AlmDevQmomStation` | BOOL | Отклонение за диапазон разницы мгновенных расходов на расходомерах на концах участка после выхода на стационарный режим |
| LU | `  .AlmDevQmom` | BOOL | Отклонение за диапазон разницы мгновенных расходов на расходомерах на концах участка за последний час |
| LU | `  .AlmStation` | BOOL | Нарушение стационарности режима |
| LU | `.Timer` | FOLDER | Таймеры |
| LU | `  .TracesTime` | INT | Частота обновления следов (сек) |
| LU | `  .TracesTimeLive` | INT | Период исчезновения следа (сек) |
| LU | `  .ControlAutoTimeOut` | INT | Установка таймера обратного отсчёта |
| LU | `  .ControlAutoTimeLeft` | INT | Таймер обратного отсчёта |
| LU | `.Name` | STRING | Наименование линейного участка |
| LU | `.TI` | FOLDER | Телеизмерение |
| LU | `  .DiffQavgLimitMin` | FLOAT | Минимальная граница допустимых значений разницы усредненных расходов на расходомерах на концах участка за последний час |
| LU | `  .PressRangeMax` | FLOAT | Максимальная граница коридоров давлений |
| LU | `  .DiffQmomLimitStationMin` | FLOAT | Минимальная граница допустимых значений разницы мгновенных расходов на расходомерах на концах участка после выхода на стационарный режим |
| LU | `  .PressRateLimit` | FLOAT | Порог скорости для формирования сигнализации |
| LU | `  .DiffQavg` | FLOAT | Разность усредненных расходов по расходомерам на концах участка |
| LU | `  .DiffQmomLimitMin` | FLOAT | Минимальная граница допустимых значений разницы мгновенных расходов на расходомерах на концах участка за последний час |
| LU | `  .PressRateIntervalTime` | INT | Интервал фиксации значений скорости изменения давлений, секунды |
| LU | `  .PressRateKIPInterval` | INT | Интервал для расчета скорости методом линейной аппроксимации (секунды) |
| LU | `  .PmaxDefault` | DYN_FLOAT |  |
| LU | `  .DiffQmomLimitStationMax` | FLOAT | Максимальная граница допустимых значений разницы мгновенных расходов на расходомерах на концах участка после выхода на стационарный режим |
| LU | `  .DiffQavgLimitStationMin` | FLOAT | Минимальная граница допустимых значений разницы усредненных расходов на расходомерах на концах участка после выхода на стационарный режим |
| LU | `  .CarrierDef` | DYN_FLOAT | Исходная несущая |
| LU | `  .UnifiedPressDeltaScheduleRangeMin` | FLOAT | Единая настройка минимального допустимого отклонения от планового |
| LU | `  .DensDistrib` | FLOAT | Распределение плотности |
| LU | `  .UnifiedQVmomDeltaRangeMax` | FLOAT | Единая настройка максимального отклонения расхода |
| LU | `  .UnifiedPressDeltaScheduleRangeMax` | FLOAT | Единая настройка максимальной границы отклонения давления от планового |
| LU | `  .PressStation` | FLOAT | Зарегистрированное давление |
| LU | `  .PressRateHistoryMaxCount` | INT | Максимальное значение количества значений давления для расчета скорости |
| LU | `  .DiffQmomLimitMax` | FLOAT | Максимальная граница допустимых значений разницы мгновенных расходов на расходомерах на концах участка за последний час |
| LU | `  .CarrierCorr` | DYN_FLOAT | Корректированная несущая |
| LU | `  .DiffQavgStation` | FLOAT | Разность усредненных расходов по расходомерам на концах участка после выхода на стационарный режим |
| LU | `  .CarrierHeadDef` | DYN_FLOAT | Несущая напора |
| LU | `  .PressRateAlgorithm` | INT | 1- «Расчет по двум граничным точкам», 2 -  «Расчёт скорости изменения давления методом линейной аппроксимации» |
| LU | `  .RoDistrib` | DYN_STRING | Распределение плотности. Массив состоит из троек значений – километровая отметка левой границы партии (км), километровая отметка правой границы партии (км), значение плотности (кг/м3)) |
| LU | `  .PressRateKIPLimit` | INT | Лимит датчиков с превышением скорости |
| LU | `  .UnifiedQVmomDeltaRangeMin` | FLOAT | Единая настройка минимального отклонения расхода |
| LU | `  .UnifiedPressDeltaRangeMax` | FLOAT | Единая настройка максимального отклонения давления |
| LU | `  .RoLimit` | FLOAT |  |
| LU | `  .UnifiedPressDeltaRangeMin` | FLOAT | Единая настройка минимального отклонения давления |
| LU | `  .DiffQmom` | FLOAT | Разность мгновенных расходов по расходомерам на концах участка |
| LU | `  .PressManualLimit` | DYN_STRING | Пользовательские ограничения несущей |
| LU | `  .DensTime` | INT | Интервал времени для перерасчета положения партий нефти (сек) |
| LU | `  .DiffQavgLimitStationMax` | FLOAT | Максимальная граница допустимых значений разницы усредненных расходов на расходомерах на концах участка после выхода на стационарный режим |
| LU | `  .DevGU` | FLOAT | Состояние отклонений от линии гидроуклона |
| LU | `  .RoDistribManual` | DYN_STRING | Пользовательское распределение плотности |
| LU | `  .DensDef` | FLOAT | Плотность по умолчанию |
| LU | `  .DensLimit` | FLOAT | Пороговое значение плотности для формирования границы партии нефти/нефтепродукта |
| LU | `  .DiffQavgLimitMax` | FLOAT | Максимальная граница допустимых значений разницы усредненных расходов на расходомерах на концах участка за последний час |
| LU | `.State` | FOLDER | Состояние |
| LU | `  .IndicatorControl` | INT | Индикатор контроля |
| LU | `  .IndicatorLink` | INT | Состояние связи с технологическим участком |
| LU | `  .GravityPoss` | INT | Признак возможности возникновения самотека |
| LU | `  .GravitySegsSchedule` | DYN_STRING | Плановые самотечный участки и участки с нулевым давлением |
| LU | `  .PassPointsPossible` | DYN_FLOAT | Возможные перевальные точки |
| LU | `  .CountKIPNoStation` | INT | Количество нестационарных датчиков на участке, при котором участок считается нестационарным |
| LU | `  .TracesOn` | BOOL | Статус включения следов |
| LU | `  .TracesSave` | BOOL | Флаг сохранения следов |
| LU | `  .Station` | BOOL | Признак стационарности давлений на участке |
| LU | `  .ScheduleRegimName` | STRING | Наименование режима плановых данных |
| LU | `  .GravitySegs` | DYN_STRING | Массив самотечных участков |
| LU | `  .ARMTPumpingPlan` | STRING | План перекачки из АРМТ |
| LU | `  .CounterKIP` | INT | Счетчик количества датчиков на связи |
| LU | `  .NewControlTime` | TIME | Новое время постановки на контроль |
| LU | `  .LimitKIP` | INT | Допустимое количество датчиков на связи |
| LU | `  .GravityPossible` | FLOAT | Расстояние от профиля, на котором срабатывает предупреждение о возможности самотека |
| LU | `  .Direction` | INT | Признак направления перекачки (прямая – обратная) |
| LU | `  .AutoControlOn` | BOOL | Автоматическая постановка на контроль отключена |
| LU | `  .RoDef` | FLOAT |  |
| LU | `  .GravitySegsReg` | DYN_STRING | Зарегистрированные самотечные участки |
| LU | `  .PassPoints` | DYN_FLOAT | Массив перевальных точек |
| LU | `  .AutoControlOff` | INT | Автоматическая постановка на контроль включена |
| LU | `  .ARMTPipelinePressure` | STRING | Давления режимов из АРМТ |
| LU | `  .Control` | INT | Контроль МТ (0 – контроль не ведется;
1 – ТУ на контроле;
2 – ТУ на контроле перехода.) |
| LU | `  .TimeIntSetStation` | INT | Отрезок времени для установки стационарности режима |
| LU | `.Km` | DYN_FLOAT | Километровая отметка |
| LU | `.TU` | FOLDER | Управление |
| LU | `  .SetAutoControlOff` | BOOL | Снятие режима автоматической постановки на контроль |
| LU | `  .SetCarrierOnUser` | BOOL | Добавление ограничения несущей пользователем |
| LU | `  .SetControlOn` | BOOL | Постановка на контроль |
| LU | `  .SetAutoControlCancel` | BOOL | Отмена автоматической постановки на контроль |
| LU | `  .SetTimeShift` | BOOL | Изменение времени постановки на контроль |
| LU | `  .TransitionControlOn` | BOOL | Постановка на контроль перехода |
| LU | `  .TracesOff` | BOOL | Выключение следов |
| LU | `  .SetControlOff` | BOOL | Cнятие с контроля |
| LU | `  .TracesOn` | BOOL | Включение следов |
| LU | `  .SetAutoControlOn` | BOOL | Установка режима автоматической постановки на контроль |
| LU | `  .SetCarrierOffUser` | BOOL | Удаление ограничения несущей пользователем |
| LU | `  .SetAutoControlReset` | BOOL | Откладывание автоматической постановки на контроль |
| LU | `.ARMTid` | INT | id в АРМ технолога |
| MT | `.Name` | STRING | Наименование МТ |
| NPS | `.State` | INT | Состояние НПС (в работе; авария; остановлена) |
| NPS | `.Km` | FLOAT | Километровая отметка НПС |
| NPS | `.Name` | STRING | Наименование НПС |
| NPS | `.TimeOperOn` | TIME | Время ввода НПС в эксплуатацию |
| NPS | `.TimeOperOff` | TIME | Время вывода НПС из эксплуатации |
| PLTM | `.Disable` | BOOL |  |
| PLTM | `.Km` | FLOAT | Километровая отметка плотномера |
| PLTM | `.RoManual` | FLOAT | Плотность вручную |
| PLTM | `.Name` | STRING | Наименование плотномера |
| PLTM | `.TU` | FOLDER | Телеуправление |
| PLTM | `  .SetOff` | BOOL | Выключение датчика |
| PLTM | `  .SetOn` | BOOL | Включение датчика |
| PLTM | `.RemontStatus` | INT | Статус вывода в ремонт |
| PLTM | `.Ro` | FLOAT | Плотность измеренная текущая из СДКУ |
| PLTM | `.Alm` | FOLDER | Аварийные сигналы |
| PLTM | `  .AlmRoInvalid` | BOOL | Недостоверность датчика |
| PLTM | `.Manual` | BOOL | Флаг использования ручного ввода |
| RP | `.Km` | FLOAT | Километровая отметка РП |
| RP | `.TimeOperOn` | TIME | Время ввода РП в эксплуатацию |
| RP | `.Name` | STRING | Наименование РП |
| RP | `.TimeOperOff` | TIME | Время вывода РП из эксплуатации |
| SGLU | `.PartGRZDV` | DYN_STRING | Группа задвижек входящих в сегмент |
| SGLU | `.Km` | FLOAT | Километровая отметка начала сегмента относительно начала Участка МТ |
| SGLU | `.CloseZDV` | STRING | Задвижка отсекающая сегмент |
| SGLU | `.Priority` | INT | Приоритет сегмента для отображения |
| SGLU | `.WaterCross` | DYN_STRING | Километровые отметки начала и конца водных переходов |
| SGLU | `.PartUR` | DYN_STRING | Расходомер (в т.ч. в составе СИКН) |
| SGLU | `.Visible` | BOOL | Видимость сегмента |
| SGLU | `.ControlOn` | INT | Признак контроля Сегмента (-1 не встал на контроль (закрыт), 0 снят с контроля, 1 на контроле) |
| SGLU | `.PartPLTM` | DYN_STRING | Плотномер (в т.ч. в составе СИКН) |
| SGLU | `.Activity` | BOOL | Признак активности сегмента |
| SGLU | `.PartKIP` | DYN_STRING | Датчик давления |
| SGLU | `.Diameter` | INT | Диаметр трубопровода в Сегменте, мм |
| SGLU | `.Unsorted` | INT | Количество неопределённых сегментов |
| SGMTT | `.Diameter` | INT | Диаметр трубопровода в Сегменте, мм |
| SGMTT | `.Priority` | INT | Приоритет сегмента для отображения |
| SGMTT | `.Km` | FLOAT | Километровая отметка начала сегмента относительно начала Участка МТ |
| SGMTT | `.ControlOn` | BOOL | Признак контроля Сегмента |
| SRV | `.Config` | STRING | Текущая конфигурация Модуля |
| SRV | `.User` | STRING | Текущий клиент Модуля |
| SRV | `.CounterCalc` | INT | Счетчик для проверки работоспособности функции выполнения расчетов |
| SRV | `.PartMT` | STRING | Текущий список МТ для контроля |
| UR | `.Name` | STRING | Наименование расходомера |
| UR | `.QVmom` | FLOAT | Мгновенный текущий расход объемный |
| UR | `.QVmomManual` | FLOAT | Расход вручную |
| UR | `.TI` | FOLDER | Изменение |
| UR | `  .DiffQ` | FLOAT | Разница расхода на сегменте Участка МТ |
| UR | `  .Qmom` | FLOAT | Мгновенный текущий расход массовый |
| UR | `  .QVmomDeltaRangeMax` | FLOAT | Верхняя граница допустимого отклонения расхода |
| UR | `  .TracesQVmom` | DYN_STRING | Следы расход |
| UR | `  .QVmomDelta` | FLOAT | Отклонение расхода |
| UR | `  .QVmomDeltaRangeMin` | FLOAT | Нижняя граница допустимого отклонения расхода |
| UR | `  .QVmomStation` | FLOAT | Зарегистрированный расход |
| UR | `  .TracesQVmomDelta` | DYN_STRING | Следы отклонение расхода |
| UR | `.TU` | FOLDER | Телеуправление |
| UR | `  .SetOn` | BOOL | Включение датчика |
| UR | `  .SetOff` | BOOL | Отключение датчика |
| UR | `.Km` | FLOAT | Километровая отметка расходомера |
| UR | `.TypeDirection` | INT | Признак расходомера подкачка = 1/откачка = 0 |
| UR | `.Alm` | FOLDER | Аварийные сигналы |
| UR | `  .AlmQVmomRangeMin` | BOOL | Выход расхода за нижнюю границу коридора |
| UR | `  .AlmQVmomRangeMax` | BOOL | Выход расхода за верхнюю границу коридора |
| UR | `  .AlmQVmomInvalid` | BOOL | Недостоверность датчика |
| UR | `.State` | FOLDER | Состояние |
| UR | `  .RemontStatus` | INT | Статус вывода в ремонт |
| UR | `  .Manual` | BOOL | Флаг использования ручного ввода |
| UR | `  .Disable` | BOOL | отключена обработка данных |
| ZDV | `.Status` | INT | Состояние задвижки (положение) |
| ZDV | `.Name` | STRING | Наименование задвижки |
| _Player | `.Time` | TIME |  |
| _DIAG | `.State` | FOLDER |  |
| _DIAG | `  .indicator` | INT |  |

## Дерево объектов (из objects.csv)

Всего объектов: 828. Формат: `имя [тип] — метка`;
иерархия — через parent (отступ = глубина).

- `UPU_MN___` [MT] МН Ухта-ПСУ Ухта
-   `UPU_MN__LU_UPU` [LU] ТУ Ухта-ПСУ Ухта
-     `UHT_NPS_1__State_UPU` [NPS] Ухта-1
-     `UHT_NPS_2__-PconnIn` [KIP] 11,52298 км; на выходе к ПСУ Ухта
-     `UHT_NPS_2__State` [NPS] ПСУ Ухта
-     `UHT_PNS_1__-PconnOut` [KIP] 0 км; на выходе к ПСУ Ухта
-     `UPU_KP_1__` [KP] 0
-     `UPU_KP_2__` [KP] 11,523
-     `UPU_MN__SGLU_NPS_UHTA_1_TO_NPS_UHTA_2` [SGLU] Уса-Сыня. Сегмент от НПС Ухта-1 до ПСУ Ухта.
- `UP_MN__GRZDV_R_SDVINA_RESERVE_GRP_1_1` [GRZDV] Ухта-Приводино. Резервный сегмент река С.Двина. Группа задвижек 500 и 66.
- `UU_MN___` [MT] МН Уса-Ухта
-   `UU_MN__LU_UU` [LU] ТУ Уса-Ухта
-     `CIK_NPS_KP` [KP] 214,77 км
-     `CIK_NPS__ZDV_1_Status` [ZDV] НПС Чикшино. Задвижка 1
-     `CIK_NPS__ZDV_2_Status` [ZDV] НПС Чикшино. Задвижка 2
-     `CIK_NPS___-PconnIn` [KIP] 214,77 км; на входе УППС Чикшино, до задвижки №40
-     `CIK_NPS___-PconnOut` [KIP] 214,77 км; на выходе УППС Чикшино, после задвижки №41
-     `CIK_NPS___-Pin` [KIP] 214,77 км; на входе НПС Чикшино
-     `CIK_NPS___-Pout` [KIP] 214,77 км; на выходе НПС Чикшино
-     `CIK_NPS___State` [NPS] Чикшино
-     `CKZL_KP_214__` [KP] КП 214,77 км
-     `CKZL_KP_215__` [KP] КП 215,38 км
-     `CKZL_KP_231__` [KP] КП 230,99 км
-     `CKZL_KP_241__` [KP] КП 241,16 км
-     `CKZL_KP_251__` [KP] КП 250,9 км
-     `CKZL_KP_274__` [KP] КП 274,05 км
-     `CKZL_LU_214_ZDV_42-Pin` [KIP] 214,9 км; до задвижки №42
-     `CKZL_LU_214_ZDV_42-Pout` [KIP] 214,9 км; после задвижки №42
-     `CKZL_LU_214_ZDV_42_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 214,9 км.Задвижка 42
-     `CKZL_LU_214_ZDV_43_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 214,9 км.Задвижка 43
-     `CKZL_LU_214_ZDV_44-Pout` [KIP] 213,7 км; на рез. нитке р. Чикшина
-     `CKZL_LU_214_ZDV_44_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 214,9 км.Задвижка 44
-     `CKZL_LU_215_ZDV_45-Pin` [KIP] 213,9 км; на рез. нитке р. Чикшина
-     `CKZL_LU_215_ZDV_45_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 215,38 км.Задвижка 45
-     `CKZL_LU_215_ZDV_46_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 215,38 км.Задвижка 46
-     `CKZL_LU_215_ZDV_47-Pin` [KIP] 215,5 км; до задвижки №47
-     `CKZL_LU_215_ZDV_47-Pout` [KIP] 215,5 км; после задвижки №47
-     `CKZL_LU_215_ZDV_47_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 215,38 км.Задвижка 47
-     `CKZL_LU_231_ZDV_48-Pin` [KIP] 231,12 км; до задвижки №48
-     `CKZL_LU_231_ZDV_48-Pout` [KIP] 231,12 км; после задвижки №48
-     `CKZL_LU_231_ZDV_48_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 230,99 км.Задвижка 48
-     `CKZL_LU_241_ZDV_241-Pin` [KIP] 241 км; до задвижки №48A
-     `CKZL_LU_241_ZDV_241-Pout` [KIP] 241 км; после задвижки №48A
-     `CKZL_LU_241_ZDV_241_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 241,16 км.Задвижка 48a
-     `CKZL_LU_251_ZDV_49-Pin` [KIP] 251,09 км; до задвижки №49
-     `CKZL_LU_251_ZDV_49-Pout` [KIP] 251,09 км; после задвижки №49
-     `CKZL_LU_251_ZDV_49_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 250,9 км.Задвижка 49
-     `CKZL_LU_274_ZDV_50-Pin` [KIP] 274,2 км; до задвижки №50
-     `CKZL_LU_274_ZDV_50-Pout` [KIP] 274,2 км; после задвижки №50
-     `CKZL_LU_274_ZDV_50_Status` [ZDV] ЛУ ЧИКШИНО-ЗЕЛЕНОБОРСК КП 274,05 км.Задвижка 50
-     `PEC_NPS_KP` [KP] 169,835 км
-     `PEC_NPS__ZDV_1_Status` [ZDV] НПС Печора. Задвижка 1
-     `PEC_NPS__ZDV_2_Status` [ZDV] НПС Печора. Задвижка 2
-     `PEC_NPS___-PconnIn` [KIP] 168,5 км; на входе УППС Печора, до задвижки №35
-     `PEC_NPS___-PconnOut` [KIP] 168,5 км; на выходе УППС Печора, после задвижки №36
-     `PEC_NPS___-Pin` [KIP] 168,5 км; на входе НПС Печора
-     `PEC_NPS___-Pout` [KIP] 168,5 км; на выходе НПС Печора
-     `PEC_NPS___State` [NPS] Печора
-     `SNCK_KP_117__` [KP] КП 116,4 км
-     `SNCK_KP_142__` [KP] КП 142,78 км
-     `SNCK_KP_165__` [KP] КП 165,89 км
-     `SNCK_KP_167__` [KP] КП 167,61 км
-     `SNCK_KP_177__` [KP] КП 177,87 км
-     `SNCK_KP_188__` [KP] КП 188,61 км
-     `SNCK_LU_117_ZDV_27-Pin` [KIP] 117,34 км; до задвижки №27
-     `SNCK_LU_117_ZDV_27-Pout` [KIP] 117,34 км; после задвижки №27
-     `SNCK_LU_117_ZDV_27_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 116,4 км.Задвижка 27
-     `SNCK_LU_142_ZDV_28-Pin` [KIP] 142,86 км; до задвижки №28
-     `SNCK_LU_142_ZDV_28-Pout` [KIP] 142,86 км; после задвижки №28
-     `SNCK_LU_142_ZDV_28_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 142,78 км.Задвижка 28
-     `SNCK_LU_165_ZDV_29-Pin` [KIP] 165,87 км; до задвижки №29
-     `SNCK_LU_165_ZDV_29-Pout` [KIP] 165,87 км; после задвижки №29
-     `SNCK_LU_165_ZDV_29_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 165,89 км.Задвижка 29
-     `SNCK_LU_165_ZDV_30_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 165,89 км.Задвижка 30
-     `SNCK_LU_165_ZDV_31-Pout` [KIP] 165,7 км; на рез. нитке р. Печора
-     `SNCK_LU_165_ZDV_31_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 165,89 км.Задвижка 31
-     `SNCK_LU_167_ZDV_32-Pin` [KIP] 167,6 км; на рез. нитке р. Печора
-     `SNCK_LU_167_ZDV_32_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 167,61 км.Задвижка 32
-     `SNCK_LU_167_ZDV_33_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 167,61 км.Задвижка 33
-     `SNCK_LU_167_ZDV_34-Pin` [KIP] 167,63 км; до задвижки №34
-     `SNCK_LU_167_ZDV_34-Pout` [KIP] 167,63 км; после задвижки №34
-     `SNCK_LU_167_ZDV_34_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 167,61 км.Задвижка 34
-     `SNCK_LU_177_ZDV_37-Pin` [KIP] 178,25 км; до задвижки №37
-     `SNCK_LU_177_ZDV_37-Pout` [KIP] 178,25 км; после задвижки №37
-     `SNCK_LU_177_ZDV_37_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 177,87 км.Задвижка 37
-     `SNCK_LU_188_ZDV_38-Pin` [KIP] 188,69 км; до задвижки №38
-     `SNCK_LU_188_ZDV_38-Pout` [KIP] 188,69 км; после задвижки №38
-     `SNCK_LU_188_ZDV_38_Status` [ZDV] ЛУ СЫНЯ-ЧИКШИНО КП 188,61 км.Задвижка 38
-     `SYN_NPS_KP` [KP] 108,5 км
-     `SYN_NPS__ZDV_1_Status` [ZDV] НПС Сыня. Задвижка 1
-     `SYN_NPS__ZDV_2_Status` [ZDV] НПС Сыня. Задвижка 2
-     `SYN_NPS___-PconnIn` [KIP] 108,5 км; на входе УППС Сыня
-     `SYN_NPS___-PconnOut` [KIP] 108,55 км; на выходе УППС Сыня, до задвижки №26
-     `SYN_NPS___-Pin` [KIP] 107,4 км; на входе НПС Сыня
-     `SYN_NPS___-Pout` [KIP] 107,4 км; на выходе НПС Сыня
-     `SYN_NPS___State` [NPS] Сыня
-     `TAE_NPS_KP` [KP] 344,59 км
-     `TAE_NPS__ZDV_1_Status` [ZDV] НПС Таежная. Задвижка 1
-     `TAE_NPS__ZDV_2_Status` [ZDV] НПС Таежная. Задвижка 2
-     `TAE_NPS___-PconnIn` [KIP] 344,59 км; на входе УППС Таежная
-     `TAE_NPS___-PconnOut` [KIP] 344,59 км; на выходе УППС Таежная
-     `TAE_NPS___-Pin` [KIP] 344,59 км; на входе НПС Таежная
-     `TAE_NPS___-Pout` [KIP] 344,59 км; на выходе НПС Таежная
-     `TAE_NPS___State` [NPS] Таежная
-     `UHSN_LU_82_ZDV_12-Pin` [KIP] 82,66 км; до задвижки №12
-     `UHT_NPS_1_KP_UU` [KP] 410,64 км
-     `UHT_NPS_1__-PconnIn` [KIP] 410,7 км; на входе в РП Ухта-1
-     `UHT_NPS_1__State_UU` [NPS] Ухта-1
-     `USA_NPS_KP` [KP] 0 км
-     `USA_NPS___-Pout` [KIP] 0 км; на выходе НПС Уса
-     `USA_NPS___State` [NPS] Уса
-     `USSN_KP_003__` [KP] КП 3,76 км
-     `USSN_KP_018__` [KP] КП 18,62 км
-     `USSN_KP_024__` [KP] КП 24,17 км
-     `USSN_KP_041__` [KP] КП 41,78 км
-     `USSN_KP_045__` [KP] КП 44,98 км
-     `USSN_KP_056__` [KP] КП 56,14 км
-     `USSN_KP_057__` [KP] КП 57,14 км
-     `USSN_KP_074__` [KP] КП 74,63 км
-     `USSN_KP_082__` [KP] КП 81,56 км
-     `USSN_KP_083__` [KP] КП 83,02 км
-     `USSN_KP_095__` [KP] КП 95,77 км
-     `USSN_LU_003_ZDV_3-Pin` [KIP] 3,78 км; до задвижки №3
-     `USSN_LU_003_ZDV_3-Pout` [KIP] 3,78 км; после задвижки №3
-     `USSN_LU_003_ZDV_3_Status` [ZDV] ЛУ УСА-СЫНЯ КП 3,76 км Задвижка 3
-     `USSN_LU_018_ZDV_5-Pin` [KIP] 18,69 км; до задвижки №5
-     `USSN_LU_018_ZDV_5-Pout` [KIP] 18,69 км; после задвижки №5
-     `USSN_LU_018_ZDV_5_Status` [ZDV] ЛУ УСА-СЫНЯ КП 18,62 км.Задвижка 5
-     `USSN_LU_024_ZDV_6-Pin` [KIP] 24,27 км; до задвижки №6
-     `USSN_LU_024_ZDV_6-Pout` [KIP] 24,27 км; после задвижки №6
-     `USSN_LU_024_ZDV_6_Status` [ZDV] ЛУ УСА-СЫНЯ КП 24,17 км.Задвижка 6
-     `USSN_LU_041_ZDV_10-Pout` [KIP] 41,95 км; на рез. нитке р. Уса
-     `USSN_LU_041_ZDV_10_Status` [ZDV] ЛУ УСА-СЫНЯ КП 41,78 км.Задвижка 10
-     `USSN_LU_041_ZDV_151_Status` [ZDV] ЛУ УСА-СЫНЯ КП 41,78 км.Задвижка 151
-     `USSN_LU_041_ZDV_8-Pin` [KIP] 41,95 км; до задвижки №8
-     `USSN_LU_041_ZDV_8-Pout` [KIP] 41,95 км; после задвижки №8
-     `USSN_LU_041_ZDV_8_Status` [ZDV] ЛУ УСА-СЫНЯ КП 41,78 км.Задвижка 8
-     `USSN_LU_041_ZDV_9_Status` [ZDV] ЛУ УСА-СЫНЯ КП 41,78 км.Задвижка 9
-     `USSN_LU_045_ZDV_11-Pin` [KIP] 45,16 км; на рез. нитке р. Уса
-     `USSN_LU_045_ZDV_11_Status` [ZDV] ЛУ УСА-СЫНЯ КП 44,98 км.Задвижка 11
-     `USSN_LU_045_ZDV_12_Status` [ZDV] ЛУ УСА-СЫНЯ КП 44,98 км.Задвижка 12
-     `USSN_LU_045_ZDV_13-Pin` [KIP] 45,16 км; до задвижки №13
-     `USSN_LU_045_ZDV_13-Pout` [KIP] 45,16 км; после задвижки №13
-     `USSN_LU_045_ZDV_13_Status` [ZDV] ЛУ УСА-СЫНЯ КП 44,98 км.Задвижка 13
-     `USSN_LU_045_ZDV_171_Status` [ZDV] ЛУ УСА-СЫНЯ КП 44,98 км.Задвижка 171
-     `USSN_LU_056_ZDV_14-Pin` [KIP] 56,24 км; до задвижки №14
-     `USSN_LU_056_ZDV_14-Pout` [KIP] 55,24 км; после задвижки №14
-     `USSN_LU_056_ZDV_14_Status` [ZDV] ЛУ УСА-СЫНЯ КП 56,09 км.Задвижка 14
-     `USSN_LU_057_ZDV_15-Pin` [KIP] 57,26 км; до задвижки №15
-     `USSN_LU_057_ZDV_15-Pout` [KIP] 57,26 км; после задвижки №15
-     `USSN_LU_057_ZDV_15_Status` [ZDV] ЛУ УСА-СЫНЯ КП 57,26 км.Задвижка 15
-     `USSN_LU_074_ZDV_16-Pin` [KIP] 74,76 км; до задвижки №16
-     `USSN_LU_074_ZDV_16-Pout` [KIP] 74,76 км; после задвижки №16
-     `USSN_LU_074_ZDV_16_Status` [ZDV] ЛУ УСА-СЫНЯ 74,63 км.Задвижка 16
-     `USSN_LU_082_ZDV_17-Pin` [KIP] 81,4 км; до задвижки №17
-     `USSN_LU_082_ZDV_17-Pout` [KIP] 81,4 км; после задвижки №17
-     `USSN_LU_082_ZDV_17_Status` [ZDV] ЛУ УСА-СЫНЯ 81,56 км.Задвижка 17
-     `USSN_LU_082_ZDV_18_Status` [ZDV] ЛУ УСА-СЫНЯ 81,56 км.Задвижка 18
-     `USSN_LU_082_ZDV_19-Pout` [KIP] 81 км; на рез. нитке р. Сыня
-     `USSN_LU_082_ZDV_19_Status` [ZDV] ЛУ УСА-СЫНЯ 81,56 км.Задвижка 19
-     `USSN_LU_082_ZDV_251_Status` [ZDV] ЛУ УСА-СЫНЯ 81,56 км.Задвижка 251
-     `USSN_LU_083_ZDV_20-Pin` [KIP] 82 км; на рез. нитке р. Сыня
-     `USSN_LU_083_ZDV_20_Status` [ZDV] ЛУ УСА-СЫНЯ 83,02 км.Задвижка 20
-     `USSN_LU_083_ZDV_21_Status` [ZDV] ЛУ УСА-СЫНЯ 83,02 км.Задвижка 21
-     `USSN_LU_083_ZDV_22-Pin` [KIP] 83,08 км; до задвижки №22
-     `USSN_LU_083_ZDV_22-Pout` [KIP] 83,08 км; после задвижки №22
-     `USSN_LU_083_ZDV_22_Status` [ZDV] ЛУ УСА-СЫНЯ 83,02 км.Задвижка 22
-     `USSN_LU_083_ZDV_267_Status` [ZDV] ЛУ УСА-СЫНЯ 83,02 км.Задвижка 267
-     `USSN_LU_095_ZDV_23-Pin` [KIP] 95,06 км; до задвижки №23
-     `USSN_LU_095_ZDV_23-Pout` [KIP] 95,06 км; после задвижки №23
-     `USSN_LU_095_ZDV_23_Status` [ZDV] ЛУ УСА-СЫНЯ КП 95,77 км.Задвижка 23
-     `UU_MN__GRZDV_NPS_CHIKSHINO` [GRZDV] Уса-Сыня. Сегмент НПС Чикшино.
-     `UU_MN__GRZDV_NPS_PECHORA` [GRZDV] Уса-Сыня. Сегмент НПС Печора.
-     `UU_MN__GRZDV_NPS_SYNYA` [GRZDV] Уса-Сыня. Сегмент НПС Сыня.
-     `UU_MN__GRZDV_NPS_TAEZHNAYA` [GRZDV] Уса-Сыня. Сегмент НПС Таежная.
-     `UU_MN__GRZDV_NPS_ZELENOBORSK` [GRZDV] Уса-Сыня. Сегмент НПС Зеленоборск.
-     `UU_MN__GRZDV_R_BSYNYA_MAIN` [GRZDV] Уса-Сыня. Основной сегмент река Большая Сыня.
-     `UU_MN__GRZDV_R_BSYNYA_RESERVE` [GRZDV] Уса-Сыня. Резервный сегмент река Большая Сыня.
-     `UU_MN__GRZDV_R_BSYNYA_RESERVE_GRP_1` [GRZDV] Уса-Сыня. Резервный сегмент река Большая Сыня. Группа задвижек 18, 251 и 19.
-     `UU_MN__GRZDV_R_BSYNYA_RESERVE_GRP_1_1` [GRZDV] Уса-Сыня. Резервный сегмент река Большая Сыня. Группа задвижек 251 и 19.
-     `UU_MN__GRZDV_R_BSYNYA_RESERVE_GRP_2` [GRZDV] Уса-Сыня. Резервный сегмент река Большая Сыня. Группа задвижек 20, 267 и 21.
-     `UU_MN__GRZDV_R_BSYNYA_RESERVE_GRP_2_1` [GRZDV] Уса-Сыня. Резервный сегмент река Большая Сыня. Группа задвижек 267 и 20.
-     `UU_MN__GRZDV_R_CHIKSHINA_MAIN` [GRZDV] Уса-Сыня. Основной сегмент река Чикшина.
-     `UU_MN__GRZDV_R_CHIKSHINA_RESERVE` [GRZDV] Уса-Сыня. Резервный сегмент река Чикшина.
-     `UU_MN__GRZDV_R_CHIKSHINA_RESERVE_GRP_1` [GRZDV] Уса-Сыня. Резервный сегмент река Чикшина. Группа задвижек 43 и 44.
-     `UU_MN__GRZDV_R_CHIKSHINA_RESERVE_GRP_2` [GRZDV] Уса-Сыня. Резервный сегмент река Чикшина. Группа задвижек 45 и 46.
-     `UU_MN__GRZDV_R_IZHMA_MAIN` [GRZDV] Уса-Сыня. Основной сегмент река Ижма.
-     `UU_MN__GRZDV_R_IZHMA_RESERVE` [GRZDV] Уса-Сыня. Резервный сегмент река Ижма.
-     `UU_MN__GRZDV_R_IZHMA_RESERVE_GRP_1` [GRZDV] Уса-Сыня. Резервный сегмент река Ижма. Группа задвижек 67, 552 и 68.
-     `UU_MN__GRZDV_R_IZHMA_RESERVE_GRP_1_1` [GRZDV] Уса-Сыня. Резервный сегмент река Ижма. Группа задвижек 552 и 68.
-     `UU_MN__GRZDV_R_IZHMA_RESERVE_GRP_2` [GRZDV] Уса-Сыня. Резервный сегмент река Ижма. Группа задвижек 69, 566, 567 и 70.
-     `UU_MN__GRZDV_R_IZHMA_RESERVE_GRP_2_1` [GRZDV] Уса-Сыня. Резервный сегмент река Ижма. Группа задвижек 69, 566 и 567.
-     `UU_MN__GRZDV_R_IZHMA_RESERVE_GRP_2_2` [GRZDV] Уса-Сыня. Резервный сегмент река Ижма. Группа задвижек 566 и 567.
-     `UU_MN__GRZDV_R_PECHORA_MAIN` [GRZDV] Уса-Сыня. Основной сегмент река Печора.
-     `UU_MN__GRZDV_R_PECHORA_RESERVE` [GRZDV] Уса-Сыня. Резервный сегмент река Печора.
-     `UU_MN__GRZDV_R_PECHORA_RESERVE_GRP_1` [GRZDV] Уса-Сыня. Резервный сегмент река Печора. Группа задвижек 30 и 31.
-     `UU_MN__GRZDV_R_PECHORA_RESERVE_GRP_2` [GRZDV] Уса-Сыня. Резервный сегмент река Печора. Группа задвижек 32 и 33.
-     `UU_MN__GRZDV_R_USA_MAIN` [GRZDV] Уса-Сыня. Основной сегмент река Уса.
-     `UU_MN__GRZDV_R_USA_RESERVE` [GRZDV] Уса-Сыня. Резервный сегмент река Уса.
-     `UU_MN__GRZDV_R_USA_RESERVE_GRP_1` [GRZDV] Уса-Сыня. Резервный сегмент река Уса. Группа задвижек 9, 10 и 151.
-     `UU_MN__GRZDV_R_USA_RESERVE_GRP_1_1` [GRZDV] Уса-Сыня. Резервный сегмент река Уса. Группа задвижек 151 и 10.
-     `UU_MN__GRZDV_R_USA_RESERVE_GRP_2` [GRZDV] Уса-Сыня. Резервный сегмент река Уса. Группа задвижек 11, 12 и 171.
-     `UU_MN__GRZDV_R_USA_RESERVE_GRP_2_1` [GRZDV] Уса-Сыня. Резервный сегмент река Уса. Группа задвижек 11 и 171.
-     `UU_MN__PLTM_CHIKSHINO` [PLTM] Плотномер Чикшино
-     `UU_MN__PLTM_USA_` [PLTM] Плотномер Уса
-     `UU_MN__SGLU_NPS_CHIKSHINO` [SGLU] Уса-Сыня. Сегмент в НПС Чикшино.
-     `UU_MN__SGLU_NPS_CHIKSHINO_TO_R_CHIKSHINA` [SGLU] Уса-Сыня. Сегмент от НПС Чикшино до реки Чикшина
-     `UU_MN__SGLU_NPS_PECHORA` [SGLU] Уса-Сыня. Сегмент в НПС Печора.
-     `UU_MN__SGLU_NPS_PECHORA_TO_NPS_CHIKSHINO` [SGLU] Уса-Сыня. Сегмент от НПС Печора до НПС Чикшино.
-     `UU_MN__SGLU_NPS_SYNYA` [SGLU] Уса-Сыня. Сегмент в НПС Сыня.
-     `UU_MN__SGLU_NPS_SYNYA_TECH` [SGLU] НПС Сыня. Сегмент технологический
-     `UU_MN__SGLU_NPS_SYNYA_TO_R_PECHORA` [SGLU] Уса-Сыня. Сегмент от НПС Сыня до реки Печора.
-     `UU_MN__SGLU_NPS_TAEZHNAYA` [SGLU] Уса-Сыня. Сегмент в НПС Таежная.
-     `UU_MN__SGLU_NPS_TAEZHNAYA_TO_R_IZHMA` [SGLU] Уса-Сыня. Сегмент от НПС Таежная до реки Ижма.
-     `UU_MN__SGLU_NPS_TAE_TECH` [SGLU] НПС Таежная. Сегмент технологический
-     `UU_MN__SGLU_NPS_USA_TECH` [SGLU] НПС Уса. Сегмент технологический
-     `UU_MN__SGLU_NPS_USA_TO_R_USA` [SGLU] Уса-Сыня. Сегмент от НПС Уса до реки Уса.
-     `UU_MN__SGLU_NPS_ZELENOBORSK` [SGLU] Уса-Сыня. Сегмент в НПС Зеленоборск.
-     `UU_MN__SGLU_NPS_ZELENOBORSK_TO_NPS_TAEZHNAYA` [SGLU] Уса-Сыня. Сегмент от НПС Зеленоборск до НПС Таежная.
-     `UU_MN__SGLU_R_BSYNYA_MAIN` [SGLU] Уса-Сыня. Основной сегмент река Большая Сыня.
-     `UU_MN__SGLU_R_BSYNYA_RESERVE` [SGLU] Уса-Сыня. Резервный сегмент река Большая Сыня.
-     `UU_MN__SGLU_R_CHIKSHINA_MAIN` [SGLU] Уса-Сыня. Основной сегмент река Чикшина.
-     `UU_MN__SGLU_R_CHIKSHINA_RESERVE` [SGLU] Уса-Сыня. Резервный сегмент река Чикшина.
-     `UU_MN__SGLU_R_CHIKSHINA_TO_NPS_ZELENOBORSK` [SGLU] Уса-Сыня. Сегмент от реки Чикшина до НПС Зеленоборск.
-     `UU_MN__SGLU_R_IZHMA_MAIN` [SGLU] Уса-Сыня. Основной сегмент река Ижма.
-     `UU_MN__SGLU_R_IZHMA_RESERVE` [SGLU] Уса-Сыня. Резервный сегмент река Ижма.
-     `UU_MN__SGLU_R_IZHMA_TO_NPS_UHTA_1` [SGLU] Уса-Сыня. Сегмент от реки Ижма до НПС Ухта.
-     `UU_MN__SGLU_R_PECHORA_MAIN` [SGLU] Уса-Сыня. Основной сегмент река Печора.
-     `UU_MN__SGLU_R_PECHORA_RESERVE` [SGLU] Уса-Сыня. Резервный сегмент река Печора.
-     `UU_MN__SGLU_R_PECHORA_TO_NPS_PECHORA` [SGLU] Уса-Сыня. Сегмент от реки Печора до НПС Печора.
-     `UU_MN__SGLU_R_SYNYA_TO_NPS_SYNYA` [SGLU] Уса-Сыня. Сегмент от реки Сыня до НПС Сыня.
-     `UU_MN__SGLU_R_USA_MAIN` [SGLU] Уса-Сыня. Основной сегмент река Уса.
-     `UU_MN__SGLU_R_USA_RESERVE` [SGLU] Уса-Сыня. Резервный сегмент река Уса.
-     `UU_MN__SGLU_R_USA_TO_R_BSYNYA` [SGLU] Уса-Сыня. Сегмент от реки Уса до реки Большая Сыня.
-     `UU_MN__UR_USA_` [UR] Расходомер Уса
-     `ZEL_NPS_KP` [KP] 289,13 км
-     `ZEL_NPS__ZDV_1_Status` [ZDV] НПС Зеленоборск. Задвижка 1
-     `ZEL_NPS__ZDV_2_Status` [ZDV] НПС Зеленоборск. Задвижка 2
-     `ZEL_NPS__ZDV_51_Status` [ZDV] НПС ЗЕЛЕНОБОРСК.Задвижка 51
-     `ZEL_NPS__ZDV_54_Status` [ZDV] НПС ЗЕЛЕНОБОРСК.Задвижка 54
-     `ZEL_NPS___-PconnIn` [KIP] 289,13 км; на входе УППС Зелоноборск
-     `ZEL_NPS___-PconnOut` [KIP] 289,13 км; на выходе УППС Зелоноборск
-     `ZEL_NPS___-Pin` [KIP] 286,8 км; на входе НПС Зелоноборск
-     `ZEL_NPS___-Pout` [KIP] 286,8 км; на выходе НПС Зеленоборск
-     `ZEL_NPS___State` [NPS] Зеленоборск
-     `ZLUH_KP_301__` [KP] КП 301,2 км
-     `ZLUH_KP_328__` [KP] КП 328,98 км
-     `ZLUH_KP_348__` [KP] КП 349,19 км
-     `ZLUH_KP_366__` [KP] КП 367,29 км
-     `ZLUH_KP_380__` [KP] КП 380,98 км
-     `ZLUH_KP_391__` [KP] КП 391,84 км
-     `ZLUH_KP_407__` [KP] КП 407,71 км
-     `ZLUH_KP_408__` [KP] КП 408,84 км
-     `ZLUH_LU_301_ZDV_55-Pin` [KIP] 301,67 км; до задвижки №55
-     `ZLUH_LU_301_ZDV_55-Pout` [KIP] 301,67 км; после задвижки №55
-     `ZLUH_LU_301_ZDV_55_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 301,2 км.Задвижка 55
-     `ZLUH_LU_328_ZDV_58-Pin` [KIP] 328,66 км; до задвижки №58
-     `ZLUH_LU_328_ZDV_58-Pout` [KIP] 328,66 км; после задвижки №58
-     `ZLUH_LU_328_ZDV_58_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 328,98 км.Задвижка 58
-     `ZLUH_LU_348_ZDV_61-Pin` [KIP] 348,78 км; до задвижки №61
-     `ZLUH_LU_348_ZDV_61-Pout` [KIP] 348,78 км; после задвижки №61
-     `ZLUH_LU_348_ZDV_61_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 349,19 км.Задвижка 61
-     `ZLUH_LU_366_ZDV_63-Pin` [KIP] 366,99 км; до задвижки №63
-     `ZLUH_LU_366_ZDV_63-Pout` [KIP] 366,99 км; после задвижки №63
-     `ZLUH_LU_366_ZDV_63_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 367,29 км.Задвижка 63
-     `ZLUH_LU_380_ZDV_64-Pin` [KIP] 380,49 км; до задвижки №64
-     `ZLUH_LU_380_ZDV_64-Pout` [KIP] 380,49 км; после задвижки №64
-     `ZLUH_LU_380_ZDV_64_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 380,98 км.Задвижка 64
-     `ZLUH_LU_391_ZDV_65-Pin` [KIP] 391,34 км; до задвижки №65
-     `ZLUH_LU_391_ZDV_65-Pout` [KIP] 391,34 км; после задвижки №65
-     `ZLUH_LU_391_ZDV_65_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 391,84 км.Задвижка 65
-     `ZLUH_LU_407_ZDV_552_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 407,71 км.Задвижка 552
-     `ZLUH_LU_407_ZDV_66-Pin` [KIP] 408,18 км; до задвижки №66
-     `ZLUH_LU_407_ZDV_66-Pout` [KIP] 408,18 км; после задвижки №66
-     `ZLUH_LU_407_ZDV_66_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 407,71 км.Задвижка 66
-     `ZLUH_LU_407_ZDV_67_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 407,71 км.Задвижка 67
-     `ZLUH_LU_407_ZDV_68-Pout` [KIP] 408,18 км;  на рез. нитке р. Ижма
-     `ZLUH_LU_407_ZDV_68_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 407,71 км.Задвижка 68
-     `ZLUH_LU_408_ZDV_566_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 408,84 км.Задвижка 566
-     `ZLUH_LU_408_ZDV_567_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 408,84 км.Задвижка 567
-     `ZLUH_LU_408_ZDV_69-Pin` [KIP] 408,84 км;  на рез. нитке р. Ижма
-     `ZLUH_LU_408_ZDV_69_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 408,84 км.Задвижка 69
-     `ZLUH_LU_408_ZDV_70_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 408,84 км.Задвижка 70
-     `ZLUH_LU_408_ZDV_71-Pin` [KIP] 408,84 км; до задвижки №71
-     `ZLUH_LU_408_ZDV_71-Pout` [KIP] 408,84 км; после задвижки №71
-     `ZLUH_LU_408_ZDV_71_Status` [ZDV] ЛУ ЗЕЛЕНОБОРСК-УХТА КП 408,84 км.Задвижка 71
- `UY_MN___` [MT] МН Ухта-Ярославль
-   `UY_MN__LU_PY` [LU] ТУ Приводино-Ярославль
-     `GRJR_KP_1003__` [KP] КП 1005,5 км
-     `GRJR_KP_1007-6__` [KP] КП 1009,51 км
-     `GRJR_KP_1007-9__` [KP] КП 1009,83 км
-     `GRJR_KP_1027__` [KP] КП 1029,08 км
-     `GRJR_KP_1045__` [KP] КП 1047,16 км
-     `GRJR_KP_1075__` [KP] КП 1077,22 км
-     `GRJR_KP_1097__` [KP] КП 1098,24 км
-     `GRJR_KP_1098__` [KP] КП 1101,16 км
-     `GRJR_KP_1116__` [KP] КП 1118,5 км
-     `GRJR_KP_978__` [KP] КП 980,24 км
-     `GRJR_LU_1003_ZDV_129-Pin` [KIP] 1005,5 км; до задвижки №129
-     `GRJR_LU_1003_ZDV_129-Pout` [KIP] 1005,5 км; после задвижки №129
-     `GRJR_LU_1003_ZDV_129_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1005,5 км.Задвижка 129
-     `GRJR_LU_1007-6_ZDV_130-Pin` [KIP] 1009,49 км; до задвижки №130
-     `GRJR_LU_1007-6_ZDV_130-Pout` [KIP] 1009,49 км; после задвижки №130
-     `GRJR_LU_1007-6_ZDV_130_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1009,51 км.Задвижка 130
-     `GRJR_LU_1007-9_ZDV_131-Pin` [KIP] 1009,86 км; до задвижки №131
-     `GRJR_LU_1007-9_ZDV_131-Pout` [KIP] 1009,86 км; после задвижки №131
-     `GRJR_LU_1007-9_ZDV_131_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1009,83 км.Задвижка 131
-     `GRJR_LU_1027_ZDV_132-Pin` [KIP] 1029,43 км; до задвижки №132
-     `GRJR_LU_1027_ZDV_132-Pout` [KIP] 1029,43 км; после задвижки №132
-     `GRJR_LU_1027_ZDV_132_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1029,08 км.Задвижка 132
-     `GRJR_LU_1045_ZDV_134-Pin` [KIP] 1047,16 км; до задвижки №134
-     `GRJR_LU_1045_ZDV_134-Pout` [KIP] 1047,16 км; после задвижки №134
-     `GRJR_LU_1045_ZDV_134_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1047,16 км.Задвижка 134
-     `GRJR_LU_1075_ZDV_136-Pin` [KIP] 1077,22 км; до задвижки №136
-     `GRJR_LU_1075_ZDV_136-Pout` [KIP] 1077,22 км; после задвижки №136
-     `GRJR_LU_1075_ZDV_136_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1077,22 км.Задвижка 136
-     `GRJR_LU_1097A_ZDV_13-8_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 13-8
-     `GRJR_LU_1097_ZDV_137-1_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 137/1
-     `GRJR_LU_1097_ZDV_137-Pin` [KIP] 1099,27 км; до задвижки №137
-     `GRJR_LU_1097_ZDV_137-Pout` [KIP] 1099,27 км; после задвижки №137
-     `GRJR_LU_1097_ZDV_137_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 137
-     `GRJR_LU_1097_ZDV_138-1_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 138/1
-     `GRJR_LU_1097_ZDV_138-2_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 138/2
-     `GRJR_LU_1097_ZDV_138_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 138
-     `GRJR_LU_1097_ZDV_139-Pout` [KIP] 1099,27 км;  на рез. нитке р. Волга
-     `GRJR_LU_1097_ZDV_139_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 139
-     `GRJR_LU_1097_ZDV_951_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 951
-     `GRJR_LU_1097_ZDV_952_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1098,99 км.Задвижка 952
-     `GRJR_LU_1098A_ZDV_14-7_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 14-7
-     `GRJR_LU_1098_ZDV_140-Pin` [KIP] 1100,73 км;  на рез. нитке р. Волга
-     `GRJR_LU_1098_ZDV_140_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 140
-     `GRJR_LU_1098_ZDV_141-1_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 141/1
-     `GRJR_LU_1098_ZDV_141-2_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 141/2
-     `GRJR_LU_1098_ZDV_141_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 141
-     `GRJR_LU_1098_ZDV_142-1_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 142/1
-     `GRJR_LU_1098_ZDV_142-Pin` [KIP] 1100,73 км; до задвижки №142
-     `GRJR_LU_1098_ZDV_142-Pout` [KIP] 1100,73 км; после задвижки №142
-     `GRJR_LU_1098_ZDV_142_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 142
-     `GRJR_LU_1098_ZDV_965_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 965
-     `GRJR_LU_1098_ZDV_966_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1100,73 км.Задвижка 966
-     `GRJR_LU_1116_ZDV_144-Pin` [KIP] 1118,5 км; до задвижки №144
-     `GRJR_LU_1116_ZDV_144-Pout` [KIP] 1118,5 км; после задвижки №144
-     `GRJR_LU_1116_ZDV_144_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 1118,5 км.Задвижка 144
-     `GRJR_LU_978_ZDV_128-Pin` [KIP] 980,42 км; до задвижки №128
-     `GRJR_LU_978_ZDV_128-Pout` [KIP] 980,42 км; после задвижки №128
-     `GRJR_LU_978_ZDV_128_Status` [ZDV] ЛУ ГРЯЗОВЕЦ-ЯРОСЛАВЛЬ КП 980,24 км.Задвижка 128
-     `GRY_NPS_KP` [KP] 962,417 км
-     `GRY_NPS__ZDV_1_Status` [ZDV] НПС Грязовец. Задвижка 1
-     `GRY_NPS__ZDV_2_Status` [ZDV] НПС Грязовец. Задвижка 2
-     `GRY_NPS___-PconnIn` [KIP] 962,417 км; на входе УППС Грязовец, до задвижки №125
-     `GRY_NPS___-PconnOut` [KIP] 962,417 км; на выходе УППС Грязовец
-     `GRY_NPS___-Pin` [KIP] 962,417 км; на входе НПС Грязовец
-     `GRY_NPS___-Pout` [KIP] 962,417 км; на выходе НПС Грязовец
-     `GRY_NPS___State` [NPS] Грязовец
-     `JAR_PSN__ZDV_1000_Status` [ZDV] УСН ЯРОСЛАВЛЬ.Задвижка 147 (3)
-     `JAR_PSN__ZDV_1003_Status` [ZDV] УСН ЯРОСЛАВЛЬ.Задвижка 148 (12)
-     `JAR_PSN__ZDV_1007_Status` [ZDV] УСН ЯРОСЛАВЛЬ.Задвижка 1007 (9)
-     `JAR_PSN__ZDV_146_Status` [ZDV] УСН ЯРОСЛАВЛЬ.Задвижка 146 (7)
-     `NKPG_KP_668-6A__` [KP] КП 670,41 км
-     `NKPG_KP_668-6__` [KP] КП 670,41 км
-     `NKPG_KP_668-9A__` [KP] КП 670,78 км
-     `NKPG_KP_668-9__` [KP] КП 670,78 км
-     `NKPG_KP_683__` [KP] КП 684,83 км
-     `NKPG_KP_708__` [KP] КП 709,95 км
-     `NKPG_KP_726__` [KP] КП 727,93 км
-     `NKPG_KP_749__` [KP] КП 751,37 км
-     `NKPG_KP_773__` [KP] КП 775,62 км
-     `NKPG_KP_788__` [KP] КП 790,66 км
-     `NKPG_KP_789__` [KP] КП 791,34 км
-     `NKPG_LU_668-6A_ZDV_82_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,41 км.Задвижка 82
-     `NKPG_LU_668-6A_ZDV_84-Pout` [KIP] 670.41 км;  на рез. нитке р. Уфтюга
-     `NKPG_LU_668-6A_ZDV_84_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,41 км.Задвижка 84
-     `NKPG_LU_668-6_ZDV_650_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,41 км.Задвижка 650
-     `NKPG_LU_668-6_ZDV_660_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,41 км.Задвижка 660
-     `NKPG_LU_668-6_ZDV_82-Pin` [KIP] 669,96 км; до задвижки №82
-     `NKPG_LU_668-6_ZDV_82-Pout` [KIP] 669,96 км; после задвижки №82
-     `NKPG_LU_668-6_ZDV_82_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,41 км.Задвижка 82
-     `NKPG_LU_668-6_ZDV_83-1_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,41 км.Задвижка 83-1
-     `NKPG_LU_668-6_ZDV_83_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,41 км.Задвижка 83
-     `NKPG_LU_668-9A_ZDV_85-Pin` [KIP] 670,75 км;  на рез. нитке р. Уфтюга
-     `NKPG_LU_668-9A_ZDV_85_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,78 км.Задвижка 85
-     `NKPG_LU_668-9A_ZDV_87_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,78 км.Задвижка 87
-     `NKPG_LU_668-9_ZDV_662_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,78 км.Задвижка 662
-     `NKPG_LU_668-9_ZDV_671_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,78 км.Задвижка 671
-     `NKPG_LU_668-9_ZDV_86-1_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,78 км.Задвижка 86-1
-     `NKPG_LU_668-9_ZDV_86_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,78 км.Задвижка 86
-     `NKPG_LU_668-9_ZDV_87-Pin` [KIP] 670,3 км; до задвижки №87
-     `NKPG_LU_668-9_ZDV_87-Pout` [KIP] 670,3 км; после задвижки №87
-     `NKPG_LU_668-9_ZDV_87_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 670,78 км.Задвижка 87
-     `NKPG_LU_683_ZDV_88-Pin` [KIP] 684,38 км; до задвижки №88
-     `NKPG_LU_683_ZDV_88-Pout` [KIP] 684,38 км; после задвижки №88
-     `NKPG_LU_683_ZDV_88_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 684,83 км.Задвижка 88
-     `NKPG_LU_708_ZDV_89-Pin` [KIP] 709,51 км; до задвижки №89
-     `NKPG_LU_708_ZDV_89-Pout` [KIP] 709,51 км; после задвижки №89
-     `NKPG_LU_708_ZDV_89_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 709,95 км.Задвижка 89
-     `NKPG_LU_726_ZDV_90-Pin` [KIP] 727,49 км; до задвижки №90
-     `NKPG_LU_726_ZDV_90-Pout` [KIP] 727,49 км; после задвижки №90
-     `NKPG_LU_726_ZDV_90_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 727,93 км.Задвижка 90
-     `NKPG_LU_749_ZDV_91-Pin` [KIP] 750,92 км; до задвижки №91
-     `NKPG_LU_749_ZDV_91-Pout` [KIP] 750,92 км; после задвижки №91
-     `NKPG_LU_749_ZDV_91_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 751,37 км.Задвижка 91
-     `NKPG_LU_773_ZDV_93-Pin` [KIP] 775,17 км; до задвижки №93
-     `NKPG_LU_773_ZDV_93-Pout` [KIP] 775,17 км; после задвижки №93
-     `NKPG_LU_773_ZDV_93_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 775,62 км.Задвижка 93
-     `NKPG_LU_788_ZDV_94-Pin` [KIP] 790,21 км; до задвижки №94
-     `NKPG_LU_788_ZDV_94-Pout` [KIP] 790,21 км; после задвижки №94
-     `NKPG_LU_788_ZDV_94_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 790,66 км.Задвижка 94
-     `NKPG_LU_789_ZDV_95-Pin` [KIP] 790,89 км; до задвижки №95
-     `NKPG_LU_789_ZDV_95-Pout` [KIP] 790,89 км; после задвижки №95
-     `NKPG_LU_789_ZDV_95_Status` [ZDV] ЛУ НЮКСЕНИЦА-ПОГОРЕЛОВО КП 791,34 км.Задвижка 95
-     `NUK_NPS_KP` [KP] 660,447 км
-     `NUK_NPS__ZDV_1_Status` [ZDV] НПС Нюксеница. Задвижка 1
-     `NUK_NPS__ZDV_2_Status` [ZDV] НПС Нюксеница. Задвижка 2
-     `NUK_NPS___-PconnIn` [KIP] 660,447 км; на входе УППС Нюксеница, перед задвижкой №80
-     `NUK_NPS___-PconnOut` [KIP] 660,447 км; на выходе УППС Нюксеница
-     `NUK_NPS___-Pin` [KIP] 660,447 км; на входе НПС Нюксеница
-     `NUK_NPS___-Pout` [KIP] 660,447 км; на выходе НПС Нюксеница
-     `NUK_NPS___State` [NPS] Нюксеница
-     `PGGR_KP_822__` [KP] КП 824,35 км
-     `PGGR_KP_823__` [KP] КП 824,81 км
-     `PGGR_KP_836__` [KP] КП 838,67 км
-     `PGGR_KP_859__` [KP] КП 861,23 км
-     `PGGR_KP_860__` [KP] КП 861,97 км
-     `PGGR_KP_880__` [KP] КП 882,38 км
-     `PGGR_KP_900__` [KP] КП 902,28 км
-     `PGGR_KP_917__` [KP] КП 919,6 км
-     `PGGR_KP_929__` [KP] КП 931,01 км
-     `PGGR_LU_822_ZDV_101-Pin` [KIP] 823,89 км; до задвижки №101
-     `PGGR_LU_822_ZDV_101-Pout` [KIP] 823,89 км; после задвижки №101
-     `PGGR_LU_822_ZDV_101_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 824,35 км.Задвижка 101
-     `PGGR_LU_822_ZDV_102_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 824,35 км.Задвижка 102
-     `PGGR_LU_822_ZDV_103-Pout` [KIP] 824,35 км;  на рез. нитке р. Шонтас
-     `PGGR_LU_822_ZDV_103_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 824,35 км.Задвижка 103
-     `PGGR_LU_823_ZDV_104-Pin` [KIP] 824,81 км; на рез. нитке р. Шонтас
-     `PGGR_LU_823_ZDV_104_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 824,81 км.Задвижка 104
-     `PGGR_LU_823_ZDV_105_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 824,81 км.Задвижка 105
-     `PGGR_LU_823_ZDV_106-Pin` [KIP] 824,35 км; до задвижки №106
-     `PGGR_LU_823_ZDV_106-Pout` [KIP] 824,35 км; после задвижки №106
-     `PGGR_LU_823_ZDV_106_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 824,81 км.Задвижка 106
-     `PGGR_LU_836_ZDV_107-Pin` [KIP] 838,21 км; до задвижки №107
-     `PGGR_LU_836_ZDV_107-Pout` [KIP] 838,21 км; после задвижки №107
-     `PGGR_LU_836_ZDV_107_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 838,67 км.Задвижка 107
-     `PGGR_LU_836_ZDV_108_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 838,67 км.Задвижка 108
-     `PGGR_LU_837_ZDV_111_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 839,7 км.Задвижка 111
-     `PGGR_LU_859_ZDV_114-Pin` [KIP] 860,78 км; до задвижки №114
-     `PGGR_LU_859_ZDV_114-Pout` [KIP] 860,78 км; после задвижки №114
-     `PGGR_LU_859_ZDV_114_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 861,23 км.Задвижка 114
-     `PGGR_LU_859_ZDV_115_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 861,23 км.Задвижка 115
-     `PGGR_LU_859_ZDV_116-Pout` [KIP] 834,8 км;  на рез. нитке р. Шаболга
-     `PGGR_LU_859_ZDV_116_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 861,23 км.Задвижка 116
-     `PGGR_LU_859_ZDV_851_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 861,23 км.Задвижка 851
-     `PGGR_LU_860_ZDV_117-Pin` [KIP] 835,2 км;  на рез. нитке р. Шаболга
-     `PGGR_LU_860_ZDV_117_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 861,97 км.Задвижка 117
-     `PGGR_LU_860_ZDV_118_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 861,97 км.Задвижка 118
-     `PGGR_LU_860_ZDV_119-Pin` [KIP] 861,51 км; до задвижки №119
-     `PGGR_LU_860_ZDV_119-Pout` [KIP] 861,51 км; после задвижки №119
-     `PGGR_LU_860_ZDV_119_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 861,97 км.Задвижка 119
-     `PGGR_LU_860_ZDV_870_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 861,97 км.Задвижка 870
-     `PGGR_LU_880_ZDV_120-Pin` [KIP] 881,93 км; до задвижки №120
-     `PGGR_LU_880_ZDV_120-Pout` [KIP] 881,93 км; после задвижки №120
-     `PGGR_LU_880_ZDV_120_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 882,38 км.Задвижка 120
-     `PGGR_LU_900_ZDV_121-Pin` [KIP] 902,27 км; до задвижки №121
-     `PGGR_LU_900_ZDV_121-Pout` [KIP] 902,27 км; после задвижки №121
-     `PGGR_LU_900_ZDV_121_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 902,28 км.Задвижка 121
-     `PGGR_LU_917_ZDV_122-Pin` [KIP] 919,15 км; до задвижки №122
-     `PGGR_LU_917_ZDV_122-Pout` [KIP] 919,15 км; после задвижки №122
-     `PGGR_LU_917_ZDV_122_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 919,6 км.Задвижка 122
-     `PGGR_LU_929_ZDV_123-Pin` [KIP] 931,07 км; до задвижки №123
-     `PGGR_LU_929_ZDV_123-Pout` [KIP] 931,07 км; после задвижки №123
-     `PGGR_LU_929_ZDV_123_Status` [ZDV] ЛУ ПОГОРЕЛОВО-ГРЯЗОВЕЦ КП 931,01 км.Задвижка 123
-     `POG_NPS_KP` [KP] 815,052 км
-     `POG_NPS__ZDV_1_Status` [ZDV] НПС Погорелово. Задвижка 1
-     `POG_NPS__ZDV_2_Status` [ZDV] НПС Погорелово. Задвижка 2
-     `POG_NPS___-PconnIn` [KIP] 815,052 км; на входе УППС Погорелово, после задвижки №97
-     `POG_NPS___-PconnOut` [KIP] 815,052 км; на выходе узла УППС Погорелово, до задвижки №100
-     `POG_NPS___-Pin` [KIP] 815,052 км; на входе НПС Погорелово
-     `POG_NPS___-Pout` [KIP] 815,052 км; на выходе НПС Погорелово
-     `POG_NPS___State` [NPS] Погорелово
-     `PRI_NPS_KP_PY` [KP] 517,265 км
-     `PRI_NPS___-PconnOut` [KIP] 517,265 км; на выходе УППС Приводино, до задвижки №73
-     `PRI_NPS___-Pout` [KIP] 517,265 км; на выходе НПС Приводино
-     `PRI_NPS___State_PY` [NPS] Приводино
-     `PRNK_KP_537__` [KP] КП 538,84 км
-     `PRNK_KP_555__` [KP] КП 557,33 км
-     `PRNK_KP_586__` [KP] КП 587,57 км
-     `PRNK_KP_588__` [KP] КП 589,58 км
-     `PRNK_KP_616__` [KP] КП 617,39 км
-     `PRNK_KP_646__` [KP] КП 648,19 км
-     `PRNK_LU_537_ZDV_74-Pin` [KIP] 538,82 км; до задвижки №74
-     `PRNK_LU_537_ZDV_74-Pout` [KIP] 538,82 км; после задвижки №74
-     `PRNK_LU_537_ZDV_74_Status` [ZDV] ЛУ ПРИВОДИНО-НЮКСЕНИЦА КП 538,84 км.Задвижка 74
-     `PRNK_LU_555_ZDV_75-Pin` [KIP] 557,31 км; до задвижки №75
-     `PRNK_LU_555_ZDV_75-Pout` [KIP] 557,31 км; после задвижки №75
-     `PRNK_LU_555_ZDV_75_Status` [ZDV] ЛУ ПРИВОДИНО-НЮКСЕНИЦА КП 557,33 км.Задвижка 75
-     `PRNK_LU_586_ZDV_76-Pin` [KIP] 587,55 км; до задвижки №76
-     `PRNK_LU_586_ZDV_76-Pout` [KIP] 587,55 км; после задвижки №76
-     `PRNK_LU_586_ZDV_76_Status` [ZDV] ЛУ ПРИВОДИНО-НЮКСЕНИЦА КП 587,57 км.Задвижка 76
-     `PRNK_LU_588_ZDV_77-Pin` [KIP] 589,56 км; до задвижки №77
-     `PRNK_LU_588_ZDV_77-Pout` [KIP] 589,56 км; после задвижки №77
-     `PRNK_LU_588_ZDV_77_Status` [ZDV] ЛУ ПРИВОДИНО-НЮКСЕНИЦА КП 589,58 км.Задвижка 77
-     `PRNK_LU_616_ZDV_78-Pin` [KIP] 617,36 км; до задвижки №78
-     `PRNK_LU_616_ZDV_78-Pout` [KIP] 617,36 км; после задвижки №78
-     `PRNK_LU_616_ZDV_78_Status` [ZDV] ЛУ ПРИВОДИНО-НЮКСЕНИЦА КП 617,39 км.Задвижка 78
-     `PRNK_LU_646_ZDV_79-Pin` [KIP] 648,17 км; до задвижки №79
-     `PRNK_LU_646_ZDV_79-Pout` [KIP] 648,17 км; после задвижки №79
-     `PRNK_LU_646_ZDV_79_Status` [ZDV] ЛУ ПРИВОДИНО-НЮКСЕНИЦА КП 648,19 км.Задвижка 79
-     `PY_MN__GRZDV_NPS_GRYZOVEC` [GRZDV] Приводино-Ярославль. Сегмент НПС Грязовец.
-     `PY_MN__GRZDV_NPS_NUKENSA` [GRZDV] Приводино-Ярославль. Сегмент НПС Нюксеница.
-     `PY_MN__GRZDV_NPS_POGORELOVO` [GRZDV] Приводино-Ярославль. Сегмент НПС Погорелово.
-     `PY_MN__GRZDV_R_SHABOLGA_MAIN` [GRZDV] Приводино-Ярославль. Основной сегмент река Шаболга.
-     `PY_MN__GRZDV_R_SHONTAS_MAIN` [GRZDV] Приводино-Ярославль. Основной сегмент река Шонтас.
-     `PY_MN__GRZDV_R_SHONTAS_RESERVE` [GRZDV] Приводино-Ярославль. Резервный сегмент река Шонтас.
-     `PY_MN__GRZDV_R_SHONTAS_RESERVE_GRP_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Шонтас. Группа задвижек102 и 103.
-     `PY_MN__GRZDV_R_SHONTAS_RESERVE_GRP_2` [GRZDV] Приводино-Ярославль. Резервный сегмент река Шонтас. Группа задвижек 104 и 105.
-     `PY_MN__GRZDV_R_SYHONA_MAIN` [GRZDV] Приводино-Ярославль. Основной сегмент река Сухона.
-     `PY_MN__GRZDV_R_SYHONA_RESERVE` [GRZDV] Приводино-Ярославль. Резервный сегмент река Сухона.
-     `PY_MN__GRZDV_R_SYHONA_RESERVE_GRP_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Сухона. Группа задвижек 115, 851 и 116.
-     `PY_MN__GRZDV_R_SYHONA_RESERVE_GRP_1_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Сухона. Группа задвижек 851 и 116.
-     `PY_MN__GRZDV_R_SYHONA_RESERVE_GRP_2` [GRZDV] Приводино-Ярославль. Резервный сегмент река Сухона. Группа задвижек 117, 870 и 118.
-     `PY_MN__GRZDV_R_SYHONA_RESERVE_GRP_2_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Сухона. Группа задвижек 117 и 870.
-     `PY_MN__GRZDV_R_VOLGA_MAIN` [GRZDV] Приводино-Ярославль. Основной сегмент река Волга.
-     `PY_MN__GRZDV_R_VOLGA_RESERVE` [GRZDV] Приводино-Ярославль. Резервный сегмент река Волга.
-     `PY_MN__GRZDV_R_VOLGA_RESERVE_GRP_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Волга. Группа задвижек 138/1, 138 и 139.
-     `PY_MN__GRZDV_R_VOLGA_RESERVE_GRP_1_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Волга. Группа задвижек 952 и 139.
-     `PY_MN__GRZDV_R_VOLGA_RESERVE_GRP_2` [GRZDV] Приводино-Ярославль. Резервный сегмент река Волга. Группа задвижек 141/1, 141 и 140.
-     `PY_MN__GRZDV_R_VOLGA_RESERVE_GRP_2_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Волга. Группа задвижек 966 и 140.
-     `PY_MN__GRZDV_R_YFTUGA_MAIN` [GRZDV] Приводино-Ярославль. Основной сегмент река Уфтюга.
-     `PY_MN__GRZDV_R_YFTUGA_RESERVE` [GRZDV] Приводино-Ярославль. Резервный сегмент река Уфтюга.
-     `PY_MN__GRZDV_R_YFTUGA_RESERVE_GRP_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Уфтюга. Группа задвижек 83-1, 83 и 84.
-     `PY_MN__GRZDV_R_YFTUGA_RESERVE_GRP_1_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Уфтюга. Группа задвижек 650 и 84.
-     `PY_MN__GRZDV_R_YFTUGA_RESERVE_GRP_2` [GRZDV] Приводино-Ярославль. Резервный сегмент река Уфтюга. Группа задвижек 86-1, 86 и 85.
-     `PY_MN__GRZDV_R_YFTUGA_RESERVE_GRP_2_1` [GRZDV] Приводино-Ярославль. Резервный сегмент река Уфтюга. Группа задвижек 662-1 и 85.
-     `PY_MN__SGLU_NPS_GRYZOVEC` [SGLU] Приводино-Ярославль. Сегмент НПС Грязовец.
-     `PY_MN__SGLU_NPS_GRYZOVEC_TO_R_VOLGA` [SGLU] Приводино-Ярославль. Сегмент от НПС Грязовец до реки Волга.
-     `PY_MN__SGLU_NPS_NUKENSA` [SGLU] Приводино-Ярославль. Сегмент НПС Нюксеница.
-     `PY_MN__SGLU_NPS_NUKENSA_TO_R_YFTUGA` [SGLU] Приводино-Ярославль. Сегмент от НПС Нюксеница до реки Уфтюга.
-     `PY_MN__SGLU_NPS_POGORELOVO` [SGLU] Приводино-Ярославль. Сегмент НПС Погорелово.
-     `PY_MN__SGLU_NPS_POGORELOVO_TO_R_SHONTAS` [SGLU] Приводино-Ярославль. Сегмент от НПС Погорелово до реки Шонтас.
-     `PY_MN__SGLU_NPS_PRIVODINO_TO_NPS_NUKENSA` [SGLU] Приводино-Ярославль. Сегмент от НПС Приводино до НПС Нюксеница.
-     `PY_MN__SGLU_R_SHABOLGA_MAIN` [SGLU] Приводино-Ярославль. Основной сегмент река Шаболга.
-     `PY_MN__SGLU_R_SHABOLGA_TO_R_SYHONA` [SGLU] Приводино-Ярославль. Сегмент от реки Шаболга до реки Сухона.
-     `PY_MN__SGLU_R_SHONTAS_MAIN` [SGLU] Приводино-Ярославль. Основной сегмент река Шонтас.
-     `PY_MN__SGLU_R_SHONTAS_RESERVE` [SGLU] Приводино-Ярославль. Резервный сегмент река Шонтас.
-     `PY_MN__SGLU_R_SHONTAS_TO_R_SHABOLGA` [SGLU] Приводино-Ярославль. Сегмент от реки Шонтас до реки Шаболга.
-     `PY_MN__SGLU_R_SYHONA_MAIN` [SGLU] Приводино-Ярославль. Основной сегмент река Сухона.
-     `PY_MN__SGLU_R_SYHONA_RESERVE` [SGLU] Приводино-Ярославль. Резервный сегмент река Сухона.
-     `PY_MN__SGLU_R_SYHONA_TO_NPS_GRYZOVEC` [SGLU] Приводино-Ярославль. Сегмент от реки Шаболга до НПС Грязовец.
-     `PY_MN__SGLU_R_VOLGA_MAIN` [SGLU] Приводино-Ярославль. Основной сегмент река Волга.
-     `PY_MN__SGLU_R_VOLGA_RESERVE` [SGLU] Приводино-Ярославль. Резервный сегмент река Волга.
-     `PY_MN__SGLU_R_VOLGA_TO_NPS_YAROSLAVL` [SGLU] Приводино-Ярославль. Сегмент от реки Волга до НПС Ярославль.
-     `PY_MN__SGLU_R_YFTUGA_MAIN` [SGLU] Приводино-Ярославль. Основной сегмент река Уфтюга.
-     `PY_MN__SGLU_R_YFTUGA_RESERVE` [SGLU] Приводино-Ярославль. Резервный сегмент река Уфтюга.
-     `PY_MN__SGLU_R_YFTUGA_TO_NPS_POGORELOVO` [SGLU] Приводино-Ярославль. Сегмент от реки Уфтюга до НПС Погорелово.
-     `UY_MN__PLTM_PRIVODINO` [PLTM] Плотномер Приводино
-     `UY_MN__UR_PRIVODINO` [UR] Расходомер Приводино
-     `YAR_NPS_KP` [KP] 1138,91 км
-     `YAR_NPS___-Pin` [KIP] 1139,5 км; на входе в ПСН Ярославль, до задвижки №146
-     `YAR_NPS___State` [NPS] Ярославль
-   `UY_MN__LU_UP` [LU] ТУ Ухта-Приводино
-     `MIK_NPS_KP` [KP] 257,73 км
-     `MIK_NPS__ZDV_1_Status` [ZDV] НПС Микунь. Задвижка 1
-     `MIK_NPS__ZDV_2_Status` [ZDV] НПС Микунь. Задвижка 2
-     `MIK_NPS___-PconnIn` [KIP] 257,73 км; на входе УППС Микунь, до задвижки №30
-     `MIK_NPS___-PconnOut` [KIP] 257,73 км; на выходе УППС Микунь, до задвижки №32
-     `MIK_NPS___-Pin` [KIP] 257,73 км; на входе НПС Микунь
-     `MIK_NPS___-Pout` [KIP] 257,73 км; на выходе НПС Микунь
-     `MIK_NPS___State` [NPS] Микунь
-     `MKUR_KP_278__` [KP] КП 278,57 км
-     `MKUR_KP_293__` [KP] КП 293,66 км
-     `MKUR_KP_309__` [KP] КП 309,52 км
-     `MKUR_KP_312__` [KP] КП 312,79 км
-     `MKUR_KP_321__` [KP] КП 321,77 км
-     `MKUR_KP_343__` [KP] КП 344,27 км
-     `MKUR_LU_278_ZDV_33-Pin` [KIP] 278,57 км; до задвижки №33
-     `MKUR_LU_278_ZDV_33-Pout` [KIP] 278,57 км; после задвижки №33
-     `MKUR_LU_278_ZDV_33_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА КП 278,57 км.Задвижка 33
-     `MKUR_LU_293_ZDV_34-Pin` [KIP] 293,66 км; до задвижки №34
-     `MKUR_LU_293_ZDV_34-Pout` [KIP] 293,66 км; после задвижки №34
-     `MKUR_LU_293_ZDV_34_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА КП 293,66 км.Задвижка 34
-     `MKUR_LU_309_ZDV_35-Pin` [KIP] 309,52 км; до задвижки №35
-     `MKUR_LU_309_ZDV_35-Pout` [KIP] 309,52 км; после задвижки №35
-     `MKUR_LU_309_ZDV_351_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА.КП 309,52 км.Задвижка 351
-     `MKUR_LU_309_ZDV_35_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА КП 309,52 км.Задвижка 35
-     `MKUR_LU_309_ZDV_36_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА.КП 309,52 км.Задвижка 36
-     `MKUR_LU_309_ZDV_37-Pout` [KIP] 309,52 км;  на рез. нитке р. Вычегда
-     `MKUR_LU_309_ZDV_37_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА КП 309,52 км.Задвижка 37
-     `MKUR_LU_312_ZDV_38-Pin` [KIP] 312,79 км;  на рез. нитке р. Вычегда
-     `MKUR_LU_312_ZDV_381_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА.КП 312,79 км.Задвижка 381
-     `MKUR_LU_312_ZDV_38_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА КП 312,79 км.Задвижка 38
-     `MKUR_LU_312_ZDV_39_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА.КП 312,79 км.Задвижка 39
-     `MKUR_LU_312_ZDV_40-Pin` [KIP] 312,79 км; до задвижки №40
-     `MKUR_LU_312_ZDV_40-Pout` [KIP] 312,79 км; после задвижки №40
-     `MKUR_LU_312_ZDV_40_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА КП 312,79 км.Задвижка 40
-     `MKUR_LU_321_ZDV_41-Pin` [KIP] 321,77 км; до задвижки №41
-     `MKUR_LU_321_ZDV_41-Pout` [KIP] 321,77 км; после задвижки №41
-     `MKUR_LU_321_ZDV_41_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА КП 321,77 км.Задвижка 41
-     `MKUR_LU_343_ZDV_42-Pin` [KIP] 344,27 км; до задвижки №42
-     `MKUR_LU_343_ZDV_42-Pout` [KIP] 344,27 км; после задвижки №42
-     `MKUR_LU_343_ZDV_42_Status` [ZDV] ЛУ МИКУНЬ-УРДОМА КП 344,27 км.Задвижка 42
-     `PRI_NPS_KP_UP` [KP] 517,265 км
-     `PRI_NPS___-PconnIn` [KIP] 517,265 км; на входе УППС Приводино, после задвижки №70
-     `PRI_NPS___State_UP` [NPS] Приводино
-     `SIN_NPS_KP` [KP] 143,75 км
-     `SIN_NPS__ZDV_1_Status` [ZDV] НПС Синдор. Задвижка 1
-     `SIN_NPS__ZDV_2_Status` [ZDV] НПС Синдор. Задвижка 2
-     `SIN_NPS___-PconnIn` [KIP] 143,75 км; на выходе НПС Синдор
-     `SIN_NPS___-PconnOut` [KIP] 143,75 км; на выходе УППС Синдор
-     `SIN_NPS___-Pin` [KIP] 143,75 км; на входе УППС Синдор
-     `SIN_NPS___-Pout` [KIP] 143,75 км; на входе НПС Синдор
-     `SIN_NPS___State` [NPS] Синдор
-     `SNMK_KP_167__` [KP] КП 167,68 км
-     `SNMK_KP_189__` [KP] КП 190,15 км
-     `SNMK_KP_213-2__` [KP] КП 213,58 км
-     `SNMK_KP_213-7__` [KP] КП 214,24 км
-     `SNMK_KP_231__` [KP] КП 231,49 км
-     `SNMK_LU_167_ZDV_20-Pin` [KIP] 167,68 км; до задвижки №20
-     `SNMK_LU_167_ZDV_20-Pout` [KIP] 167,68 км; после задвижки №20
-     `SNMK_LU_167_ZDV_20_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 167,68 км.Задвижка 20
-     `SNMK_LU_189_ZDV_21-Pin` [KIP] 190,15 км; до задвижки №21
-     `SNMK_LU_189_ZDV_21-Pout` [KIP] 190,15 км; после задвижки №21
-     `SNMK_LU_189_ZDV_21_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 190,15 км.Задвижка 21
-     `SNMK_LU_213-2_ZDV_23-Pin` [KIP] 213,6 км; до задвижки №23
-     `SNMK_LU_213-2_ZDV_23-Pout` [KIP] 213,6 км; после задвижки №23
-     `SNMK_LU_213-2_ZDV_23_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 213,58 км.Задвижка 23
-     `SNMK_LU_213-2_ZDV_24_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 213,58 км.Задвижка 24
-     `SNMK_LU_213-2_ZDV_25-Pout` [KIP] 213,6 км;  на рез. нитке р. Вымь
-     `SNMK_LU_213-2_ZDV_251_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 213,58 км.Задвижка 251
-     `SNMK_LU_213-2_ZDV_25_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 213,58 км.Задвижка 25
-     `SNMK_LU_213-7_ZDV_26-Pin` [KIP] 214,11 км;  на рез. нитке р. Вымь
-     `SNMK_LU_213-7_ZDV_26_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 214,24 км.Задвижка 26
-     `SNMK_LU_213-7_ZDV_27_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 214,24 км.Задвижка 27
-     `SNMK_LU_213-7_ZDV_28-Pin` [KIP] 214,11 км; до задвижки №28
-     `SNMK_LU_213-7_ZDV_28-Pout` [KIP] 214,11 км; после задвижки №28
-     `SNMK_LU_213-7_ZDV_281_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 214,24 км.Задвижка 281
-     `SNMK_LU_213-7_ZDV_28_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 214,24 км.Задвижка 28
-     `SNMK_LU_231_ZDV_29-Pin` [KIP] 231,49 км; до задвижки №29
-     `SNMK_LU_231_ZDV_29-Pout` [KIP] 231,49 км; после задвижки №29
-     `SNMK_LU_231_ZDV_29_Status` [ZDV] ЛУ СИНДОР-МИКУНЬ КП 231,49 км.Задвижка 29
-     `UHSN_KP_112__` [KP] КП 112,85 км
-     `UHSN_KP_113__` [KP] КП 113,31 км
-     `UHSN_KP_118-4__` [KP] КП 118,81 км
-     `UHSN_KP_118-9__` [KP] КП 119,43 км
-     `UHSN_KP_29-1__` [KP] КП 29,08 км
-     `UHSN_KP_29-6__` [KP] КП 29,58 км
-     `UHSN_KP_45-2__` [KP] КП 45,09 км
-     `UHSN_KP_45-6__` [KP] КП 46,03 км
-     `UHSN_KP_63__` [KP] КП 63,27 км
-     `UHSN_KP_64__` [KP] КП 64,02 км
-     `UHSN_KP_82__` [KP] КП 82,66 км
-     `UHSN_LU_112_ZDV_13-Pin` [KIP] 112,85 км; до задвижки №13
-     `UHSN_LU_112_ZDV_13-Pout` [KIP] 112,85 км; после задвижки №13
-     `UHSN_LU_112_ZDV_13_Status` [ZDV] ЛУ УХТА-СИНДОР КП 112,85 км.Задвижка 13
-     `UHSN_LU_113_ZDV_14-Pin` [KIP] 113,31 км; до задвижки №14
-     `UHSN_LU_113_ZDV_14-Pout` [KIP] 113,31 км; после задвижки №14
-     `UHSN_LU_113_ZDV_14_Status` [ZDV] ЛУ УХТА-СИНДОР КП 113,31 км.Задвижка 14
-     `UHSN_LU_118-4_ZDV_15-Pin` [KIP] 118,81 км; до задвижки №15
-     `UHSN_LU_118-4_ZDV_15-Pout` [KIP] 118,81 км; после задвижки №15
-     `UHSN_LU_118-4_ZDV_15_Status` [ZDV] ЛУ УХТА-СИНДОР КП 118,81 км.Задвижка 15
-     `UHSN_LU_118-9_ZDV_16-Pin` [KIP] 119,43 км; до задвижки №16
-     `UHSN_LU_118-9_ZDV_16-Pout` [KIP] 119,43 км; после задвижки №16
-     `UHSN_LU_118-9_ZDV_16_Status` [ZDV] ЛУ УХТА-СИНДОР КП 119,43 км.Задвижка 16
-     `UHSN_LU_29-1_ZDV_2-Pin` [KIP] 29,08 км; до задвижки №2
-     `UHSN_LU_29-1_ZDV_2-Pout` [KIP] 29,08 км; после задвижки №2
-     `UHSN_LU_29-1_ZDV_2_Status` [ZDV] ЛУ УХТА-СИНДОР КП 29,08 км.Задвижка 2
-     `UHSN_LU_29-6_ZDV_3-Pin` [KIP] 29,58 км; до задвижки №3
-     `UHSN_LU_29-6_ZDV_3-Pout` [KIP] 29.58 км; после задвижки №3
-     `UHSN_LU_29-6_ZDV_3_Status` [ZDV] ЛУ УХТА-СИНДОР КП 29,58 км.Задвижка 3
-     `UHSN_LU_45-2_ZDV_151_Status` [ZDV] ЛУ УХТА-СИНДОР КП 45,09 км.Задвижка 151
-     `UHSN_LU_45-2_ZDV_152_Status` [ZDV] ЛУ УХТА-СИНДОР КП 45,09  км.Задвижка 152
-     `UHSN_LU_45-2_ZDV_4-Pin` [KIP] 45,19 км; до задвижки №4
-     `UHSN_LU_45-2_ZDV_4-Pout` [KIP] 45,19 км; после задвижки №4
-     `UHSN_LU_45-2_ZDV_4_Status` [ZDV] ЛУ УХТА-СИНДОР КП 45,09 км.Задвижка 4
-     `UHSN_LU_45-2_ZDV_5-1_Status` [ZDV] ЛУ УХТА-СИНДОР КП 45,09 км.Задвижка 5/1
-     `UHSN_LU_45-2_ZDV_5_Status` [ZDV] ЛУ УХТА-СИНДОР КП 45,09 км.Задвижка 5
-     `UHSN_LU_45-2_ZDV_6-Pout` [KIP] 45,09 км;  на рез. нитке р. Ухта
-     `UHSN_LU_45-2_ZDV_6_Status` [ZDV] ЛУ УХТА-СИНДОР КП 45,09 км.Задвижка 6
-     `UHSN_LU_45-6_ZDV_171_Status` [ZDV] ЛУ УХТА-СИНДОР КП 45,09 км.Задвижка 171
-     `UHSN_LU_45-6_ZDV_7-Pin` [KIP] 45,56 км;  на рез. нитке р. Ухта
-     `UHSN_LU_45-6_ZDV_7_Status` [ZDV] ЛУ УХТА-СИНДОР КП 46,03 км.Задвижка 7
-     `UHSN_LU_45-6_ZDV_8-1_Status` [ZDV] ЛУ УХТА-СИНДОР КП 46,03 км.Задвижка 8-1
-     `UHSN_LU_45-6_ZDV_8_Status` [ZDV] ЛУ УХТА-СИНДОР КП 46,03 км.Задвижка 8
-     `UHSN_LU_45-6_ZDV_9-Pin` [KIP] 45,56 км; до задвижки №9
-     `UHSN_LU_45-6_ZDV_9-Pout` [KIP] 45,56 км; после задвижки №9
-     `UHSN_LU_45-6_ZDV_9_Status` [ZDV] ЛУ УХТА-СИНДОР КП 46,03 км.Задвижка 9
-     `UHSN_LU_63_ZDV_10-Pin` [KIP] 63,27 км; до задвижки №10
-     `UHSN_LU_63_ZDV_10-Pout` [KIP] 63,27 км; после задвижки №10
-     `UHSN_LU_63_ZDV_10_Status` [ZDV] ЛУ УХТА-СИНДОР КП 63,27 км.Задвижка 10
-     `UHSN_LU_64_ZDV_11-Pin` [KIP] 64,02 км; до задвижки №11
-     `UHSN_LU_64_ZDV_11-Pout` [KIP] 64,02 км; после задвижки №11
-     `UHSN_LU_64_ZDV_11_Status` [ZDV] ЛУ УХТА-СИНДОР КП 64,02 км.Задвижка 11
-     `UHSN_LU_82_ZDV_12-Pout` [KIP] 82,66 км; после задвижки №12
-     `UHSN_LU_82_ZDV_12_Status` [ZDV] ЛУ УХТА-СИНДОР КП 82,66 км.Задвижка 12
-     `UHT_NPS_1_KP_UP` [KP] 0 км
-     `UHT_NPS_1__-PconnOut` [KIP] 0 км; на выходе УППС Ухта-1, до задвижки №2
-     `UHT_NPS_1__State_UP` [NPS] Ухта-1
-     `UHT_NPS___-Pout` [KIP] 0 км; на выходе НПС Ухта-1
-     `UP_MN__GRZDV_NPS_MIKUN` [GRZDV] Ухта-Приводино. Сегмент НПС Микунь.
-     `UP_MN__GRZDV_NPS_SINDOR` [GRZDV] Ухта-Приводино. Сегмент НПС Синдор.
-     `UP_MN__GRZDV_NPS_URDOMA` [GRZDV] Ухта-Приводино. Сегмент НПС Урдома.
-     `UP_MN__GRZDV_R_SDVINA_MAIN` [GRZDV] Ухта-Приводино. Основной сегмент река С.Двина.
-     `UP_MN__GRZDV_R_SDVINA_RESERVE` [GRZDV] Ухта-Приводино. Резервный сегмент река С.Двина.
-     `UP_MN__GRZDV_R_SDVINA_RESERVE_GRP_1` [GRZDV] Ухта-Приводино. Резервный сегмент река С.Двина. Группа задвижек 65, 500 и 66.
-     `UP_MN__GRZDV_R_SDVINA_RESERVE_GRP_2` [GRZDV] Ухта-Приводино. Резервный сегмент река С.Двина. Группа задвижек 67, 514 и 68.
-     `UP_MN__GRZDV_R_SDVINA_RESERVE_GRP_2_1` [GRZDV] Ухта-Приводино. Резервный сегмент река С.Двина. Группа задвижек 67 и 514.
-     `UP_MN__GRZDV_R_UHTA_MAIN` [GRZDV] Ухта-Приводино. Основной сегмент река Ухта.
-     `UP_MN__GRZDV_R_UHTA_RESERVE` [GRZDV] Ухта-Приводино. Резервный сегмент река Ухта.
-     `UP_MN__GRZDV_R_UHTA_RESERVE_GRP_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Ухта. Группа задвижек 5/1, 152 и 6.
-     `UP_MN__GRZDV_R_UHTA_RESERVE_GRP_1_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Ухта. Группа задвижек 152 и 6.
-     `UP_MN__GRZDV_R_UHTA_RESERVE_GRP_2` [GRZDV] Ухта-Приводино. Резервный сегмент река Ухта. Группа задвижек 8/1, 171 и 7.
-     `UP_MN__GRZDV_R_UHTA_RESERVE_GRP_2_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Ухта. Группа задвижек 171 и 7.
-     `UP_MN__GRZDV_R_VICHEGDA_MAIN` [GRZDV] Ухта-Приводино. Основной сегмент река Вычегда.
-     `UP_MN__GRZDV_R_VICHEGDA_RESERVE` [GRZDV] Ухта-Приводино. Резервный сегмент река Вычегда.
-     `UP_MN__GRZDV_R_VICHEGDA_RESERVE_GRP_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Вычегда. Группа задвижек 36, 351 и 37.
-     `UP_MN__GRZDV_R_VICHEGDA_RESERVE_GRP_1_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Вычегда. Группа задвижек 351 и 37.
-     `UP_MN__GRZDV_R_VICHEGDA_RESERVE_GRP_2` [GRZDV] Ухта-Приводино. Резервный сегмент река Вычегда. Группа задвижек 38, 381 и 39.
-     `UP_MN__GRZDV_R_VICHEGDA_RESERVE_GRP_2_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Вычегда. Группа задвижек 38 и 381.
-     `UP_MN__GRZDV_R_VILED_MAIN` [GRZDV] Ухта-Приводино. Основной сегмент река Выледь.
-     `UP_MN__GRZDV_R_VILED_RESERVE` [GRZDV] Ухта-Приводино. Резервный сегмент река Выледь.
-     `UP_MN__GRZDV_R_VILED_RESERVE_GRP_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Выледь. Группа задвижек 57, 450 и 58.
-     `UP_MN__GRZDV_R_VILED_RESERVE_GRP_1_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Выледь. Группа задвижек 450 и 58.
-     `UP_MN__GRZDV_R_VILED_RESERVE_GRP_2` [GRZDV] Ухта-Приводино. Резервный сегмент река Выледь. Группа задвижек 59, 464 и 60.
-     `UP_MN__GRZDV_R_VILED_RESERVE_GRP_2_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Выледь. Группа задвижек 59 и 464.
-     `UP_MN__GRZDV_R_VIM_MAIN` [GRZDV] Ухта-Приводино. Основной сегмент река Вымь.
-     `UP_MN__GRZDV_R_VIM_RESERVE` [GRZDV] Ухта-Приводино. Резервный сегмент река Вымь.
-     `UP_MN__GRZDV_R_VIM_RESERVE_GRP_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Вымь. Группа задвижек 24, 251 и 25.
-     `UP_MN__GRZDV_R_VIM_RESERVE_GRP_1_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Вымь. Группа задвижек 251 и 25.
-     `UP_MN__GRZDV_R_VIM_RESERVE_GRP_2` [GRZDV] Ухта-Приводино. Резервный сегмент река Вымь. Группа задвижек 26, 281 и 27.
-     `UP_MN__GRZDV_R_VIM_RESERVE_GRP_2_1` [GRZDV] Ухта-Приводино. Резервный сегмент река Вымь. Группа задвижек 26 и 281.
-     `UP_MN__SGLU_NPS_MIKUN` [SGLU] Ухта-Приводино. Сегмент НПС Микунь.
-     `UP_MN__SGLU_NPS_MIKUN_TECH` [SGLU] Ухта-Приводино. Сегмент технический НПС Микунь.
-     `UP_MN__SGLU_NPS_MIKUN_TO_R_VICHEGDA` [SGLU] Ухта-Приводино. Сегмент от НПС Микунь до реки Вычегда.
-     `UP_MN__SGLU_NPS_SINDOR` [SGLU] Ухта-Приводино. Сегмент НПС Синдор.
-     `UP_MN__SGLU_NPS_SINDOR_TO_R_VIM` [SGLU] Ухта-Приводино. Сегмент от НПС Синдор до реки Вымь.
-     `UP_MN__SGLU_NPS_UHTA_TO_R_UHTA` [SGLU] Ухта-Приводино. Сегмент от НПС Ухта до реки Ухта.
-     `UP_MN__SGLU_NPS_URDOMA` [SGLU] Ухта-Приводино. Сегмент НПС Урдома.
-     `UP_MN__SGLU_NPS_URDOMA_TECH` [SGLU] Ухта-Приводино. Сегмент технический НПС Урдома.
-     `UP_MN__SGLU_NPS_URDOMA_TO_R_VILED` [SGLU] Ухта-Приводино. Сегмент от НПС Урдома до реки Выледь.
-     `UP_MN__SGLU_R_SDVINA_MAIN` [SGLU] Ухта-Приводино. Основной сегмент река С.Двина.
-     `UP_MN__SGLU_R_SDVINA_RESERVE` [SGLU] Ухта-Приводино. Резервный сегмент река С.Двина.
-     `UP_MN__SGLU_R_SDVINA_TO_NPS_PRIVODINO` [SGLU] Ухта-Приводино. Сегмент от реки С.Двина до НПС Приводино.
-     `UP_MN__SGLU_R_UHTA_MAIN` [SGLU] Ухта-Приводино. Основной сегмент река Ухта.
-     `UP_MN__SGLU_R_UHTA_RESERVE` [SGLU] Ухта-Приводино. Резервный сегмент река Ухта.
-     `UP_MN__SGLU_R_UHTA_TO_NPS_SINDOR` [SGLU] Ухта-Приводино. Сегмент от реки Ухта до НПС Синдор.
-     `UP_MN__SGLU_R_VICHEGDA_MAIN` [SGLU] Ухта-Приводино. Основной сегмент река Вычегда.
-     `UP_MN__SGLU_R_VICHEGDA_RESERVE` [SGLU] Ухта-Приводино. Резервный сегмент река Вычегда.
-     `UP_MN__SGLU_R_VICHEGDA_TO_NPS_URDOMA` [SGLU] Ухта-Приводино. Сегмент от реки Вымь до НПС Урдома.
-     `UP_MN__SGLU_R_VILED_MAIN` [SGLU] Ухта-Приводино. Основной сегмент река Выледь.
-     `UP_MN__SGLU_R_VILED_RESERVE` [SGLU] Ухта-Приводино. Резервный сегмент река Выледь.
-     `UP_MN__SGLU_R_VILED_TO_R_SDVINA` [SGLU] Ухта-Приводино. Сегмент от реки Выледь до реки С.Двина.
-     `UP_MN__SGLU_R_VIM_MAIN` [SGLU] Ухта-Приводино. Основной сегмент река Вымь.
-     `UP_MN__SGLU_R_VIM_RESERVE` [SGLU] Ухта-Приводино. Резервный сегмент река Вымь.
-     `UP_MN__SGLU_R_VIM_TO_NPS_MIKUN` [SGLU] Ухта-Приводино. Сегмент от реки Вымь до НПС Микунь.
-     `URD_NPS_KP` [KP] 374,51 км
-     `URD_NPS__ZDV_1_Status` [ZDV] НПС Урдома. Задвижка 1
-     `URD_NPS__ZDV_2_Status` [ZDV] НПС Урдома. Задвижка 2
-     `URD_NPS___-PconnIn` [KIP] 371,51 км; на входе УППС Урдома
-     `URD_NPS___-PconnOut` [KIP] 371,51 км; на выходе УППС
-     `URD_NPS___-Pin` [KIP] 371,51 км; на входе НПС Урдома
-     `URD_NPS___-Pout` [KIP] 371,51 км; на выходе НПС Урдома
-     `URD_NPS___State` [NPS] Урдома
-     `URPR_KP_395__` [KP] КП 396,24 км
-     `URPR_KP_397__` [KP] КП 397,99 км
-     `URPR_KP_417__` [KP] КП 418,07 км
-     `URPR_KP_437__` [KP] КП 438,24 км
-     `URPR_KP_438__` [KP] КП 438,9 км
-     `URPR_KP_448__` [KP] КП 448,93 км
-     `URPR_KP_449__` [KP] КП 449,57 км
-     `URPR_KP_481__` [KP] КП 482,17 км
-     `URPR_KP_498__` [KP] КП 498,87 км
-     `URPR_KP_499__` [KP] КП 500,41 км
-     `URPR_LU_395_ZDV_49-Pin` [KIP] 396,24 км; до задвижки №49
-     `URPR_LU_395_ZDV_49-Pout` [KIP] 396,24 км; после задвижки №49
-     `URPR_LU_395_ZDV_49_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 396,24 км.Задвижка 49
-     `URPR_LU_397_ZDV_50-Pin` [KIP] 397,99 км; до задвижки №50
-     `URPR_LU_397_ZDV_50-Pout` [KIP] 397,99 км; после задвижки №50
-     `URPR_LU_397_ZDV_50_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 397,99 км.Задвижка 50
-     `URPR_LU_417_ZDV_52-Pin` [KIP] 418,07 км; до задвижки №52
-     `URPR_LU_417_ZDV_52-Pout` [KIP] 418,07 км; после задвижки №52
-     `URPR_LU_417_ZDV_52_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 418,07 км.Задвижка 52
-     `URPR_LU_437_ZDV_53-Pin` [KIP] 438,24 км; до задвижки №53
-     `URPR_LU_437_ZDV_53-Pout` [KIP] 438,24 км; после задвижки №53
-     `URPR_LU_437_ZDV_53_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 438,24 км.Задвижка 53
-     `URPR_LU_438_ZDV_54-Pin` [KIP] 438,66 км; до задвижки №55
-     `URPR_LU_438_ZDV_54-Pout` [KIP] 438,66 км; после задвижки №55
-     `URPR_LU_438_ZDV_54_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 438,9 км.Задвижка 55
-     `URPR_LU_448_ZDV_450_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 448,93 км.Задвижка 450
-     `URPR_LU_448_ZDV_56-Pin` [KIP] 448,91 км; до задвижки №56
-     `URPR_LU_448_ZDV_56-Pout` [KIP] 448,91 км; после задвижки №56
-     `URPR_LU_448_ZDV_56_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 448,93 км.Задвижка 56
-     `URPR_LU_448_ZDV_57_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 448,93 км.Задвижка 57
-     `URPR_LU_448_ZDV_58-Pout` [KIP] 443,2 км; на рез. нитке р. Виледь
-     `URPR_LU_448_ZDV_58_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 448,93 км.Задвижка 58
-     `URPR_LU_449_ZDV_464_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 449,57 км.Задвижка 464
-     `URPR_LU_449_ZDV_465_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 449,57 км.Задвижка 465
-     `URPR_LU_449_ZDV_59-Pin` [KIP] 443,4 км;  на рез. нитке р. Виледь
-     `URPR_LU_449_ZDV_59_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 449,57 км.Задвижка 59
-     `URPR_LU_449_ZDV_60_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 449,57 км.Задвижка 60
-     `URPR_LU_449_ZDV_61-Pin` [KIP] 449,55 км; до задвижки №61
-     `URPR_LU_449_ZDV_61-Pout` [KIP] 449,55 км; после задвижки №61
-     `URPR_LU_449_ZDV_61_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 449,57 км.Задвижка 61
-     `URPR_LU_481_ZDV_62-Pin` [KIP] 482,15 км; до задвижки №62
-     `URPR_LU_481_ZDV_62-Pout` [KIP] 482,15 км; после задвижки №62
-     `URPR_LU_481_ZDV_62_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 482,17 км.Задвижка 62
-     `URPR_LU_498A_ZDV_65-1_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 498,87 км.Задвижка 65/1
-     `URPR_LU_498_ZDV_500_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 498,87 км.Задвижка 500
-     `URPR_LU_498_ZDV_64-Pin` [KIP] 498,85 км; до задвижки №64
-     `URPR_LU_498_ZDV_64-Pout` [KIP] 498,87 км; после задвижки №64
-     `URPR_LU_498_ZDV_64_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 498,87A км.Задвижка 64
-     `URPR_LU_498_ZDV_65_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 498,87 км.Задвижка 65
-     `URPR_LU_498_ZDV_66-Pout` [KIP] 498,86 км;  на рез. нитке р. Северная Двина
-     `URPR_LU_498_ZDV_66_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 498,87 км.Задвижка 66
-     `URPR_LU_499A_ZDV_68-1_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 500,4 км.Задвижка 68/1
-     `URPR_LU_499_ZDV_514_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 500,4 км.Задвижка 514
-     `URPR_LU_499_ZDV_67-Pin` [KIP] 500,4 км;  на рез. нитке р. Северная Двина
-     `URPR_LU_499_ZDV_67_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 500,4 км.Задвижка 67
-     `URPR_LU_499_ZDV_68_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 500,4 км.Задвижка 68
-     `URPR_LU_499_ZDV_69-Pin` [KIP] 500,4 км; до задвижки №69
-     `URPR_LU_499_ZDV_69-Pout` [KIP] 500,38 км; после задвижки №69
-     `URPR_LU_499_ZDV_69_Status` [ZDV] ЛУ УРДОМА-ПРИВОДИНО КП 500,4 км.Задвижка 69
-     `UY_MN__PLTM_UHTA_1` [PLTM] Плотномер Ухта
-     `UY_MN__UR_UHTA_1` [UR] Расходомер Ухта
- `_Imitator` [_IMITATOR] Настройки имитатора
- `_Konfig` [_Konfig]
- `_Player` [_Player]
- `_diag_alarm_service` [_DIAG]
- `_diag_data_manager` [_DIAG]
- `_diag_history_and_model` [_DIAG]
- `_diag_hmi_backend` [_DIAG]

## Сводка attrs-файлов (конкретные настройки тегов)

| Файл | Что задаёт | Пар (объект, параметр) |
|---|---|---|
| `addressAttrs.csv` | привязка к OPC-UA (`reference`, `driver`, `direction`) — источник значения | 510 |
| `alarmHdlAttrs.csv` | обработка алармов: пороги, тексты (`text`/`wentText`), классы, важность | 1476 |
| `routeAttrs.csv` | маршрутизация в Kafka (`topic`, `descentRule`) — куда публикуется тег | 844 |
| `smoothAttrs.csv` | сглаживание значений (`smoothType`, `valueDiff`, `timeDiff`) | 38 |
| `generalAttrs.csv` | свойства тегов: единицы измерения (`Unit`), `order` сортировки | 12 |
| `responsibilityAreaAttrs.csv` | зоны ответственности объектов (ТУ: `HYDRO`/`HYDRO:edit`, МН: `ALL`) | 7 |

Искать конфигурацию конкретного тега: grep имени объекта в нужном
attrs-файле (колонка `object`), параметр — в колонке `parameter`.
