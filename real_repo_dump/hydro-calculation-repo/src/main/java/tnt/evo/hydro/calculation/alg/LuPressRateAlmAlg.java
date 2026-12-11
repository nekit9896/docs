package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.KIP_PRESSRATE;
import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.KIP_PRESSRATEINTERVAL;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.*;

@Slf4j
/*
 * HYDRO-207 Расчет скорости изменения давления
 **/
public class LuPressRateAlmAlg extends BaseAlgorithm {

    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
    private ConcurrentHashMap<String, List<Long>> datePressRateIntervalTime = new ConcurrentHashMap<>();

    public LuPressRateAlmAlg(Evo evo) {
        super(evo);
        knownExecutors.add(scheduledExecutorService);
    }

    @Override
    protected void calc() {
        initSubscribeLU();
        initScheduledExecutorService();
    }

    private void initSubscribeLU() {
        initCallBackFn(this::calcLuPressRateParams,
                List.of(LU_TYPE),
                List.of(LU_PRESSRATEINTERVALTIME,
                        LU_PRESSRATEKIPLIMIT,
                        LU_PRESSRATELIMIT),
                List.of(LU_TYPE),
                List.of(LuParameters.LuStructure.LU_ALMRATELIMITPRESS));
    }

    private void initScheduledExecutorService() {
        scheduledExecutorService.scheduleWithFixedDelay(this::calcAlmRateLimitPress,
                2000,
                1000,
                TimeUnit.MILLISECONDS);
    }

    private void calcLuPressRateParams(List<TagValue> tagValues) {
       getUniqueObjects(tagValues).forEach(tagNameLu -> {
            try {
                TagValue tagValuePressRateIntervalTime = evo.tagGet(tagNameLu + LU_PRESSRATEINTERVALTIME);
                List<Long> params = new ArrayList<>();
                //время сигнала 0
                params.add(tagValuePressRateIntervalTime.getTimestamp().getTime());
                //уставка сигнала 1
                var pressRateIntervalTime = getIntegerValueOrNull(tagValuePressRateIntervalTime);
                if (pressRateIntervalTime == null) {
                    pressRateIntervalTime = 120;
                } else if (pressRateIntervalTime < 10) {
                    pressRateIntervalTime = 10;
                }
                params.add(pressRateIntervalTime * 1000L);
                datePressRateIntervalTime.put(tagNameLu, params);
            } catch (Exception e) {
                log.error("Не смогли определить параметры для расчета скорости изменения давления датчика: {}, {}, {}",
                        tagNameLu,
                        LU_PRESSRATEINTERVALTIME,
                        e.getMessage());
            }
        });
    }

    synchronized private void calcAlmRateLimitPress() {
        if (isPaused()) {
            return;
        }
        for (Map.Entry<String, List<Long>> entry : datePressRateIntervalTime.entrySet()) {
            String luName = entry.getKey();
            try {
                List<Long> params = entry.getValue();
                long currTime = getWallclock().toEpochMilli();;
                long timeStamp = params.get(0);
                long pressRateIntervalTime = params.get(1);
                if ((currTime - timeStamp) < pressRateIntervalTime)
                    continue;

                List<String> nestedNameList = evo.getObjectChildren(luName);

                final int[] countPressRate = {0};

                float pressRatelimit = getValue(luName + LU_PRESSRATELIMIT, Float.class);

                nestedNameList.forEach(tagKip -> {
                    try {
                        if (evo.findTag(tagKip + ANY_ROOT).getObjectTypeName().equals(KIP_TYPE)) {
                            TagValue tagValuePressRate = evo.tagGet(tagKip + KIP_PRESSRATE);

                            float pressRateValue = tagValuePressRate.getValue();
                            boolean pressRateInvalid = tagValuePressRate.getInvalid();

                            evo.tagSet(tagKip + KIP_PRESSRATEINTERVAL,
                                    pressRateValue,
                                    pressRateInvalid);
                            if (!pressRateInvalid) {
                                if (pressRateValue > pressRatelimit)
                                    countPressRate[0]++;
                            }
                        }
                    } catch (TagNotFoundException e) {

                    }
                });

                evo.tagSet(luName + LU_PRESSRATEINTERVALTIME,
                        (int) pressRateIntervalTime / 1000L);

                int pressRateKiplimit = getValue(luName + LU_PRESSRATEKIPLIMIT, Integer.class);

                if (!isAlarmsNeededForLu(luName)) {
                    setValue(luName + LU_ALMRATELIMITPRESS, false);
                } else {
                    boolean almRateLimitPress = countPressRate[0] >= pressRateKiplimit;
                    setValue(luName + LU_ALMRATELIMITPRESS, almRateLimitPress);
                }
            } catch (
                    Exception e) {
                log.error("Не смогли расчитать скорости изменения давления датчика для ЛУ : {}, {}",
                        luName, e.getMessage());
            }
        }
    }
}
