package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.UrParameters.UrStructure;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;

import java.util.List;

@Slf4j
/*
 * HYDRO-229 Расчёт отклонений расхода
 */
public class UrQVmomDeltaAlg extends BaseAlgorithm {

    public UrQVmomDeltaAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::calcUrEvents,
                List.of(UR_TYPE),
                List.of(UrStructure.UR_QVMOM, UrStructure.UR_QVMOMSTATION, UrStructure.UR_MANUAL, UrStructure.UR_QVMOMMANUAL),
                List.of(UR_TYPE),
                List.of(UrStructure.UR_QVMOMDELTA)
        );
    }

    private void calcUrEvents(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(urName -> {
            try {
                TagValue tagValueQvmomToUse = getTagValue(
                        urName + UrStructure.UR_QVMOM,
                        urName + UrStructure.UR_QVMOMMANUAL,
                        urName + UrStructure.UR_MANUAL);

                setValue(urName + UrStructure.UR_ALMQVMOMINVALID, tagValueQvmomToUse.getInvalid());

                var stationTagValue = getFiniteValueOrNull(urName + UrStructure.UR_QVMOMSTATION);
                if (stationTagValue == null) {
                    setValueAndInvalid(urName + UrStructure.UR_QVMOMDELTA, Float.NaN, true);
                } else {
                    float qvmom = tagValueQvmomToUse.getValue();
                    float qvmomStation = stationTagValue.floatValue();
                    setValueAndInvalid(urName + UrStructure.UR_QVMOMDELTA, qvmom - qvmomStation, tagValueQvmomToUse.getInvalid());
                }
            } catch (Exception e) {
                log.error("Не смогли расчитать отклонений расхода для {}, {} ", urName, e.getMessage());
            }
        });
    }
}
