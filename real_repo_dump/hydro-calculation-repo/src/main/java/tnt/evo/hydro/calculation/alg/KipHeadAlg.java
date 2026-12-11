package tnt.evo.hydro.calculation.alg;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.KipParameters.KipStructure;
import tnt.evo.hydro.calculation.structure.LuParameters.LuStructure;
import tnt.evo.hydro.calculation.utils.CommaFormatter;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

/**
 * Вычисления Head-свойств из соответствующих им Press-свойств
 */
@Slf4j
public class KipHeadAlg extends BaseAlgorithm {

    public KipHeadAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
            initCallBackFn(this::calcByKipEvents,
                    List.of(KIP_TYPE),
                    List.of(
                            KipStructure.KIP_HEIGHT,
                            KipStructure.KIP_HEIGHTCORRECTION,
                            KipStructure.KIP_MANUAL,
                            KipStructure.KIP_PRESS,
                            KipStructure.KIP_RO
                    ),
                    List.of(KIP_TYPE),
                    List.of(KipStructure.KIP_HEAD));

            initCallBackFn(this::calcScheduleByKipEvents,
                            List.of(KIP_TYPE),
                            List.of(
                                    KipStructure.KIP_HEIGHT,
                                    KipStructure.KIP_HEIGHTCORRECTION,
                                    KipStructure.KIP_MANUAL,
                                    KipStructure.KIP_PRESSSCHEDULE,
                                    KipStructure.KIP_ROSCHEDULE,
                                    KipStructure.KIP_RO
                            ),
                            List.of(KIP_TYPE),
                            List.of(KipStructure.KIP_HEADSCHEDULE));

            initCallBackFn(this::calcLimitByKipEvents,
                            List.of(KIP_TYPE),
                            List.of(
                                    KipStructure.KIP_HEIGHT,
                                    KipStructure.KIP_HEIGHTCORRECTION,
                                    KipStructure.KIP_MANUAL,
                                    KipStructure.KIP_PRESSLIMITMAXCSPA,
                                    KipStructure.KIP_RO
                            ),
                            List.of(KIP_TYPE),
                            List.of(KipStructure.KIP_HEADLIMITMAXCSPA));

            initCallBackFn(this::calcHeadMaxMinAndAlarm,
                    List.of(KIP_TYPE),
                    List.of(KipStructure.KIP_PRESSRANGEMAX,
                            KipStructure.KIP_PRESSRANGEMIN),
                    List.of(KIP_TYPE),
                    List.of(KipStructure.KIP_HEADRANGEMAX,
                            KipStructure.KIP_HEADRANGEMIN)
            );


        initCallBackFn(this::calcHeadStation,
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_PRESSSTATION),
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_HEADSTATION)
        );

        initCallBackFn(this::calcHeadDeltaRange,
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_PRESSDELTARANGEMAX,
                        KipStructure.KIP_PRESSDELTARANGEMIN),
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_HEADDELTARANGEMIN,
                        KipStructure.KIP_HEADDELTARANGEMAX)
        );
        initCallBackFn(this::calcHeadDeltaRangeSchedule,
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_ROSCHEDULE,
                        KipStructure.KIP_RO,
                        KipStructure.KIP_PRESSDELTASCHEDULEMAX,
                        KipStructure.KIP_PRESSDELTASCHEDULEMIN,
                        KipStructure.KIP_PRESSDELTASCHEDULERANGEMAX,
                        KipStructure.KIP_PRESSDELTASCHEDULERANGEMIN
                ),
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_HEADDELTASCHEDULEMIN,
                        KipStructure.KIP_HEADDELTASCHEDULEMAX,
                        KipStructure.KIP_HEADDELTASCHEDULERANGEMIN,
                        KipStructure.KIP_HEADDELTASCHEDULERANGEMAX
                )
        );
    }

    private void calcByKipEvents(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(kip -> {
            Float height = getKipHeight(kip).getValue();
            calcHeadAndWrite(kip + KipStructure.KIP_PRESS,
                    kip + KipStructure.KIP_RO,
                    height,
                    kip + KipStructure.KIP_HEAD);
        });
    }

    private void calcScheduleByKipEvents(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(kip -> {
            try {
                Float height = getKipHeight(kip).getValue();
                Float density = getKipScheduleDensityWithFallback(kip);
                calcHeadAndWrite(kip + KipStructure.KIP_PRESSSCHEDULE,
                        density,
                        height,
                        kip + KipStructure.KIP_HEADSCHEDULE);
            } catch (RuntimeException e) {
                log.error("Не удалось обработать пересчёт планового напора для {}: {}", kip, e.getMessage());
            }
        });
    }

    private Float getKipScheduleDensityWithFallback(String kip) {
        Float density = getFiniteValueOrNull(kip + KipStructure.KIP_ROSCHEDULE);
        if (density == null) {
            density = getFiniteValueOrNull(kip + KipStructure.KIP_RO);
        }
        return density;
    }

    private void calcLimitByKipEvents(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(kip -> {
            Float height = getKipHeight(kip).getValue();
            calcHeadAndWrite(kip + KipStructure.KIP_PRESSLIMITMAXCSPA,
                    kip + KipStructure.KIP_RO,
                    height,
                    kip + KipStructure.KIP_HEADLIMITMAXCSPA);
        });
    }

    private void calcHeadMaxMinAndAlarm(List<TagValue> tagValues) {
        AtomicInteger alarmSequence = new AtomicInteger();
        var alarmTime = getWallclock();
        var sentTextsByLu = new HashMap<String, Set<String>>();
        getUniqueObjects(tagValues).forEach(kip -> {
            Float height = getKipHeight(kip).getValue();
            Float density = getFiniteValueOrNull(kip + KipStructure.KIP_RO);

            var tagMax = kip + KipStructure.KIP_HEADRANGEMAX;
            var tagMin = kip + KipStructure.KIP_HEADRANGEMIN;

            var maxBefore = getFiniteValueOrNull(tagMax);
            var minBefore = getFiniteValueOrNull(tagMin);

            var maxAfter = calcHeadAndWrite(kip + KipStructure.KIP_PRESSRANGEMAX, density, height, tagMax);
            var minAfter = calcHeadAndWrite(kip + KipStructure.KIP_PRESSRANGEMIN, density, height, tagMin);

            if (!Objects.equals(maxBefore, maxAfter)  || !Objects.equals(minBefore, minAfter)) {
                Float kipKm = evo.tagGet(kip + KipStructure.KIP_KM).getValue();
                var luName = evo.getObjectParent(kip);
                var sentTexts = sentTextsByLu.computeIfAbsent(luName, k -> new HashSet<>());
                List<Float> kmMarks = evo.tagGet(luName + LuStructure.LU_KM).getValue();
                List<Float> headLimitsMax = evo.tagGet(luName + LuStructure.LU_CARRIERHEADDEF).getValue();
                List<Float> headLimitsMin = evo.tagGet(luName + LuStructure.LU_HEIGHT).getValue();

                var kmMarkIndexes = getBorderIndex(kmMarks, kipKm);
                var maxAlarmedBefore = checkMaxHeadCriteria(maxBefore, kmMarkIndexes, headLimitsMax);
                var minAlarmedBefore = checkMinHeadCriteria(minBefore, kmMarkIndexes, headLimitsMin);
                var maxAlarmsNow = checkMaxHeadCriteria(maxAfter, kmMarkIndexes, headLimitsMax);
                var minAlarmsNow = checkMinHeadCriteria(minAfter, kmMarkIndexes, headLimitsMin);

                // "Участок" сейчас интервал разметки ЛУ, в котором нашёлся проблемный КИП, а не интервалы между конкретной группой КИПов.
                if (maxAlarmsNow && !maxAlarmedBefore) {
                    sendAlarm(luName, LuStructure.LU_ALMDEVRANGEHEADCARRIER,  "Выход верхней границы коридора напора за несущую", "Коридор выше несущей",
                            kmMarks, kmMarkIndexes, alarmSequence.getAndIncrement(), alarmTime, sentTexts);
                }
                if (minAlarmsNow && !minAlarmedBefore) {
                    sendAlarm(luName, LuStructure.LU_ALMDEVRANGEHEADELEVATION, "Выход нижней границы коридора напора за профиль", "Коридор ниже профиля",
                            kmMarks, kmMarkIndexes, alarmSequence.getAndIncrement(), alarmTime, sentTexts);
                }
            }
        });
    }

    private boolean checkMaxHeadCriteria(Float checkedValue, List<Integer> limitPointers, List<Float> limits) {
        if (checkedValue == null || limits == null || limitPointers == null || limits.isEmpty()) {
            return false;
        }
        for (int i = 0; i < limitPointers.size(); i++) {
            if (checkedValue.compareTo(limits.get(limitPointers.get(i))) > 0) {
                return true;
            }
        }
        return false;
    }
    private boolean checkMinHeadCriteria(Float checkedValue, List<Integer> limitPointers, List<Float> limits) {
        if (checkedValue == null || limits == null || limitPointers == null) {
            return false;
        }
        for (int i = 0; i < limitPointers.size(); i++) {
            if (checkedValue.compareTo(limits.get(limitPointers.get(i))) < 0) {
                return true;
            }
        }
        return false;
    }

    private void sendAlarm(String luName, String alarmParamName, String reason, String titleAudio, List<Float> kmMarks,
                           List<Integer> markPointers, int seqId, Instant time, Set<String> sentTexts) {
        String text = String.format("%s на участке %s км – %s км",
                reason,
                CommaFormatter.format2digits(kmMarks.get(markPointers.get(0))),
                CommaFormatter.format2digits(kmMarks.get(markPointers.get(markPointers.size() - 1)))
        );
        if (!sentTexts.contains(text)) {
            boolean value = true;
            String alertClassName = "AC1";
            setAlarm(luName + alarmParamName,
                    getParseableAlarmMessageForLu(luName, text),
                    titleAudio, value, alertClassName, seqId, time);
            sentTexts.add(text);
        }
    }

    private void calcHeadStation(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(kip -> {
            Float height = getKipHeight(kip).getValue();
            calcHeadAndWrite(kip + KipStructure.KIP_PRESSSTATION,
                    kip + KipStructure.KIP_RO,
                    height,
                    kip + KipStructure.KIP_HEADSTATION);
        });
    }

    private void calcHeadDeltaRange(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(kip -> {
            Float height = 0f;
            Float density = getFiniteValueOrNull(kip + KipStructure.KIP_RO);
            calcHeadAndWrite(kip + KipStructure.KIP_PRESSDELTARANGEMAX, density, height,
                    kip + KipStructure.KIP_HEADDELTARANGEMAX);
            calcHeadAndWrite(kip + KipStructure.KIP_PRESSDELTARANGEMIN, density, height,
                    kip + KipStructure.KIP_HEADDELTARANGEMIN);
        });
    }

    private void calcHeadDeltaRangeSchedule(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(kip -> {
            try {
                Float height = 0f;
                Float density = getKipScheduleDensityWithFallback(kip);
                calcHeadAndWrite(kip + KipStructure.KIP_PRESSDELTASCHEDULEMAX, density, height,
                        kip + KipStructure.KIP_HEADDELTASCHEDULEMAX);
                calcHeadAndWrite(kip + KipStructure.KIP_PRESSDELTASCHEDULEMIN, density, height,
                        kip + KipStructure.KIP_HEADDELTASCHEDULEMIN);
                calcHeadAndWrite(kip + KipStructure.KIP_PRESSDELTASCHEDULERANGEMAX, density, height,
                        kip + KipStructure.KIP_HEADDELTASCHEDULERANGEMAX);
                calcHeadAndWrite(kip + KipStructure.KIP_PRESSDELTASCHEDULERANGEMIN, density, height,
                        kip + KipStructure.KIP_HEADDELTASCHEDULERANGEMIN);
            } catch (Exception e) {
                log.error("calcHeadDeltaRangeSchedule: {}", e.getMessage());
            }

        });
    }

    private void calcHeadAndWrite(String pressureTagName, String densityTagName, Float height, String headResultTagName){
        {
            try {
                Float density = getFiniteValueOrNull(densityTagName);
                calcHeadAndWrite(pressureTagName, density, height, headResultTagName);
            } catch (TagNotFoundException muted) {
                log.debug("Не смогли посчитать напор для {}: {}", headResultTagName, muted.getMessage());
            } catch (Exception e){
                log.error("Не смогли посчитать напор для {}: {}", headResultTagName, e.getMessage());
                try {
                    setValueAndInvalid(headResultTagName, Float.NaN, true);
                } catch (Exception e2) {
                    log.debug("Не удалось записать невалидное значение по ошибке для {}: {}", headResultTagName, e2.getMessage());
                }
            }
        }
    }

    private Float calcHeadAndWrite(String pressureTagName, Float density, Float height, String headResultTagName){
        try {
            Float pressure = getFiniteValueOrNull(pressureTagName);
            Float head = calculateHead(pressure, density, height);
            if (head == null) {
                setValueAndInvalid(headResultTagName, Float.NaN, true);
            } else {
                setValue(headResultTagName, head);
            }
            return head;
        } catch (TagNotFoundException muted) {
            log.debug("Не смогли посчитать напор для {}: {}", headResultTagName, muted.getMessage());
        } catch (Exception e){
            log.error("Не смогли посчитать напор для {}: {}", headResultTagName, e.getMessage());
            setValueAndInvalid(headResultTagName, Float.NaN, true);
        }
        return null;
    }

    private TagValue getKipHeight(String kipName) {
        return getTagValue(kipName + KipStructure.KIP_HEIGHT,
                kipName + KipStructure.KIP_HEIGHTCORRECTION,
                kipName + KipStructure.KIP_MANUAL );
    }
}
