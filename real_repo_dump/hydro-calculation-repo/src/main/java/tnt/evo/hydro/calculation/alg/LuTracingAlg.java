package tnt.evo.hydro.calculation.alg;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Pair;
import tnt.evo.hydro.calculation.structure.KipParameters.KipStructure;
import tnt.evo.hydro.calculation.structure.LuParameters.LuStructure;
import tnt.evo.hydro.calculation.structure.UrParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;

@Slf4j
/**
 * HYDRO-406 Следы (Трассировка)
 */
public class LuTracingAlg extends BaseAlgorithm {

    private final ScheduledExecutorService executorService = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, ScheduledFuture> nameToTask = new ConcurrentHashMap<>();
    private final Map<String, HashMap<Pair<String, String>, LinkedHashMap<Long, String>>> nameToData = new ConcurrentHashMap<>();

    public LuTracingAlg(Evo evo) {
        super(evo);
        knownExecutors.add(executorService);
    }

    @Override
    protected void calc() {
            initCallBackFn(this::luTraceOnOff,
                    List.of(LU_TYPE),
                    List.of(
                            LuStructure.LU_TRACESON,
                            LuStructure.LU_TRACESOFF

                    ),
                    List.of(LU_TYPE),
                    List.of(LuStructure.LU_TRACESON,
                            LuStructure.LU_TRACESOFF));
    }

    private void luTraceOnOff(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(lu -> {
            var offTagName = lu + LuStructure.LU_TRACESOFF;
            var onTagName = lu + LuStructure.LU_TRACESON;
            var on = getBooleanValueOrNull(onTagName);
            var off = getBooleanValueOrNull(offTagName);
            if (off != null && off) {
                setValue(offTagName, false);
                stopTracingFor(lu);
            }
            if (on != null && on) {
                setValue(onTagName, false);
                startTracingFor(lu);
            }
        });
    }

    private void stopTracingFor(String luName) {
        log.info("Заканчиваем трассировку для {}", luName);
        killTaskIfAlive(luName);
        var data = nameToData.get(luName);
        //Если повторный стоп на только что очнувшееся приложение - надо зачистить.
        if (data == null || data.isEmpty()) {
            initLuStruct(luName);
        }
        if (data != null) {
            data.keySet().forEach(pair -> {
                try {
                    setValueAndInvalid(pair.getRight(), List.of(), true);
                } catch (Exception ex) {
                    log.warn("Не удалось очистить трассировки {} при остановке процесса: {}", pair.getRight(), ex.getMessage());
                }
            });
        }
        nameToData.remove(luName);
        updateLastValueAndInvalid(luName + LuStructure.LU_TRACEON);
        setValue(luName + LuStructure.LU_TRACEON, false);
    }

    private void killTaskIfAlive(String luName) {
        var task = nameToTask.get(luName);
        if (task != null && !task.isDone() && !task.isCancelled()) {
            try {
                log.trace("Отменяем задание на трассировку {}", luName);
                task.cancel(true);
            } catch (Exception e) {
                log.warn("Не удалось отменить задание на трассировку {}", luName, e);
            }
        }
    }

    private void startTracingFor(String luName) {
        log.info("Начинаем трассировку для {}", luName);
        try {
            killTaskIfAlive(luName);
            setValue(luName + LuStructure.LU_TRACEON, true);
            initLuStruct(luName);
            doTraceIteration(luName);
        } catch (Exception e) {
            log.error("Не смогли начать трассировку для {}: {}", luName, e.getMessage());
            setValue(luName + LuStructure.LU_TRACEON, false);
            killTaskIfAlive(luName);
        }
    }

    private void initLuStruct(String luName) {
        var data = new HashMap<Pair<String, String>, LinkedHashMap<Long, String>>();
        evo.getObjectChildren(luName).forEach(childName -> {
            try {
                var childTag = evo.findTag(childName + ANY_ROOT);
                switch (childTag.getObjectTypeName()) {
                    case KIP_TYPE:
                        registerDataItem(childName + KipStructure.KIP_PRESS, childName + ".TI.TracesPress", data);
                        registerDataItem(childName + KipStructure.KIP_HEAD, childName + ".TI.TracesHead", data);
                        registerDataItem(childName + KipStructure.KIP_PRESSDELTA, childName + ".TI.TracesPressDelta",
                                data);
                        registerDataItem(childName + KipStructure.KIP_HEADDELTA, childName + ".TI.TracesHeadDelta",
                                data);
                        break;
                    case UR_TYPE:
                        registerDataItem(childName + UrParameters.UrStructure.UR_QVMOM, childName + ".TI.TracesQVmom",
                                data);
                        registerDataItem(childName + UrParameters.UrStructure.UR_QVMOMDELTA,
                                childName + ".TI.TracesQVmomDelta", data);
                        break;
                    default:
                }
            } catch (Exception e) {
                log.warn("Проблема при построении списка узлов для трассировки участка {}: {}", luName, e.getMessage());
            }
        });

        nameToData.put(luName, data);
    }

    private void registerDataItem(String tagFrom, String tagTo, HashMap<Pair<String, String>, LinkedHashMap<Long, String>> data) {
        try {
            evo.findTag(tagFrom);
            evo.findTag(tagTo);
            data.put(Pair.of(tagFrom, tagTo), new LinkedHashMap<>());
        } catch (Exception e) {
            log.error("Не удалось зарегистрировать соответствие для трассировки {} -> {}: {}", tagFrom, tagTo, e.getMessage());
        }
    }

    private void doTraceIteration(String luName){
        log.trace("Выполняем цикл трассировки для {}", luName);

        int traceTTLSecs = getTraceTTLSecs(luName);
        if (traceTTLSecs > 0) {
            log.trace("Ограничиваем хранение трассировок окном в {}сек", traceTTLSecs);
        }

        var data = nameToData.get(luName);
        if (data != null) {
            processDataItem(data, traceTTLSecs);
        }

        var traceDelaySecs = getIntegerValueOrNull(luName +  LuStructure.LU_TRACEINTERVAL);
        if (traceDelaySecs == null || traceDelaySecs < 1) {
            log.warn("Интервал трассировки не определен: {}={}, повторного цикла не будет, завершаем трассировку",
                    luName +  LuStructure.LU_TRACEINTERVAL, traceDelaySecs);
            stopTracingFor(luName);
            return;
        }
        var task = executorService.schedule(() -> doTraceIteration(luName), traceDelaySecs, TimeUnit.SECONDS);
        nameToTask.put(luName, task);
    }

    private void processDataItem(HashMap<Pair<String, String>, LinkedHashMap<Long, String>> data, int traceTTLSecs) {
        var now = getWallclock().toEpochMilli();
        long traceTimeSameForAll = now;
        data.entrySet().forEach(e -> {
            var tagNameToRead = e.getKey().getLeft();
            var tagNameToWrite = e.getKey().getRight();
            try {
                var tagValue = evo.tagGet(tagNameToRead);
                var currentValue = "";
                if (!tagValue.getInvalid()) {
                    currentValue = tagValue.getValue().toString();
                }
                var traces = e.getValue();
                var timeThreshold = now - (traceTTLSecs * 1000);
                if (traceTTLSecs > 0) {
                    var keysToRemove = traces.keySet().stream().filter(k -> k < timeThreshold).collect(Collectors.toSet());
                    if (!keysToRemove.isEmpty()) {
                        log.trace("Удаляем по TTL {} записей для {}", keysToRemove.size(), tagNameToRead);
                        keysToRemove.forEach(traces::remove);
                    }
                }
                traces.put(traceTimeSameForAll, currentValue + ","+ traceTimeSameForAll);
                setValue(tagNameToWrite, new ArrayList<>(traces.values()));
            } catch (Exception ex) {
                log.warn("Не удалось добавить трассировку по тегу {}: {}", tagNameToRead, ex.getMessage(), ex);
            }
        });
    }

    private int getTraceTTLSecs(String luName) {
        int traceTTLSecs = 0;
        var ignoreTTL = getBooleanValueOrNull(luName +  LuStructure.LU_TRACEIGNORETTL);
        if (ignoreTTL == null || !ignoreTTL) {
            var traceTTLSecsRaw = getIntegerValueOrNull(luName +  LuStructure.LU_TRACETTL);
            if (traceTTLSecsRaw != null && traceTTLSecsRaw > 0) {
                traceTTLSecs = traceTTLSecsRaw;
            }
        }
        return traceTTLSecs;
    }

}
