package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evo.hydro.calculation.utils.CommaFormatter;
import tnt.evo.hydro.calculation.utils.PressureFormatter;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
/*
 * HYDRO-78 Расчёт максимально допустимых значений давлений (несущая).
 */
public class LuMaxAllowablePAlg extends BaseAlgorithm {
    private final ConcurrentHashMap<String, Map<Pair<Float, Float>, Float>> lastRulesByTagName = new ConcurrentHashMap<>();
    MtProps props;
    PressureFormatter pressureFormatter;

    public LuMaxAllowablePAlg(Evo evo, MtProps mtProps, PressureFormatter pressureFormatter) {
        super(evo);
        this.props = mtProps;
        this.pressureFormatter = pressureFormatter;
    }

    @Override
    protected void calc() {
        HashSet<String> mtNames = getMtNames(props.getScope());
        log.info("Обработаем Линейные Участки в Магистральных Трубопроводах {}", mtNames);
        mtNames.forEach(this::processAllNestedAt);
    }

    public void processAllNestedAt(String parentObjectName) {
        if (evo.objectExists(parentObjectName)) {
            List<String> nestedObjectNameList = evo.getObjectChildren(parentObjectName);
            nestedObjectNameList.forEach(tag -> {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    processLu(tag);
                }
            });
        }
    }

    private void processLu(String luName) {
        try {
            Tag tagManualLimit = evo.findTag(luName + LuParameters.LuStructure.LU_PRESSMANUALLIMIT);
            Tag tagCarrierDef = evo.findTag(luName + LuParameters.LuStructure.LU_CARRIERDEF);
            Tag tagPmaxDef = evo.findTag(luName + LuParameters.LuStructure.LU_PMAXDEFAULT);
            Tag tagKm = evo.findTag(luName + LuParameters.LuStructure.LU_KM);

            knownSubscriptions.add(evo.tagSubscribe(l -> calcMaxAllowablePAlgCB(l,
                            tagManualLimit,
                            tagCarrierDef, tagKm, tagPmaxDef),
                    true, Set.of(tagManualLimit, tagPmaxDef, tagKm)
            ));
        } catch (Exception e) {
            try {
                if (evo.findTag(luName + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    log.error("Не удалось оформить подписку на объект: {}, {}", luName + LuParameters.LuStructure.LU_PRESSMANUALLIMIT, e.getMessage());
                }
            } catch (Exception ignored) {

            }
        }
    }

    private void calcMaxAllowablePAlgCB(List<TagValue> tagValuesIgnored, Tag tagManualLimit, Tag tagCarrier, Tag tagKm, Tag pMaxDef) {
        try {
            var initialDataTagValue = evo.tagGet(pMaxDef);
            var overrideRulesTagValue = evo.tagGet(tagManualLimit);
            Map<Pair<Float, Float>, Float> currentRules = getRulesByIntervals(overrideRulesTagValue);
            List<Float> dataToWrite = getNewDef(initialDataTagValue, evo.tagGet(tagKm), currentRules);
            updateLastValueAndInvalid(tagCarrier.getTagName());
            setValueAndInvalid(tagCarrier.getTagName(), dataToWrite, initialDataTagValue.getInvalid());
            if (lastRulesByTagName.containsKey(tagManualLimit.getTagName())) {
                String userName = overrideRulesTagValue.getUser();
                String luName = tagManualLimit.getObjectName();
                var lastRules = lastRulesByTagName.get(tagManualLimit.getTagName());
                AtomicInteger alarmSeqId = new AtomicInteger();
                var alarmTime = getWallclock();
                currentRules.entrySet().forEach(e -> {
                    var kmKey = e.getKey();
                    if (!lastRules.containsKey(kmKey) //новое правило
                            || !lastRules.get(kmKey).equals(e.getValue()) //измененное правило
                    ) {
                        setAlarm(luName + LuParameters.LuStructure.LU_ALMCARRIERONUSER,
                                getParseableAlarmMessageForLu(luName,
                                        String.format("Пользователь %s изменил несущую на величину %s на участке %s км – %s км",
                                        userName,
                                                pressureFormatter.format(e.getValue()),
                                                CommaFormatter.format2digits(kmKey.getLeft()),
                                                CommaFormatter.format2digits(kmKey.getRight()))),
                                "Изменение ограничения несущей", true, "AC2", alarmSeqId.getAndIncrement(), alarmTime);
                    }
                });

                lastRules.keySet().forEach(kmKey -> {
                    if (!currentRules.containsKey(kmKey)) { //отмененное правило
                        setAlarm(luName + LuParameters.LuStructure.LU_ALMCARRIERONUSER,
                                getParseableAlarmMessageForLu(luName,
                                        String.format("Пользователь %s удалил ограничение несущей на участке %s км – %s км",
                                        userName,
                                                CommaFormatter.format2digits(kmKey.getLeft()),
                                                CommaFormatter.format2digits(kmKey.getRight()))),
                                "Изменение ограничения несущей", true, "AC2", alarmSeqId.getAndIncrement(), alarmTime);
                    }
                });
            }
            lastRulesByTagName.put(tagManualLimit.getTagName(),  currentRules);
        } catch (Exception e) {
            log.error("Ошибка проверки свойств {} и {} для объекта {}",
                    tagCarrier.getTagName(),
                    tagManualLimit.getTagName(),
                    e.getMessage()
            );
        }
    }

    private static List<Float> getNewDef(TagValue carrierDefTv, TagValue kmTv, Map<Pair<Float, Float>, Float> rulesByIntervals)
            throws Exception {

        List<Float> carrDef = carrierDefTv.getValue();

        if (carrDef == null || carrDef.isEmpty()) {
            throw new Exception(LuParameters.LuStructure.LU_PMAXDEFAULT + " не задано, либо ещё не подгрузилось");
        }
        if (rulesByIntervals.isEmpty()) {
            return carrDef;
        }

        List<Float> km = kmTv.getValue();
        if (km == null || km.isEmpty()) {
            throw new Exception(LuParameters.LuStructure.LU_KM + " не задано, либо ещё не подгрузилось");
        }
        if (km.size() != carrDef.size()) {
            throw new Exception(LuParameters.LuStructure.LU_KM + " и "+ LuParameters.LuStructure.LU_PMAXDEFAULT + " разной длины");
        }

        return applyCorrections(carrDef, km, rulesByIntervals);
    }

    @NotNull
    private static List<Float> applyCorrections(List<Float> defaultLimits, List<Float> km,  Map<Pair<Float, Float>, Float> rulesByIntervals) {
        List<Float> newCarrDef = new ArrayList<>(defaultLimits);
        rulesByIntervals.entrySet().forEach(e -> {
            try {
                Float fromKm = e.getKey().getLeft();
                Float toKm = e.getKey().getRight();
                Float limit = e.getValue();
                var fromIndex = getBorderIndex(km, fromKm).get(0);
                var toIndexInInterval = getBorderIndex(km, toKm);
                var toIndex = toIndexInInterval.get(toIndexInInterval.size() - 1);
                for(var i = fromIndex; i <= toIndex; i++) {
                    if (limit < newCarrDef.get(i)) {
                        newCarrDef.set(i, limit);
                    }
                }
            } catch (Exception ex) {
                throw new RuntimeException("Проблемное правило '" + e + "' : "+ ex.getMessage());
            }
        });

        return newCarrDef;
    }

    @NotNull
    private static Map<Pair<Float, Float>, Float> getRulesByIntervals(TagValue manualLimitsTv) {
        List<String> manualLimits = manualLimitsTv.getValue();
        if (manualLimits == null || manualLimitsTv.getInvalid() || manualLimits.isEmpty()) {
            return Map.of();
        }
        Map<Pair<Float,Float>, Float> rulesByIntervals = new LinkedHashMap<>();
        manualLimits.forEach(s -> {
                    try {
                        var triple = s.split(",");
                        if (triple.length == 3) {
                            Float fromKm = Float.valueOf(triple[0]);
                            Float toKm = Float.valueOf(triple[1]);
                            Float limit = Float.valueOf(triple[2]);
                            rulesByIntervals.put(Pair.of(fromKm, toKm), limit);
                        }
                    } catch (Exception e) {
                        throw new RuntimeException("Проблемное правило '" + s + "' : " + e.getMessage());
                    }
                });
        return rulesByIntervals;
    }
}
