package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.KipParameters.KipStructure;
import tnt.evo.hydro.calculation.structure.LuParameters.LuStructure;
import tnt.evo.hydro.calculation.structure.SgluParameters.SgluStructure;
import tnt.evo.hydro.calculation.structure.UrParameters.UrStructure;
import tnt.evo.hydro.calculation.utils.CommaFormatter;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
/*
 * HYDRO-150 Постановка ТУ на контроль
 * HYDRO-234 Порядок запуска алгоритмов при постановке на автоматический контроль
 */
public class LuControlSetAlg extends BaseAlgorithm {
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
    private final ConcurrentHashMap<String, List<Float>> dataCarrierHeadDev = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<Float>> dataLuKm = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataHeadRangeMax = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataKipKm = new ConcurrentHashMap<>();
    private final HashMap<String, Set<List<Float>>> dataPrevDevKm = new HashMap<>();
    private final Set<String> dataLu = new HashSet<>();
    MtProps props;

    public LuControlSetAlg(Evo evo, MtProps mtProps) {
        super(evo);
        this.props = mtProps;
        knownExecutors.add(scheduledExecutorService);
    }

    synchronized private void addDataLu(String luName) {
        dataLu.add(luName);
    }

    synchronized private void removeDataLu(String luName) {
        dataLu.remove(luName);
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

    private void initSubscribe() {
        initSubscribeKip();
        initScheduledExecutorService();
    }

    private void initScheduledExecutorService() {
        scheduledExecutorService.scheduleWithFixedDelay(() ->
                        calcAlmDevRangeHeadCarrier(),
                2000,
                1000,
                TimeUnit.MILLISECONDS);
    }

    private void initSubscribeKip() {
        initCallBackFn(this::calcHeadRangeMaxKipCB,
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_KM,
                        KipStructure.KIP_HEADRANGEMAX),
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST);
    }

    public void processAllNestedAt(String parentObjectName) {
        if (evo.objectExists(parentObjectName)) {
            List<String> nestedObjectNameList = evo.getObjectChildren(parentObjectName);
            log.info("Внутри {} содержатся {}", parentObjectName, nestedObjectNameList);
            nestedObjectNameList.forEach(tag -> {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    processLu(tag);
                } else {
                    log.debug("{} не принадлежит типу объектов {} ",
                            tag,
                            LU_TYPE);
                }
            });
        }
    }

    private void processLu(String luName) {
        try {
            Tag tagSetControlOn = evo.findTag(luName + LuStructure.LU_SETCONTROLON);
            Tag tagTransitionControlOn = evo.findTag(luName + LuStructure.LU_TRANSITIONCONTROLON);

            var controlTagName = luName + LuStructure.LU_CONTROL;
            setDataValue(controlTagName, evo.tagGet(controlTagName).getValue());
            knownSubscriptions.add(evo.tagSubscribe(l -> execCommand(l, tagSetControlOn, luName, 1),
                    true, Set.of(tagSetControlOn)));
            knownSubscriptions.add(evo.tagSubscribe(l -> execCommand(l, tagTransitionControlOn, luName, 2),
                    true, Set.of(tagTransitionControlOn)));

            Tag tagControlAutoTimeLeft = evo.findTag(luName + LuStructure.LU_CONTROLAUTOTIMELEFT);

            knownSubscriptions.add(evo.tagSubscribe(l -> calcControlAutoTimeLeftCB(l, tagControlAutoTimeLeft, luName),
                    true, Set.of(tagControlAutoTimeLeft), 500));

            Tag tagLuKm = evo.findTag(luName + LuStructure.LU_KM);
            Tag tagCarrierHeadDef = evo.findTag(luName + LuStructure.LU_CARRIERHEADDEF);

            knownSubscriptions.add(evo.tagSubscribe(l -> calcCarrierHeadDefCB(l,
                            tagLuKm,
                            tagCarrierHeadDef,
                            luName),
                    true, Set.of(tagLuKm, tagCarrierHeadDef), 1000));

        } catch (Exception e) {
            try {
                if (evo.findTag(luName + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    log.error("Не удалось оформить подписку на объект {}: {}", luName, e.getMessage());
                }
            } catch (Exception ignored) {

            }
        }
    }

    private void calcCarrierHeadDefCB(List<TagValue> tagValuesIgnored,
                                      Tag tagLuKm,
                                      Tag tagCarrierHeadDef,
                                      String luName) {
        try {
            List<Float> luKmList = evo.tagGet(tagLuKm).getValue();
            List<Float> luCarrierHeadDefList = evo.tagGet(tagCarrierHeadDef).getValue();

            dataCarrierHeadDev.put(luName, luCarrierHeadDefList);
            dataLuKm.put(luName, luKmList);
            addDataLu(luName);

        } catch (Exception e) {
            log.error("Не смогли получить параметры для расчета отклонения : {}, {}, {}, {} ",
                    luName,
                    tagLuKm.getTagName(),
                    tagCarrierHeadDef.getTagName(),
                    e.getMessage());
            removeDataLu(luName);
        }
    }

    private void calcControlAutoTimeLeftCB(List<TagValue> tagValuesIgnored,
                                           Tag tagControlAutoTimeLeft,
                                           String luName) {
        try {

            var controlAutoTimeLeft = getIntegerValueOrNull(evo.tagGet(tagControlAutoTimeLeft));
            if (controlAutoTimeLeft != null && controlAutoTimeLeft == 0) {
                updateStationTagsAndSwitchState(luName, 1);
            }
        } catch (Exception e) {
            log.error("Не смогли выполнить автоматическую постановку на контроль: {}, {}",
                    luName,
                    e.getMessage());
        }
    }

    private void execCommand(List<TagValue> tagValuesIgnored, Tag commandTag, String luName, int toState) {
        try {
            var commandTagValue = evo.tagGet(commandTag);
            var commandIsActive = getBooleanValueOrNull(commandTagValue);
            if (commandIsActive != null && commandIsActive) {
                log.info("Пришла команда {}={} от пользователя {}", commandTag.getTagName(), commandTagValue.getValue(), commandTagValue.getUser());
                updateStationTagsAndSwitchState(luName, toState);
                tagSetWithFutureCheck(commandTag.getTagName(), false, commandTagValue);
            }
        } catch (Exception e) {
            log.error("Не смогли выполнить постановку на контроль: {}, {}",
                    luName,
                    e.getMessage());
        }
    }

    private void updateStationTagsAndSwitchState(String luName, int toState) {
        try {
            var controlTagName = luName + LuStructure.LU_CONTROL;
            var lastControl = getIntegerValueOrNull(evo.tagGet(controlTagName));
            if (lastControl == null) {
                lastControl = 0;
            }
            setDataValue(controlTagName, lastControl);
            if (lastControl != toState) {
                updateLastValueAndInvalid(luName + LuStructure.LU_CONTROLAUTOTIMELEFT);
                setValue(luName + LuStructure.LU_CONTROLAUTOTIMELEFT, -1);
                log.info("Ставим контроль-статус для LU {}  {}->{}", luName, lastControl, toState);
                if (lastControl == 1 && toState == 2) {
                    // бизнес-логику пропускаем, будет только менять статус, см HYDRO-520
                } else {
                    {
                        // Самотёки на момент старта нам ещё не известны. Тут обнуляем, в алгоритме самотёков определим
                        var gravitySegsRegisteredTagName = luName + LuStructure.LU_GRAVITYSEGSREG;
                        updateLastValueAndInvalid(gravitySegsRegisteredTagName);
                        setValueAndInvalid(gravitySegsRegisteredTagName, List.of(), true);
                    }
                    List<String> tagList = evo.getObjectChildren(luName);
                    tagList.forEach(tag -> {
                        try {
                            var curTypeName = evo.findTag(tag + ANY_ROOT).getObjectTypeName();
                            if (curTypeName.equals(KIP_TYPE)) {
                                TagValue tagValuePress = evo.tagGet(tag + KipStructure.KIP_PRESS);
                                float pressure = tagValuePress.getValue();
                                var stationIsInvalid = tagValuePress.getInvalid();
                                var disabled = getBooleanValueOrNull(tag + KipStructure.KIP_DISABLE);
                                if (disabled != null && disabled) {
                                    stationIsInvalid = true;
                                }
                                updateLastValueAndInvalid(tag + KipStructure.KIP_PRESSSTATION);
                                setValueAndInvalid(tag + KipStructure.KIP_PRESSSTATION, pressure, stationIsInvalid);
                            } else if (curTypeName.equals(UR_TYPE)) {
                                TagValue tagValueQvmom = getTagValue(
                                        tag + UrStructure.UR_QVMOM,
                                        tag + UrStructure.UR_QVMOMMANUAL,
                                        tag + UrStructure.UR_MANUAL);
                                var qvmomStation = tagValueQvmom.getValue();
                                var stationIsInvalid = tagValueQvmom.getInvalid();
                                var disabled = getBooleanValueOrNull(tag + UrStructure.UR_DISABLE);
                                if (disabled != null && disabled) {
                                    stationIsInvalid = true;
                                }
                                updateLastValueAndInvalid(tag + UrStructure.UR_QVMOMSTATION);
                                setValueAndInvalid(tag + UrStructure.UR_QVMOMSTATION, qvmomStation, stationIsInvalid);
                            } else if (curTypeName.equals(SGLU_TYPE)) {
                                boolean activity = evo.tagGet(tag + SgluStructure.SGLU_ACTIVITY).getValue();
                                int controlOn = -1;
                                if (activity)
                                    controlOn = 1;
                                updateLastValueAndInvalid(tag + SgluStructure.SGLU_CONTROLON);
                                setValue(tag + SgluStructure.SGLU_CONTROLON, controlOn);
                            }
                        } catch (Exception ignored) {
                            log.warn("Проблема при постановке на контроль участка {}: {}", luName,
                                    ignored.getMessage());
                        }
                    });
                }
                setValue(controlTagName, toState);
            }
        } catch (Exception e) {
            log.error("Не смогли применить зарегистрированное значение : {}, {} ",
                    luName,
                    e.getMessage(), e);
        }
    }

    private void calcHeadRangeMaxKipCB(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(tagNameKip -> {
            try {
                float headRangeMax = getValue(tagNameKip + KipStructure.KIP_HEADRANGEMAX, Float.class);
                float km = getValue(tagNameKip + KipStructure.KIP_KM, Float.class);

                dataHeadRangeMax.put(tagNameKip, headRangeMax);
                dataKipKm.put(tagNameKip, km);

            } catch (Exception e) {
                log.error("Не смогли получить напор на датчике давления: {}, {}",
                        tagNameKip,
                        e.getMessage());
                dataHeadRangeMax.remove(tagNameKip);
                dataKipKm.remove(tagNameKip);
            }
        });
    }

    private void calcAlmDevRangeHeadCarrier() {
        for (String luName : getDataLu()) {
            try {
                var lastControl = getIntegerValueOrNull(evo.tagGet(luName + LuStructure.LU_CONTROL));
                if (lastControl == null || lastControl == 0) {
                    return;
                }

                LinkedHashMap<String, Float> currKipDev = getKipsSortedByKm(luName, dataKipKm);
                log.trace("Участок {} {} ", luName, currKipDev);
                List<Float> kipCarrierHeadDefList = new ArrayList<>();
                List<Float> kipKmCarrierHeadDefList = new ArrayList<>();
                for (Map.Entry<String, Float> entry : currKipDev.entrySet()) {
                    float kmKip = entry.getValue();
                    String tagNameKip = entry.getKey();
                    List<Integer> borderList = getBorderIndex(dataLuKm.get(luName), kmKip);
                    float kipcarrierHeadDef;
                    float kipHead = dataHeadRangeMax.get(tagNameKip);
                    float carrierHeadDef;
                    if (borderList.size() == 1) {
                        carrierHeadDef = dataCarrierHeadDev.get(luName).get(borderList.get(0));
                    } else if (borderList.size() == 2) {
                        int leftIndex = borderList.get(0);
                        int rigthIndex = borderList.get(1);
                        float leftKm = dataLuKm.get(luName).get(leftIndex);
                        float rigthKm = dataLuKm.get(luName).get(rigthIndex);
                        float leftcarrHeadDef = dataCarrierHeadDev.get(luName).get(leftIndex);
                        float rigthcarrHeadDef = dataCarrierHeadDev.get(luName).get(rigthIndex);
                        float tempcarrierHeadDef = Math.max(leftcarrHeadDef, rigthcarrHeadDef);
                        carrierHeadDef = Math.abs(tempcarrierHeadDef) * (leftKm - kmKip) / (leftKm - rigthKm);
                    } else {
                        carrierHeadDef = Float.MAX_VALUE;
                        log.trace("Не смогли определить порог несущей линии для КИП: {} на {} км",
                                tagNameKip,
                                kmKip);
                    }

                    if (kipHead > carrierHeadDef)
                        kipcarrierHeadDef = kipHead - carrierHeadDef;
                    else
                        kipcarrierHeadDef = 0;
                    kipCarrierHeadDefList.add(kipcarrierHeadDef);
                    kipKmCarrierHeadDefList.add(kmKip);
                }
                log.trace("Выход {} {} ", kipCarrierHeadDefList, kipKmCarrierHeadDefList);
                List<Float> valuesDev = new ArrayList<>();
                List<List<Float>> allvaluesDev = new ArrayList<>();

                List<Float> kmsDev = new ArrayList<>();
                List<List<Float>> allkmsDev = new ArrayList<>();

                for (int i = 0; i < kipCarrierHeadDefList.size(); i++) {
                    float dev = kipCarrierHeadDefList.get(i);
                    if (dev != 0f) {
                        float km = kipKmCarrierHeadDefList.get(i);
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
                }
                if (valuesDev.size() > 1) {
                    allvaluesDev.add(new ArrayList<>(valuesDev));
                    allkmsDev.add(new ArrayList<>(kmsDev));
                }
                Set<List<Float>> prevDevKm = dataPrevDevKm.get(luName);

                int alarmSequence = 0;
                var alarmTime = getWallclock();
                for (List<Float> groupkmDev : allkmsDev) {
                    if (!prevDevKm.contains(groupkmDev)) {
                        getParamAlarmAlmDevRange(groupkmDev, luName, alarmSequence++, alarmTime);
                    }
                }
                dataPrevDevKm.get(luName).clear();
                dataPrevDevKm.get(luName).addAll(allkmsDev);

            } catch (Exception e) {
                log.trace("Участок {}", luName, e);
            }
        }
    }

    private void getParamAlarmAlmDevRange(List<Float> deKm, String luName, int sequenceId, Instant time) {

        float leftKm = Collections.min(deKm);
        float rigthKm = Collections.max(deKm);

        String text = "Выход коридора за несущую на участке " + CommaFormatter.format2digits(leftKm) + " км – " + CommaFormatter.format2digits(rigthKm) + " км";
        String text0 = "Коридор выше несущей";
        boolean value = true;
        String alertClassName = "AC0";
        setAlarm(luName + LuStructure.LU_ALMDEVRANGEHEADCARRIER,
                getParseableAlarmMessageForLu(luName, text),
                text0, value, alertClassName, sequenceId, time);
    }
}
