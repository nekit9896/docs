package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.KIP_PRESS;
import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.KIP_PRESSRATE;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.*;


@Slf4j
/*
 * HYDRO-206 Расчет скорости изменения давления датчика
 */
public class KipPressRateAlg extends BaseAlgorithm {
    private final ConcurrentHashMap<String, LuData> luDataMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<PressValue>> dataPress = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Boolean> dataUpdate = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();

    public KipPressRateAlg(Evo evo) {
        super(evo);
        knownExecutors.add(scheduledExecutorService);
    }

    @Override
    protected void calc() {

        initCallBackFn(this::updateLuData,
                List.of(LU_TYPE),
                List.of(LU_PRESSRATEALGORITHM, LU_PRESSRATEKIPINTERVAL, LU_PRESSRATEHISTORYMAXCOUNT, LU_PRESSRATEINTERVALTIME),
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST
        );

        initCallBackFn(this::storePressValue,
                List.of(KIP_TYPE),
                List.of(KIP_PRESS),
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST
        );

        scheduledExecutorService.scheduleWithFixedDelay(() ->
                        calcPressRate(),
                1000,
                1000,
                TimeUnit.MILLISECONDS);
    }

    private void updateLuData(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(luName -> {
        try {
            var limit = getIntegerValueOrNullIgnoreTagNotFound(luName + LU_PRESSRATEHISTORYMAXCOUNT);
            if (limit == null || limit < 2) {
                limit = 50;
            }

            var calcInterval = getIntegerValueOrNullIgnoreTagNotFound(luName + LU_PRESSRATEKIPINTERVAL);
            if (calcInterval == null || calcInterval < 1) {
                calcInterval = 60;
            }

            var algo = getIntegerValueOrNullIgnoreTagNotFound(luName + LU_PRESSRATEALGORITHM);
            if (algo == null || algo == 0) {
                algo = 2;
            }

            var lookbackSecs = getIntegerValueOrNull(luName + LU_PRESSRATEINTERVALTIME);
            if (lookbackSecs == null) {
                lookbackSecs = 120;
            } else if (lookbackSecs < 10) {
                lookbackSecs = 10;
            }

            var luData = new LuData(
                    algo,
                    calcInterval * 1000L,
                    limit,
                    lookbackSecs * 1000L
                    );
            luDataMap.put(luName, luData);
        } catch (Exception e) {
            log.error("Не смогли определить параметры для расчета скорости изменения давления датчика: {}, {}",
                    luName,
                    e.getMessage());
            luDataMap.remove(luName);
        }
        });
    }

    private void storePressValue(List<TagValue> tagValues) {
        tagValues.forEach(tagValue -> {
            try {
                String tagNameKip = tagValue.getTag().getObjectName();
                var storage =  dataPress.computeIfAbsent(tagNameKip, k -> Collections.synchronizedList(new LinkedList<>()));
                if (!storage.isEmpty()) {
                    // Обработка случая "слепленных" по времени данных.
                    // Верим самому последнему пришедшему показателю из тех, кто якобы случился в одно и то же время
                    // у него самое верное время, остальные с более искажённым (задержка)
                    var lastIndex = storage.size() - 1;
                    if (storage.get(lastIndex).time == tagValue.getTimestamp().getTime()) {
                        storage.remove(lastIndex);
                    }
                }
                storage.add(new PressValue(tagValue.getValue(), tagValue.getInvalid(), tagValue.getTimestamp().getTime()));
            } catch (Exception e) {
                log.error("Не смогли получить параметры для расчета скорости изменения давления датчика: {}, {}",
                        tagValue.getTag().getObjectName(), e.getMessage());
            }
        });
    }

    private void calcPressRate() {
        var now = getWallclock();
        if (isPaused()) return;
        var startTime = System.currentTimeMillis();
        try {
            luDataMap.entrySet().forEach(e -> {
                var luName = e.getKey();
                var luData = e.getValue();
                var nowMillis = now.toEpochMilli();
                long lookbackThreshold = nowMillis - luData.lookbackMs();

                Set<String> setKip = getKipFromLu(luName);
                for (String tagNameKip : setKip) {
                    var storedList = dataPress.get(tagNameKip);
                    if (storedList == null) {
                        log.trace("До датчику {} ни разу не пришли значения", tagNameKip);
                        continue;
                    }
                    long lastCalcTime = evo.tagGet(tagNameKip + KIP_PRESSRATE).getTimestamp().getTime();
                    long intervalDuration = nowMillis - lastCalcTime;


                    { // отсев по времени, но не опустошаем список до нуля
                        if (luData.algorithm == 1) {
                            // Для алгоритма двух точке обычно нужны точки с прошлого "окна"
                            while (storedList.size() > 1) {
                                // оставляем или то, что точно совпадёт с границей интервала или ближайшее из прошлого
                                if (storedList.get(0).time < lookbackThreshold && storedList.get(1).time <= lookbackThreshold) {
                                   storedList.remove(0);
                                } else {
                                    // дошли до актуальных отметок
                                    break;
                                }
                            }

                            // если осталось много - оставляем самые свежие, но самую первую точку (начало интервала) сохраним
                            while (storedList.size() > luData.windowLimit) {
                                if (storedList.size() >= 3) { // независимо от настроек сохраним самое старое и самое свежее
                                    storedList.remove(1);
                                }
                            }
                        } else {
                            // Для линейной апроксимации нужны точки только внутри актуального "окна"
                            while (!storedList.isEmpty()) {
                                if (storedList.get(0).time < lookbackThreshold) {
                                    storedList.remove(0);
                                } else {
                                    break;
                                }
                            }
                            // по методичке удалем начало окна, если значений слишком много
                            while (!storedList.isEmpty() && storedList.size() > luData.windowLimit) {
                                 storedList.remove(0);
                            }
                        }
                    }

                    if (luData.algorithm != null) {
                        if (intervalDuration >= luData.calcIntervalMs) {
                             switch (luData.algorithm) {
                                 case 1 -> calcPressRateTwoPoint(tagNameKip, intervalDuration);
                                 case 2 -> calcPressRateApprox(tagNameKip);
                             }
                        }
                    }
                }
            });
        }
        catch (Exception e) {
            log.error("Не получилось вычислить Скорость измения давлений", e);
        } finally {
            var time = System.currentTimeMillis() - startTime;
            if (time > 1000) {
                log.info("Цикл подсчёта PressRate по {} датчикам занял {}мс", dataPress.size(), time);
            }
        }

    }

    private void calcPressRateTwoPoint(String tagNameKip, long windowMillis) {
        if (dataPress.get(tagNameKip) == null)
            return;
        var pressList = List.copyOf(dataPress.get(tagNameKip));
        int len = pressList.size();
        float v = 0;
        boolean vInvalid = true;
        if (len == 1) {
            v = 0;
            var data0 = pressList.get(0);
            vInvalid = data0.invalid;
        } else if (len >= 2) {
            var data0 = pressList.get(0);
            var dataN = pressList.get(len - 1);
            // умножаем на 60000, чтобы получить величину изменения в размерности мин^-1 из мс^-1
            v = 60000 * (dataN.value - data0.value) / windowMillis;
            vInvalid = data0.invalid && dataN.invalid;
        }
        setValueAndInvalid(tagNameKip + KIP_PRESSRATE, v, vInvalid);
    }

    private void calcPressRateApprox(String tagNameKip) {
        var pressList = new ArrayList<>(dataPress.get(tagNameKip));// копируем в изменяемую структуру

        int n = pressList.size();
        double v = 0;
        boolean vInvalid = true;
        if (n == 1) {
            v = 0;
            var data0 = pressList.get(0);
            vInvalid = data0.invalid;
        } else if (n >= 2) {
            // Создаём N+1 точку, это клон самой свежей, но с текущим временем
            {
                var lastItem = pressList.get(pressList.size() - 1);
                pressList.add(new PressValue(lastItem.value, lastItem.invalid, getWallclock().toEpochMilli()));
                n++;
            }

            double sumY = 0, sumXY = 0, sumX2 = 0;
            double sumX = 0;
            boolean anyInvalid = false;
            long timeOffset = 0;

            for (int i = 0; i < n; i++) {
                var data = pressList.get(i);
                if (i == 0) {
                    //Уход от переполнения long, нам нужен только коэффициент наклона линии
                    timeOffset = data.time;
                }
                anyInvalid = anyInvalid || data.invalid;
                double x = data.time - timeOffset;
                float y = data.value;
                sumX += x;
                sumY += y;
                sumXY += x * y;
                sumX2 += x * x;
            }

            double denominator = n * sumX2 - sumX * sumX;
            if (denominator == 0) {
                vInvalid = true;
                v = 0;
            } else {
                // умножаем на 60000, чтобы получить величину изменения в размерности мин^-1 из мс^-1
                v = 60000 * ((n * sumXY - sumX * sumY) / denominator);
                vInvalid = anyInvalid;
            }
        }
        setValueAndInvalid(tagNameKip + KIP_PRESSRATE, (float) v, vInvalid);
    }

    private record PressValue(float value, boolean invalid, long time) {}
    private record LuData(Integer algorithm, Long calcIntervalMs, Integer windowLimit, Long lookbackMs) {}
}
