package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.KIP_STATION;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.*;

@Slf4j
/*
 * HYDRO-161 Контроль стационарности давлений на ТУ
 */
public class LuStationAlg extends BaseAlgorithm {

    private ConcurrentHashMap<String, List<Integer>> dataParamLu = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();

    public LuStationAlg(Evo evo) {
        super(evo);
        knownExecutors.add(scheduledExecutorService);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::collectLuSettingsAndCalc,
                List.of(LU_TYPE),
                List.of(LU_COUNTKIPNOSTATION, LU_LIMITKIP),
                List.of(LU_TYPE), List.of(LU_STATION));

        initCallBackFn(this::triggerOnKipUpdates,
                List.of(KIP_TYPE),
                List.of(KIP_STATION),
                List.of(LU_TYPE), List.of(LU_STATION));
    }

    private void collectLuSettingsAndCalc(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(luName -> {
            var noStationLimit = getIntegerValueOrNull(luName + LU_COUNTKIPNOSTATION);
            var     aliveLimit = getIntegerValueOrNull(luName + LU_LIMITKIP);
            dataParamLu.put(luName, List.of(
                    noStationLimit == null ? 0 : noStationLimit, // по-умолчанию ноль, т.е. ноль и более - нестационарных => нестационарно
                    aliveLimit == null ? -1 : aliveLimit)); // по-умолчанию минус 1, живых больше этого числа - валидно для рассчётов
            calcStationsLu(luName);
        });
    }

    private void triggerOnKipUpdates(List<TagValue> tagValues) {
        getUniqueParentObjects(tagValues).forEach(this::calcStationsLu);
    }

    private void calcStationsLu(String luName) {
        List<Integer> params = dataParamLu.get(luName);
        if (params != null && params.size() == 2) {
            Integer notStationThreshold = params.get(0);
            Integer onlineThreshold = params.get(1);
            try {
                AtomicInteger countAlive = new AtomicInteger();
                AtomicInteger countNotStation = new AtomicInteger();
                getKipFromLu(luName).forEach(kip -> {
                    try {
                        var isStationary = getBooleanValueOrNull(kip + KIP_STATION);
                        if (isStationary != null) {
                            countAlive.getAndIncrement();
                            if (!isStationary) {
                                countNotStation.getAndIncrement();
                            }
                        }
                    } catch (TagNotFoundException ignored) {
                    }
                });
                if (countAlive.get() < onlineThreshold) { //onlineThreshold по-умолчанию "-1"
                    // Отвалилось слишком много инфы о стационаре датчиков - участок НЕДОСТОВЕРНО нестационарный
                    setValueAndInvalid(luName + LU_STATION, false, true);
                    setValue(luName + LU_CONTROLAUTOTIMELEFT, -1);
                } else if (countNotStation.get() >= notStationThreshold) {
                    // Число достоверно НЕстационарных датчиков больше минимума - участок ДОСТОВЕРНО нестационарный
                    setValue(luName + LU_STATION, false);
                    setValue(luName + LU_CONTROLAUTOTIMELEFT, -1);
                } else {
                    // Число достоверно НЕстационарных датчиков меньше минимума - участок ДОСТОВЕРНО стационарный
                    setValue(luName + LU_STATION, true);
                }
            } catch (Exception e) {
                log.error("Не смогли посчитать стационар для ЛУ: {}, {}", luName,e.getMessage());
            }
        }
    }
}
