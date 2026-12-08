package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.KipParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.List;

@Slf4j
/*
 * HYDRO-153 Расчёт отклонений
 * HYDRO-293 Расчет отклонений от плановых значений
 */
public class KipHeadDeltaPressAlg extends BaseAlgorithm {

    public KipHeadDeltaPressAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initSubscribeKip();
    }

    private void initSubscribeKip() {
        initCallBackFn(this::calcKipPressDeltaCB,
                List.of(KIP_TYPE),
                List.of(KipParameters.KipStructure.KIP_PRESS,
                        KipParameters.KipStructure.KIP_PRESSSTATION,
                        KipParameters.KipStructure.KIP_PRESSSCHEDULE),
                List.of(KIP_TYPE),
                List.of(
                        KipParameters.KipStructure.KIP_PRESSDELTA,
                        KipParameters.KipStructure.KIP_PRESSSCHEDULEDELTA)
        );

        initCallBackFn(this::calcKipHeadDeltaCB,
                List.of(KIP_TYPE),
                List.of(KipParameters.KipStructure.KIP_HEAD,
                        KipParameters.KipStructure.KIP_HEADSTATION,
                        KipParameters.KipStructure.KIP_HEADSCHEDULE),
                List.of(KIP_TYPE),
                List.of(
                        KipParameters.KipStructure.KIP_HEADDELTA,
                        KipParameters.KipStructure.KIP_HEADSCHEDULEDELTA)
        );
    }

    private void calcKipHeadDeltaCB(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(objName -> {
            try {
                var curValue = getFiniteValueOrNull(objName + KipParameters.KipStructure.KIP_HEAD);
                var station  = getFiniteValueOrNull(objName + KipParameters.KipStructure.KIP_HEADSTATION);
                var schedule = getFiniteValueOrNull(objName + KipParameters.KipStructure.KIP_HEADSCHEDULE);

                if (curValue != null && station != null) {
                    setValue(objName + KipParameters.KipStructure.KIP_HEADDELTA, curValue - station);
                } else {
                    setValueAndInvalid(objName + KipParameters.KipStructure.KIP_HEADDELTA, Float.NaN, true);
                }
                if (curValue != null && schedule != null) {
                    setValue(objName + KipParameters.KipStructure.KIP_HEADSCHEDULEDELTA, curValue - schedule);
                } else {
                    setValueAndInvalid(objName + KipParameters.KipStructure.KIP_HEADSCHEDULEDELTA, Float.NaN, true);
                }
            } catch (TagNotFoundException muted) {
                log.debug("Не смогли расчитать отклонение напора: {}, {}", objName, muted.getMessage());
            } catch (Exception e) {
                log.error("Не смогли расчитать отклонение напора: {}, {}", objName, e.getMessage());
            }
        });
    }

    private void calcKipPressDeltaCB(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(objName -> {
            try {
                var curValue = getFiniteValueOrNull(objName + KipParameters.KipStructure.KIP_PRESS);
                var station  = getFiniteValueOrNull(objName + KipParameters.KipStructure.KIP_PRESSSTATION);
                var schedule = getFiniteValueOrNull(objName + KipParameters.KipStructure.KIP_PRESSSCHEDULE);

                if (curValue != null && station != null) {
                    setValue(objName + KipParameters.KipStructure.KIP_PRESSDELTA, curValue - station);
                } else {
                    setValueAndInvalid(objName + KipParameters.KipStructure.KIP_PRESSDELTA, Float.NaN, true);
                }
                if (curValue != null && schedule != null) {
                    setValue(objName + KipParameters.KipStructure.KIP_PRESSSCHEDULEDELTA, curValue - schedule);
                } else {
                    setValueAndInvalid(objName + KipParameters.KipStructure.KIP_PRESSSCHEDULEDELTA, Float.NaN, true);
                }
            } catch (Exception e) {
                log.error("Не смогли расчитать отклонение давления: {}, {}", objName, e.getMessage());
            }
        });
    }
}
