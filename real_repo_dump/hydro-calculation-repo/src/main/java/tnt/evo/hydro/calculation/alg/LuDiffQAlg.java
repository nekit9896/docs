package tnt.evo.hydro.calculation.alg;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.util.Pair;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evo.hydro.calculation.structure.UrParameters.UrStructure;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.Subscription;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;

@Slf4j
/**
 * HYDRO-276 Контроль расчета разницы расходов
 */
public class LuDiffQAlg extends BaseAlgorithm {

    private static final String LU_DIFFQMOM = ".TI.DiffQmom";
    private static final String LU_DIFFQAVG = ".TI.DiffQavg";
    private static final String LU_DIFFQAVGSTATION = ".TI.DiffQavgStation";
    private static final String LU_DIFFQMOMLIMITMIN = ".TI.DiffQmomLimitMin";
    private static final String LU_DIFFQMOMLIMITMAX = ".TI.DiffQmomLimitMax";
    private static final String LU_DIFFQAVGLIMITMIN = ".TI.DiffQavgLimitMin";
    private static final String LU_DIFFQAVGLIMITMAX = ".TI.DiffQavgLimitMax";
    private static final String LU_DIFFQAVGLIMITSTATIONMIN = ".TI.DiffQavgLimitStationMin";
    private static final String LU_DIFFQAVGLIMITSTATIONMAX = ".TI.DiffQavgLimitStationMax";
    private static final String LU_DIFFQMOMALARM = ".Alm.AlmDevQmom";
    private static final String LU_DIFFQAVGALARM = ".Alm.AlmDevQavg";
    private static final String LU_DIFFQAVGALARMSTATION = ".Alm.AlmDevQavgStation";

    ScheduledExecutorService executorService = Executors.newSingleThreadScheduledExecutor();

    private Map<String, Pair<Tag, Tag>> lu2borders =  new HashMap<>();
    private Map<String, Subscription> lu2subscription =  new HashMap<>();
    private Map<String, History> lu2history =  new HashMap<>();

    MtProps props;

    public LuDiffQAlg(Evo evo, MtProps mtProps) {
        super(evo);
        this.props = mtProps;
        knownExecutors.add(executorService);
        executorService.scheduleWithFixedDelay(this::calcAvg, 2, 2, TimeUnit.SECONDS);
    }

    private void calcAvg() {
        log.trace("calcAvg for {}", lu2borders.keySet());
        lu2borders.keySet().forEach(lu -> {
            try {
                var alarmsNeeded = isAlarmsNeededForLu(lu);
                var stationModeSince = -1l;
                var luIsStationModeTagValue = evo.tagGet(lu + LuParameters.LuStructure.LU_STATION);
                var luIsStationMode = getBooleanValueOrNull(luIsStationModeTagValue);
                if (luIsStationMode!= null && luIsStationMode){
                    stationModeSince = luIsStationModeTagValue.getTimestamp().getTime();
                }

                var history = lu2history.computeIfAbsent(lu, k -> new History(0, new TreeMap<>()));

                var now = getWallclock().toEpochMilli();
                var millisLastHour = now - 3600000;
                var millisToKnow = stationModeSince > 0 ? Math.min(millisLastHour, stationModeSince) : millisLastHour;
                var millisToFetchFrom = Math.max(history.lastPoll, millisToKnow);
                var keysToRemove = history.fetchedData.keySet().stream()
                        .filter(l -> l < millisToKnow).toList();
                if (!keysToRemove.isEmpty()) {
                    log.trace("Очистка памяти от {} исторических значений", keysToRemove);
                    keysToRemove.forEach(k -> history.fetchedData.remove(k));
                }

                var currentTagValue = evo.tagGet(lu + LU_DIFFQMOM);
                var tagToLoad = currentTagValue.getTag();
                if (history.lastPoll < now - 6000) {
                    var loadTill = Date.from(Instant.now());
                    try {
                        log.trace("Подгружаем данные для {}, интервал от {} до {}", tagToLoad.getTagName(),
                                Date.from(Instant.ofEpochMilli(millisToFetchFrom)),
                                loadTill);
                        var fetchedData =
                                evo.tagGetHistory(Set.of(tagToLoad), Date.from(Instant.ofEpochMilli(millisToFetchFrom)),
                                        loadTill, 1000000, 0, false);
                        fetchedData.forEach(tv -> {
                            if (!tv.getInvalid()) {
                                history.fetchedData.put(tv.getTimestamp().getTime(), tv.getValue());
                            }
                        });
                    } catch (RuntimeException e) {
                        log.error("Не удалось подгрузить данные для {}, интервал от {} до {}: {}. Более не пытаемся.", tagToLoad.getTagName(),
                                Date.from(Instant.ofEpochMilli(millisToFetchFrom)),
                                loadTill, e.getMessage());
                    }

                    history.lastPoll = Math.max(history.lastPoll, loadTill.getTime());
                }

                log.trace("Отбор за час от {}", Date.from(Instant.ofEpochMilli(millisLastHour)));
                var lastHourAverage = history.fetchedData.entrySet().stream()
                        .filter(e -> e.getKey() >= millisLastHour)
                        .mapToDouble(e -> e.getValue()).average();
                var currentValue = getFiniteValueOrNull(currentTagValue);

                setDataAndAlarms(lastHourAverage, currentValue == null, lu, LU_DIFFQAVG, LU_DIFFQAVGLIMITMIN, LU_DIFFQAVGLIMITMAX,
                        LU_DIFFQAVGALARM, alarmsNeeded);

                if (stationModeSince > 0) {
                    log.trace("Отбор за стационарный режим от {}", Date.from(Instant.ofEpochMilli(stationModeSince)));
                    var filterFrom = stationModeSince;
                    var sinceNormalAverage = history.fetchedData.entrySet().stream()
                            .filter(e -> e.getKey() >= filterFrom)
                            .mapToDouble(e -> e.getValue()).average();
                    if (sinceNormalAverage.isEmpty()) {
                        // фикс расхождения в милисекундах + быстрее получить данные, мимо исторических в случае начала периода
                        sinceNormalAverage = OptionalDouble.of(getFiniteValueOrNull(evo.tagGet(tagToLoad)));
                    }
                    setDataAndAlarms(sinceNormalAverage, currentValue == null, lu, LU_DIFFQAVGSTATION, LU_DIFFQAVGLIMITSTATIONMIN,
                            LU_DIFFQAVGLIMITSTATIONMAX, LU_DIFFQAVGALARMSTATION, alarmsNeeded);
                } else {
                    setValueAndInvalid(lu + LU_DIFFQAVGSTATION, Float.NaN, true);
                }
            } catch (Exception e) {
                log.error("Не удалось посчитать средние значения для {}", lu, e);
            }
        });
    }

    private void setDataAndAlarms(OptionalDouble valueOpt, boolean forceInvalid, String lu, String paramValue, String paramLimitMin, String paramLimitMax, String paramAlarm, boolean alarmsNeeded) {
        if (forceInvalid) {
            setValueAndInvalid(lu + paramValue, Float.NaN, true);
            setValueAndInvalid(lu + paramAlarm, false, true);
            return;
        }
        var newValue = (float) valueOpt.orElse(0);
        setValue(lu + paramValue, newValue);

        if (!alarmsNeeded) {
            setValue(lu + paramAlarm, false);
            return;
        }

        var limitMin = getFiniteValueOrNull(evo.tagGet(lu + paramLimitMin));
        var limitMax = getFiniteValueOrNull(evo.tagGet(lu + paramLimitMax));
        if (limitMin != null && Float.compare(newValue, limitMin) < 0) {
            setValue(lu + paramAlarm, true);
        } else if (limitMax != null && Float.compare(limitMax, newValue) < 0) {
            setValue(lu + paramAlarm, true);
        } else {
            setValue(lu + paramAlarm, false);
        }
    }

    @Override
    protected void calc() {
        HashSet<String> mtNames = getMtNames(props.getScope());
        log.trace("Обработаем Линейные Участки в Магистральных Трубопроводах {}", mtNames);
        mtNames.forEach(tagName -> processAllNestedAt(tagName));
    }

    protected void keepAsHistory(List<TagValue> values, String luName) {
        var pollMillis = getWallclock().toEpochMilli();
        var history = lu2history.get(luName);
        if (history != null) {
            values.forEach(tv -> {
                        var value = getFiniteValueOrNull(tv);
                        if (value != null) {
                            history.fetchedData.put(tv.getTimestamp().getTime(), value);
                        }
            });
            history.lastPoll = Math.max(history.lastPoll, pollMillis);
        }
    }

    public void processAllNestedAt(String parentObjectName){
        if (evo.objectExists(parentObjectName)) {
            List<String> nestedObjectNameList = evo.getObjectChildren(parentObjectName);
            nestedObjectNameList.forEach(supposedLuName -> {
                if (evo.findTag(supposedLuName + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    var borderURs = extractBorderUR(supposedLuName);
                    if (borderURs == null) {
                        log.warn("На участке {} нет краевых расходомеров", supposedLuName);
                    } else {
                        log.info("На участке {} краевые расходомеры {} и {}",
                                supposedLuName, borderURs.getFirst().getObjectName(), borderURs.getSecond().getObjectName());
                        lu2borders.put(supposedLuName, borderURs);
                        try {
                            var qvFirst           = evo.findTag(borderURs.getFirst().getObjectName() +
                                    UrStructure.UR_QVMOM);
                            var qvFirstManual     = evo.findTag(borderURs.getFirst().getObjectName() + UrStructure.UR_QVMOMMANUAL);
                            var qvFirstIsManual   = evo.findTag(borderURs.getFirst().getObjectName() + UrStructure.UR_MANUAL);
                            var qvFirstIsDisabled = evo.findTag(borderURs.getFirst().getObjectName() + UrStructure.UR_DISABLE);
                            var qvLast            = evo.findTag(borderURs.getSecond().getObjectName() + UrStructure.UR_QVMOM);
                            var qvLastManual      = evo.findTag(borderURs.getSecond().getObjectName() + UrStructure.UR_QVMOMMANUAL);
                            var qvLastIsManual    = evo.findTag(borderURs.getSecond().getObjectName() + UrStructure.UR_MANUAL);
                            var qvLastIsDisabled  = evo.findTag(borderURs.getSecond().getObjectName() + UrStructure.UR_DISABLE);
                            var luDiffQMom        = evo.findTag(supposedLuName + LU_DIFFQMOM);
                            var luDiffQMomMin     = evo.findTag(supposedLuName + LU_DIFFQMOMLIMITMIN);
                            var luDiffQMomMax     = evo.findTag(supposedLuName + LU_DIFFQMOMLIMITMAX);
                            var luDiffQMomAlarm   = evo.findTag(supposedLuName + LU_DIFFQMOMALARM);
                            var luControl         = evo.findTag(supposedLuName + LuParameters.LuStructure.LU_CONTROL);

                            knownSubscriptions.add(evo.tagSubscribe(l -> keepAsHistory(l, supposedLuName), false, Set.of(luDiffQMom), 1000));

                            //initCall
                            calcQVmom(List.of(), qvFirst, qvFirstIsDisabled, qvFirstIsManual, qvFirstManual,
                                    qvLast, qvLastIsDisabled, qvLastIsManual, qvLastManual,
                                    luDiffQMom, luDiffQMomMin, luDiffQMomMax, luDiffQMomAlarm, luControl);

                            //subscription
                            var subscription = evo.tagSubscribe(l -> calcQVmom(l, qvFirst, qvFirstIsDisabled, qvFirstIsManual, qvFirstManual,
                                    qvLast, qvLastIsDisabled, qvLastIsManual, qvLastManual,
                                    luDiffQMom, luDiffQMomMin, luDiffQMomMax, luDiffQMomAlarm, luControl), false,
                                    Set.of(qvFirst, qvFirstIsDisabled, qvFirstIsManual, qvFirstManual,
                                            qvLast, qvLastIsDisabled, qvLastIsManual, qvLastManual,
                                           luDiffQMomMin, luDiffQMomMax, luControl), 1000);
                            knownSubscriptions.add(subscription);
                            lu2subscription.put(supposedLuName, subscription);
                        } catch (Exception e){
                            log.error("Не удалось оформить подписку для участка {}: {}", supposedLuName, e.getMessage());
                        }
                    }
                }
            });
        }
    }

    private void calcQVmom(List<TagValue> ignored,
                           Tag qvFirst, Tag qvFirstIsDisabled, Tag qvFirstIsManual, Tag qvFirstManual,
                           Tag qvLast, Tag qvLastIsDisabled, Tag qvLastIsManual, Tag qvLastManual,
                           Tag luDiffQMom, Tag luDiffQMomMin, Tag luDiffQMomMax,
                           Tag luDiffQMomAlarm, Tag luControlTag) {
        try {
            var qvFirstTagValue = getTagValue(qvFirst, qvFirstManual, qvFirstIsManual, qvFirstIsDisabled);
            var qvLastTagValue  = getTagValue(qvLast,  qvLastManual,  qvLastIsManual,  qvLastIsDisabled);

           Float qvFloatFirst = getFiniteValueOrNull(qvFirstTagValue);
           Float qvFloatLast = getFiniteValueOrNull(qvLastTagValue);

           if (qvFloatFirst != null && qvFloatLast != null) {
               // Рассчёт вычислимых
               var diff = Math.abs(qvFloatFirst - qvFloatLast);
               setValueAndInvalid(luDiffQMom.getTagName(), diff, false);

               var luControl = getIntegerValueOrNull(luControlTag.getTagName());
               if (luControl != null && luControl == 2) {
                   //для такого режима контроля не  нужны алармы, см HYDRO-520
                   setValueAndInvalid(luDiffQMomAlarm.getTagName(), false, false);
                   return;
               }
               var limitMin = getFiniteValueOrNull(evo.tagGet(luDiffQMomMin));
               var limitMax = getFiniteValueOrNull(evo.tagGet(luDiffQMomMax));
               if (limitMin != null && Float.compare(diff, limitMin) < 0) {
                   setValueAndInvalid(luDiffQMomAlarm.getTagName(), true, false);
               } else if (limitMax != null && Float.compare(limitMax, diff) < 0) {
                   setValueAndInvalid(luDiffQMomAlarm.getTagName(), true, false);
               } else {
                   setValueAndInvalid(luDiffQMomAlarm.getTagName(), false, false);
               }
           } else {
               // Зачистка вычислимых
               setValueAndInvalid(luDiffQMom.getTagName(), Float.NaN, true);
               setValueAndInvalid(luDiffQMomAlarm.getTagName(), false, true);
           }
        } catch (Exception e) {
            log.error("Не удалось выполнить рассчёт для участка {}: {}", luDiffQMom.getObjectName(), e.getMessage(), e);
        }
    }

    private Pair<Tag, Tag> extractBorderUR(String luName) {
        List<String> nestedObjectNameList = evo.getObjectChildren(luName);
        TreeMap<Float, Tag> allUrs = new TreeMap<>();
        nestedObjectNameList.forEach(o -> {
            var tag = evo.findTag(o + ANY_ROOT);
            if (tag.getObjectTypeName().equals(UR_TYPE)) {
                var km = evo.tagGet(o + UrStructure.UR_KM);
                allUrs.put(km.getValue(), tag);
            }
        });
        log.debug("Найденные расходомеры {}",
                allUrs.entrySet().stream().map(e -> String.format("{%.02fкм, %s}", e.getKey(), e.getValue().getObjectName())).collect(Collectors.joining(", ")));
        if (allUrs.size() < 2) {
            return null;
        } else {
            return Pair.of(allUrs.firstEntry().getValue(), allUrs.lastEntry().getValue());
        }

    }

    @AllArgsConstructor
    private class History {
        public long lastPoll;
        public TreeMap<Long, Float> fetchedData;
    }

    @Override
    public void destroy() {
        lu2subscription.clear();
        super.destroy();
    }
}
