package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.KIP_PRESS;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.LU_CONTROL;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.LU_COUNTERKIP;

@Slf4j
/*
 * HYDRO-95 Подсчёт числа датчиков на связи
 */
public class LuCounterKipAlg extends BaseAlgorithm {

    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, Integer> luData = new ConcurrentHashMap<>();

    public LuCounterKipAlg(Evo evo) {
        super(evo);
        initCallBackFn(this::collectLuNames,
                List.of(LU_TYPE), List.of(LU_CONTROL), // Любой параметр, который будет чем-то инициирован даже на свежем стенде
                List.of(), List.of());
        knownExecutors.add(scheduledExecutorService);
    }

    private void collectLuNames(List<TagValue> tv) {
        getUniqueObjects(tv).forEach(luName -> luData.computeIfAbsent(luName, k -> 0));
    }

    @Override
    protected void calc() {
        scheduledExecutorService.scheduleWithFixedDelay(this::countKipOnline,
                2000,
                2000,
                TimeUnit.MILLISECONDS);
    }

    private void countKipOnline() {
        luData.keySet().forEach( luName -> {
                    try {
                        var nestedKips = getKipFromLu(luName);
                        AtomicInteger counter = new AtomicInteger();
                        nestedKips.forEach(kip ->  {
                            var press = getFiniteValueOrNull(kip + KIP_PRESS);
                            if (press != null) {
                                counter.getAndIncrement();
                            }
                        });
                        var counterTag = luName + LU_COUNTERKIP;
                        var previousCount = getIntegerValueOrNull(counterTag);
                        if (previousCount == null || previousCount != counter.get()) {
                            evo.tagSet(counterTag, counter.get());
                        }
                    } catch (Exception e) {
                        log.warn("Не удалось посчитать число активных датчиков на ЛУ {}", luName, e);
                    }
                }
        );
    }

}
