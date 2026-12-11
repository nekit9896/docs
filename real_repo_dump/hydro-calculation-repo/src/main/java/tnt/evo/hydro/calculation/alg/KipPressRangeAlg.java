package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.List;
import java.util.Set;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.*;

@Slf4j
/*
 * HYDRO-147 Расчёт границ коридора допустимых значений давлений
 */
public class KipPressRangeAlg extends BaseAlgorithm {


    public KipPressRangeAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::calcKipPressRangeCB,
                List.of(KIP_TYPE),
                List.of(KIP_PRESSSTATION, KIP_PRESSDELTARANGEMAX, KIP_PRESSDELTARANGEMIN),
                List.of(KIP_TYPE),
                List.of(KIP_PRESSRANGEMAX, KIP_PRESSRANGEMIN)
        );
    }

    private void calcKipPressRangeCB(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(tagNameKip -> {
            try {
                var pressStation = getFiniteValueOrNull(tagNameKip + KIP_PRESSSTATION);
                var pressDeltaRangeMax = getFiniteValueOrNull(tagNameKip + KIP_PRESSDELTARANGEMAX);
                var pressDeltaRangeMin = getFiniteValueOrNull(tagNameKip + KIP_PRESSDELTARANGEMIN);

                if (pressStation == null || pressDeltaRangeMax == null) {
                    setValueAndInvalid(tagNameKip + KIP_PRESSRANGEMAX, Float.NaN, true);
                } else {
                    setValue(tagNameKip + KIP_PRESSRANGEMAX, pressStation + pressDeltaRangeMax);
                }

                if (pressStation == null || pressDeltaRangeMin == null) {
                    setValueAndInvalid(tagNameKip + KIP_PRESSRANGEMIN, Float.NaN, true);
                } else {
                    setValue(tagNameKip + KIP_PRESSRANGEMIN, pressStation + pressDeltaRangeMin);
                }

            } catch (Exception e) {
                log.error("Не смогли расчитать границ коридора допустимых значений давлений: {}, {}",
                        tagNameKip, e.getMessage());
            }
        });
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
        List<String> nestedNameList = evo.getObjectChildren(luName);

        nestedNameList.forEach(tag -> {
            try {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(KIP_TYPE)) {
                    try {
                        Tag tagPressStation = evo.findTag(tag + KIP_PRESSSTATION);
                        Tag tagPressDeltaRangeMax = evo.findTag(tag + KIP_PRESSDELTARANGEMAX);
                        Tag tagPressDeltaRangeMin = evo.findTag(tag + KIP_PRESSDELTARANGEMIN);

                        knownSubscriptions.add(evo.tagSubscribe(l -> calcKipPressRangeCB(l,
                                        tagPressStation,
                                        tagPressDeltaRangeMax,
                                        tagPressDeltaRangeMin,
                                        tag + KIP_PRESSRANGEMAX,
                                        tag + KIP_PRESSRANGEMIN
                                ),
                                true,
                                Set.of(tagPressStation, tagPressDeltaRangeMax, tagPressDeltaRangeMin),
                                1000
                        ));
                    }
                    catch (Exception e) {
                        log.error("Не удалось оформить подписку на датчики давления: {}, {} ",
                                tag,
                                e.getMessage());
                    }
                }
            } catch (TagNotFoundException ignored){

            }
        });
    }

    private void calcKipPressRangeCB(List<TagValue> tagValuesIgnored,
                                     Tag tagPressStation,
                                     Tag tagPressDeltaRangeMax,
                                     Tag tagPressDeltaRangeMin,
                                     String tagNamePressRangeMax,
                                     String tagNamePressRangeMin) {

        try {
            float pressStation = evo.tagGet(tagPressStation).getValue();
            float pressDeltaRangeMax = evo.tagGet(tagPressDeltaRangeMax).getValue();
            float pressDeltaRangeMin = evo.tagGet(tagPressDeltaRangeMin).getValue();

            setValue(tagNamePressRangeMax, pressStation + pressDeltaRangeMax);
            setValue(tagNamePressRangeMin, pressStation + pressDeltaRangeMin);

        } catch (Exception e) {
            log.error("Не смогли расчитать границ коридора допустимых значений давлений: {}, {}",
                    tagPressStation.getObjectTypeName(), e.getMessage());
        }
    }
}
