# hydro-calculation — карта дампа кода (`real_repo_dump/hydro-calculation-repo`)

Навигационный слой по дампу репозитория **hydro-calculation** (дерево файлов)
для задач автотестирования: где что лежит, а не документация каждого метода.

**Как читать.** Дамп — дерево файлов; `source`-якорь — путь файла
(`real_repo_dump/hydro-calculation-repo/<путь>`), диапазоны строк —
volatile-подсказка. Скелет таблицы генерируется:
`python gen_hydro_index.py > hydro-calculation-INDEX.md`
(колонка «Описание» и «Контрактные зоны» заполняются вручную и при
регенерации переносятся из текущей версии карты).

## Контрактные зоны (что читать для автотестов)

### Алгоритмы (расчётная логика)

- `src/main/java/tnt/evo/hydro/calculation/AlgoManager.java` + `alg/BaseAlgorithm.java` —
  каркас: реестр и цикл выполнения алгоритмов (KB-CALC-ALGO-001).
- `alg/*.java` (41 файл) — алгоритмы по семействам: `Kip*` (датчики,
  KB-CALC-ALGO-KIP-001), `Lu*`-контроль/алармы (KB-CALC-ALGO-LU-CTRL-001),
  `Lu*`-данные (KB-CALC-ALGO-LU-DATA-001), `LuGravitySegsAlg`
  (KB-CALC-ALGO-LU-GRAV-001), `LuIndicator*` (KB-CALC-ALGO-LU-IND-001),
  `Sglu*`/`Ur*` (KB-CALC-ALGO-SGLU-UR-001), `PumpingPlanAlg`/`ChecklistAlg`/прочие.
  Семантика каждого алгоритма — в KB-фрагментах, не в этой карте.

### Структура данных (теги)

- `structure/LuParameters.java`, `KipParameters.java`, `MtParameters.java`,
  `UrParameters.java`, `SgluParameters.java`, `PltmParameters.java` — теги
  объектов (KB-CALC-TAGS-LU-001, KB-CALC-TAGS-KIP-001, KB-CALC-TAGS-UR-001).

### Конфигурация и форматирование

- `src/main/resources/application.yml` + `prop/MtProps.java`,
  `prop/PlanScannerProps.java`, `prop/FormattingProps.java`,
  `prop/PressureUnits.java` — параметры сервиса (KB-CALC-CONFIG-001,
  KB-CALC-FORMULA-001).

### Интеграция и модули

- `controller/SessionsController.java`, `filter/*` — REST/фильтры
  (KB-CALC-API-001); `modelling/*` — режим моделирования и Kafka
  (KB-CALC-MODELLING-001); `service/PlanScanner.java` — импорт планов;
  `utils/*` — форматтеры, конверсия единиц (KB-CALC-FORMULA-001).

## Файлы

| Путь | Подсказка | Описание |
|---|---|---|
| `.gitignore` | target .idea | — |
| `.gitlab-ci.yml` | variables: | — |
| `dd.md` | Погрешность ±30%: 818–1518 ч ≈ 20–38 недель (4.7–8.8 мес). После ревизии ставок (цель ±15%): 993–1343 ч ≈ 25–3 | Личный документ владельца (случайно в дампе) — оценка трудозатрат, не источник фактов |
| `docs/10_overview/algo.md` | Алгоритмы Гидроуклона | — |
| `docs/10_overview/overview.md` | Назначение | — |
| `docs/20_environment/environment.md` | Для работы сервиса нужна настройка окружения, как для типичного приложения [на основе evo-manager](docgen:evo- | — |
| `docs/60_public-api/planscanner.md` | Импорт плановых значений из АМР Технолог Подготовка файлов для импорта | — |
| `docs/70_internals/internals.md` | Логическая структура | — |
| `docs/Contents.md` | - [Описание](10_overview/overview.md) | — |
| `FUNCTIONALITY.md` | FUNCTIONALITY.md - Документация микросервиса hydro-calculation | Личный документ владельца (случайно в дампе) — не источник фактов |
| `pom.xml` | <?xml version="1.0" encoding="UTF-8"?> | Maven-сборка: зависимости, Spring Boot |
| `readme.md` | Гидроуклон | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/BaseAlgorithm.java` | public abstract class BaseAlgorithm { | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/ChecklistAlg.java` | public class ChecklistAlg extends BaseAlgorithm { | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/DisableAndRemontStatusAlg.java` |  EVOSCADA-21706 Связь ручного отключения датчиков и отключения через ВТОР (OutOfService) | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/GrzdvStateAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipAlarmsAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipAlmDevRangeMaxMinAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipHeadAlg.java` |  Вычисления Head-свойств из соответствующих им Press-свойств | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipHeadDeltaPressAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipHeightAlg.java` |  HYDRO-76 Вычисление высотных отметок датчиков давления (KIP) на основе профиля трубы (профиль задан в LU) | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipPressRangeAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipPressRateAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipStationAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/KipVisibleAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuAlmDevHeadCarrierAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuAlmKipAllLinkAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuAlmKipCountLinkAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuAlmPressDevAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuAutoControlCanceResetlAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuAutoControlOffAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuAutoControlOnAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuAutoControlTimeLeftAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuCarrierHeadDefAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuControlSetAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuControlUnsetAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuCounterKipAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuDataThinningAlg.java` |  HYDRO-74 Прореживание/фильтрация/сглаживание сырых данных LU о трубопроводе | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuDiffQAlg.java` |  HYDRO-276 Контроль расчета разницы расходов | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuGravitySegsAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuIndicatorControlAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuIndicatorLinkAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuMaxAllowablePAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuNewControlTimeAlg.java` | public class LuNewControlTimeAlg extends BaseAlgorithm { | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuPressRateAlmAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuRoDistribAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuStationAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuTracingAlg.java` |  HYDRO-406 Следы (Трассировка) | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/LuUnifiedAlg.java` | public class LuUnifiedAlg extends BaseAlgorithm { | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/PumpingPlanAlg.java` | public class PumpingPlanAlg extends BaseAlgorithm { | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/SgluPartGrzdvActivityAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/SgluVisibleAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/UrAlmDevRangeMaxMinAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/alg/UrQVmomDeltaAlg.java` | /* | — |
| `src/main/java/tnt/evo/hydro/calculation/AlgoManager.java` | public class AlgoManager implements EvoService { | Реестр и цикл выполнения алгоритмов (KB-CALC-ALGO-001) |
| `src/main/java/tnt/evo/hydro/calculation/Application.java` | exclude = { | — |
| `src/main/java/tnt/evo/hydro/calculation/controller/SessionsController.java` | public class SessionsController { | — |
| `src/main/java/tnt/evo/hydro/calculation/dto/AlgoStatus.java` | public class AlgoStatus { | — |
| `src/main/java/tnt/evo/hydro/calculation/dto/MappingToTags.java` | public class MappingToTags { | — |
| `src/main/java/tnt/evo/hydro/calculation/dto/SessionToServiceDTO.java` | public class SessionToServiceDTO { | — |
| `src/main/java/tnt/evo/hydro/calculation/errors/ApplicationLogicException.java` | public class ApplicationLogicException extends RuntimeException { | — |
| `src/main/java/tnt/evo/hydro/calculation/filter/MultiReadHttpServletRequest.java` | public class MultiReadHttpServletRequest extends HttpServletRequestWrapper { | — |
| `src/main/java/tnt/evo/hydro/calculation/filter/RequestInfoFilter.java` | public class RequestInfoFilter implements Filter { | — |
| `src/main/java/tnt/evo/hydro/calculation/modelling/EvoCoreDelegated.java` | public class EvoCoreDelegated implements Evo { | — |
| `src/main/java/tnt/evo/hydro/calculation/modelling/GenerateModelAlarmDto.java` |  Грязный хак, чтобы пока избегать изменений оттестированного evo-manager и его зависимостей | — |
| `src/main/java/tnt/evo/hydro/calculation/modelling/ModelAlarmService.java` | public class ModelAlarmService implements AlarmService{ | — |
| `src/main/java/tnt/evo/hydro/calculation/modelling/ModelEvoApiManager.java` | public class ModelEvoApiManager { | — |
| `src/main/java/tnt/evo/hydro/calculation/modelling/ModellingKafkaTnMsgSender.java` | public class ModellingKafkaTnMsgSender extends KafkaTnMsgSender { | — |
| `src/main/java/tnt/evo/hydro/calculation/prop/FormattingProps.java` | public class FormattingProps { | — |
| `src/main/java/tnt/evo/hydro/calculation/prop/MtProps.java` | public class MtProps { | — |
| `src/main/java/tnt/evo/hydro/calculation/prop/PlanScannerProps.java` | public class PlanScannerProps { | — |
| `src/main/java/tnt/evo/hydro/calculation/prop/PressureUnits.java` | public enum PressureUnits { | — |
| `src/main/java/tnt/evo/hydro/calculation/service/PlanScanner.java` | public class PlanScanner { | — |
| `src/main/java/tnt/evo/hydro/calculation/structure/KipParameters.java` | public class KipParameters { | — |
| `src/main/java/tnt/evo/hydro/calculation/structure/LuParameters.java` | public class LuParameters { | — |
| `src/main/java/tnt/evo/hydro/calculation/structure/MtParameters.java` | public class MtParameters { | — |
| `src/main/java/tnt/evo/hydro/calculation/structure/PltmParameters.java` | public class PltmParameters { | — |
| `src/main/java/tnt/evo/hydro/calculation/structure/SgluParameters.java` | public class SgluParameters { | — |
| `src/main/java/tnt/evo/hydro/calculation/structure/UrParameters.java` | public class UrParameters { | — |
| `src/main/java/tnt/evo/hydro/calculation/utils/CommaFormatter.java` | public class CommaFormatter { | — |
| `src/main/java/tnt/evo/hydro/calculation/utils/JsonValidator.java` | public class JsonValidator { | — |
| `src/main/java/tnt/evo/hydro/calculation/utils/PressureFormatter.java` | public class PressureFormatter { | — |
| `src/main/java/tnt/evo/hydro/calculation/utils/PumpingPlanTransformer.java` | public class PumpingPlanTransformer { | — |
| `src/main/java/tnt/evo/hydro/calculation/utils/RequireServerReady.java` | public @interface RequireServerReady { | — |
| `src/main/java/tnt/evo/hydro/calculation/utils/UnitConversion.java` | public class UnitConversion { | — |
| `src/main/resources/application.yml` | server: | Конфигурация сервиса (KB-CALC-CONFIG-001) |
| `src/test/java/tnt/evo/hydro/calculation/LuAlmKipAllLinkAlgTest.java` | public class LuAlmKipAllLinkAlgTest { | — |
| `src/test/java/tnt/evo/hydro/calculation/LuDataThinningTest.java` | public class LuDataThinningTest { | — |
| `src/test/java/tnt/evo/hydro/calculation/LuGravitySegsAlgTest.java` | public class LuGravitySegsAlgTest { | — |
| `src/test/java/tnt/evo/hydro/calculation/LuIndicatorLinkAlgTest.java` | public class LuIndicatorLinkAlgTest { | — |
| `src/test/java/tnt/evo/hydro/calculation/LuMaxAllowablePAlgTest.java` | public class LuMaxAllowablePAlgTest { | — |
| `src/test/java/tnt/evo/hydro/calculation/PumpingPlanTransformerTest.java` | public class PumpingPlanTransformerTest { | — |
| `src/test/resources/pumpPlans/case1/in.xml` | <Regims> | — |
| `src/test/resources/pumpPlans/case1/out.json` | { | — |
| `src/test/resources/pumpPlans/case2/in.xml` | <pumpingPlan> | — |
| `src/test/resources/pumpPlans/case2/out.json` | { | — |
