package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.KipParameters;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evo.hydro.calculation.utils.CommaFormatter;
import tnt.evo.hydro.calculation.utils.PressureFormatter;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
/*
 * HYDRO-232 Контроль выхода текущего давления за допустимый диапазон по двум и более смежным точкам
 */
public class LuAlmPressDevAlg extends BaseAlgorithm {
    MtProps props;
    PressureFormatter pressureFormatter;
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
    private final ConcurrentHashMap<String, Float> dataKipDev = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataKipKm = new ConcurrentHashMap<>();
    private final HashMap<String, Set<List<Float>>> dataPrevDevKm = new HashMap<>();
    private final Set<String> dataLu = new HashSet<>();

    public LuAlmPressDevAlg(Evo evo, MtProps mtProps, PressureFormatter pressureFormatter) {
        super(evo);
        this.props = mtProps;
        this.pressureFormatter = pressureFormatter;
        knownExecutors.add(scheduledExecutorService);
    }

    synchronized private void addDataLu(String luName) {
        dataLu.add(luName);
    }

    synchronized private Set<String> getDataLu() {
        return this.dataLu;
    }

    @Override
    protected void calc() {
        HashSet<String> mtNames = getMtNames(props.getScope());
        log.info("Обработаем Линейные Участки в Магистральных Трубопроводах {}", mtNames);
        mtNames.forEach(this::processAllNestedAt);
        initSubscribe();
    }

    public void processAllNestedAt(String parentObjectName) {
        if (evo.objectExists(parentObjectName)) {
            List<String> nestedObjectNameList = evo.getObjectChildren(parentObjectName);
            log.info("Внутри {} содержатся {}", parentObjectName, nestedObjectNameList);
            nestedObjectNameList.forEach(tag -> {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    addDataLu(tag);
                    dataPrevDevKm.put(tag, new HashSet<>());
                }
            });
        }
    }

    private void initSubscribe() {
        initSubscribeKip();
        initScheduledExecutorService();
    }

    private void initSubscribeKip() {
        initCallBackFn(this::calcDevPressKipCB,
                List.of(KIP_TYPE),
                List.of(KipParameters.KipStructure.KIP_KM,
                        KipParameters.KipStructure.KIP_PRESS,
                        KipParameters.KipStructure.KIP_PRESSRANGEMAX,
                        KipParameters.KipStructure.KIP_PRESSRANGEMIN),
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST);
    }

    private void initScheduledExecutorService() {
        scheduledExecutorService.scheduleWithFixedDelay(() ->
                        calcAlmPressDev(),
                1000,
                1000,
                TimeUnit.MILLISECONDS);
    }

    private void calcDevPressKipCB(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(tagNameKip -> {
            try {
                var press = getFiniteValueOrNull(tagNameKip + KipParameters.KipStructure.KIP_PRESS);
                var km = getFiniteValueOrNull(tagNameKip + KipParameters.KipStructure.KIP_KM);
                if (press == null || km == null) {
                    dataKipDev.remove(tagNameKip);
                    dataKipKm.remove(tagNameKip);
                    return;
                }
                var pressRangeMax = getFiniteValueOrNull(tagNameKip + KipParameters.KipStructure.KIP_PRESSRANGEMAX);
                var pressRangeMin = getFiniteValueOrNull(tagNameKip + KipParameters.KipStructure.KIP_PRESSRANGEMIN);
                float delatP = 0;
                if (pressRangeMax != null && press > pressRangeMax)
                    delatP = press - pressRangeMax;
                else if (pressRangeMin != null && press < pressRangeMin)
                    delatP = press - pressRangeMin;

                dataKipDev.put(tagNameKip, delatP);
                dataKipKm.put(tagNameKip, km);

            } catch (Exception e) {
                log.error("Не смогли расчитать отклонение на датчике давления: {}, {}",
                        tagNameKip,
                        e.getMessage());
                dataKipDev.remove(tagNameKip);
                dataKipKm.remove(tagNameKip);
            }
        });
    }

    private void calcAlmPressDev() {

        for (String luName : getDataLu()) {
            try {
                if (!isAlarmsNeededForLu(luName)) {
                    //для такого режима контроля не  нужны алармы, см HYDRO-520
                    log.trace("Пропускаем участок {}", luName);
                    continue;
                }
                Set<String> kipList = getKipFromLu(luName);

                LinkedHashMap<String, Float> currKipDev = dataKipDev.entrySet().stream()
                        // оставляем только ключи из kipList
                        .filter(e -> kipList.contains(e.getKey()))
                        // сортируем по km из dataKipKm
                        .sorted(Comparator.comparingDouble(e -> dataKipKm.getOrDefault(e.getKey(), Float.MAX_VALUE)))
                        // собираем в LinkedHashMap чтобы сохранить порядок
                        .collect(LinkedHashMap::new,
                                (m, e) -> m.put(e.getKey(), e.getValue()),
                                LinkedHashMap::putAll);


                // группируем объекты, между нулями (т.е. где есть отклонения)
                List<Float> valuesDev = new ArrayList<>();
                List<List<Float>> allvaluesDev = new ArrayList<>();

                List<Float> kmsDev = new ArrayList<>();
                List<List<Float>> allkmsDev = new ArrayList<>();

                float lastDev = 0;
                for (Map.Entry<String, Float> entry : currKipDev.entrySet()) {
                    float dev = entry.getValue();
                    if (dev != 0f // группируем только отклонения
                            && (Float.compare(lastDev, 0f) == 0 ||
                            Float.compare(Math.signum(dev), Math.signum(lastDev)) ==
                                    0) // вся группа должна быть одного знака
                    ) {
                        String tagName = entry.getKey();
                        float km = dataKipKm.get(tagName);
                        valuesDev.add(dev);
                        kmsDev.add(km);
                    } else {
                        if (valuesDev.size() > 1) {
                            allvaluesDev.add(new ArrayList<>(valuesDev));
                            allkmsDev.add(new ArrayList<>(kmsDev));
                        }
                        valuesDev.clear();
                        kmsDev.clear();
                    }
                    lastDev = dev;
                }

                if (valuesDev.size() > 1) {
                    allvaluesDev.add(new ArrayList<>(valuesDev));
                    allkmsDev.add(new ArrayList<>(kmsDev));
                }


                Set<List<Float>> prevDevKm = dataPrevDevKm.get(luName);

                var alarmCounter = 0;
                var alarmTagName = luName + LuParameters.LuStructure.LU_ALMDEVPRESS;
                List<List<Float>> newDevKm = new ArrayList<>();
                int alarmSequenceId = 0;
                var alarmTime = getWallclock();
                for (int i = 0; i < allkmsDev.size(); i++) {
                    List<Float> groupkmDev = allkmsDev.get(i);
                    if (!prevDevKm.contains(groupkmDev)) {
                        newDevKm.add(groupkmDev);
                        getParamAlarmAlmDev(allvaluesDev.get(i), groupkmDev, luName, alarmTagName, alarmSequenceId++, alarmTime);
                        alarmCounter++;
                    }
                }
                if (alarmCounter > 10) {
                    log.warn("Создано {} алармов за итерацию для {}", alarmCounter,
                            luName + LuParameters.LuStructure.LU_ALMDEVPRESS);
                }

                dataPrevDevKm.get(luName).clear();
                dataPrevDevKm.get(luName).addAll(allkmsDev);

                //Для выбора состояния индикатора участка, см LuIndicatorControlAlg
                setValue(luName + LuParameters.LuStructure.LU_ALMDEVPRESS, !allkmsDev.isEmpty());
            } catch (Exception e) {
                log.error("Не получилось рассчитать для участка {}", luName, e);
            }
        }
    }

    private void getParamAlarmAlmDev(List<Float> devValue, List<Float> deKm, String luName, String alarmTagName, int seqId, Instant time) {
        float maxDev = Collections.max(devValue);
        float minDev = Collections.min(devValue);
        float leftKm = Collections.min(deKm);
        float rightKm = Collections.max(deKm);

        String text;
        if ( minDev < 0) {
            text = String.format("Давление ниже коридора на %s на участке %s км - %s км",
                    pressureFormatter.format(-minDev),
                    CommaFormatter.format2digits(leftKm),
                    CommaFormatter.format2digits(rightKm));
        } else {
            text = String.format("Давление выше коридора на %s на участке %s км - %s км",
                    pressureFormatter.format(maxDev),
                    CommaFormatter.format2digits(leftKm),
                    CommaFormatter.format2digits(rightKm));
        }
        setAlarm(alarmTagName,
                getParseableAlarmMessageForLu(luName, text),
                "Отклонение по смежным датчикам", true, "AC0", seqId, time);
    }
}
