package tnt.evo.hydro.calculation.alg;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.KipParameters;
import tnt.evo.hydro.calculation.structure.LuParameters.LuStructure;
import tnt.evo.hydro.calculation.structure.UrParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

@Slf4j
public class LuUnifiedAlg extends BaseAlgorithm {
    public LuUnifiedAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initCallBackFn(tv -> updateNested(tv, LuStructure.LU_UNIFIED_PRESSDELTARANGEMAX,
                        KIP_TYPE, KipParameters.KipStructure.KIP_PRESSDELTARANGEMAX),
                List.of(LU_TYPE),
                List.of(LuStructure.LU_UNIFIED_PRESSDELTARANGEMAX),
                List.of(KIP_TYPE),
                List.of(KipParameters.KipStructure.KIP_PRESSDELTARANGEMAX),
                false
        );

        initCallBackFn(tv -> updateNested(tv, LuStructure.LU_UNIFIED_PRESSDELTARANGEMIN,
                        KIP_TYPE, KipParameters.KipStructure.KIP_PRESSDELTARANGEMIN),
                List.of(LU_TYPE),
                List.of(LuStructure.LU_UNIFIED_PRESSDELTARANGEMIN),
                List.of(KIP_TYPE),
                List.of(KipParameters.KipStructure.KIP_PRESSDELTARANGEMIN),
                false
        );


        initCallBackFn(tv -> updateNested(tv, LuStructure.LU_UNIFIED_QVMOMDELTARANGEMAX,
                        UR_TYPE, UrParameters.UrStructure.UR_QVMOMDELTARANGEMAX),
                List.of(LU_TYPE),
                List.of(LuStructure.LU_UNIFIED_QVMOMDELTARANGEMAX),
                List.of(UR_TYPE),
                List.of(UrParameters.UrStructure.UR_QVMOMDELTARANGEMAX),
                false
        );

        initCallBackFn(tv -> updateNested(tv, LuStructure.LU_UNIFIED_QVMOMDELTARANGEMIN,
                        UR_TYPE, UrParameters.UrStructure.UR_QVMOMDELTARANGEMIN),
                List.of(LU_TYPE),
                List.of(LuStructure.LU_UNIFIED_QVMOMDELTARANGEMIN),
                List.of(UR_TYPE),
                List.of(UrParameters.UrStructure.UR_QVMOMDELTARANGEMIN),
                false
        );

        initCallBackFn(tv -> updateNested(tv, LuStructure.LU_UNIFIED_PRESSDELTASCHEDULERANGEMAX,
                        KIP_TYPE, KipParameters.KipStructure.KIP_PRESSDELTASCHEDULERANGEMAX),
                List.of(LU_TYPE),
                List.of(LuStructure.LU_UNIFIED_PRESSDELTASCHEDULERANGEMAX),
                List.of(KIP_TYPE),
                List.of(KipParameters.KipStructure.KIP_PRESSDELTASCHEDULERANGEMAX),
                false
        );

        initCallBackFn(tv -> updateNested(tv, LuStructure.LU_UNIFIED_PRESSDELTASCHEDULERANGEMIN,
                        KIP_TYPE, KipParameters.KipStructure.KIP_PRESSDELTASCHEDULERANGEMIN),
                List.of(LU_TYPE),
                List.of(LuStructure.LU_UNIFIED_PRESSDELTASCHEDULERANGEMIN),
                List.of(KIP_TYPE),
                List.of(KipParameters.KipStructure.KIP_PRESSDELTASCHEDULERANGEMIN),
                false
        );

    }

    private void updateNested(List<TagValue> tagValues, String paramFrom, String typeTo, String paramTo) {
        getUniqueObjects(tagValues).forEach(luName -> {
            var newValue = getFiniteValueOrNull(luName + paramFrom);
            if (newValue != null) {
                AtomicInteger updated = new AtomicInteger();
                evo.getObjectChildren(luName).forEach(childName -> {
                    try {
                        var tag = evo.findTag(childName + paramTo);
                        if (tag.getObjectTypeName().equals(typeTo)) {
                            if (setValue(tag.getTagName(), newValue)) {
                                updated.getAndIncrement();
                            }
                        }
                    } catch (TagNotFoundException ignoreAndSkip) {

                    } catch (Exception e) {
                        log.error("Проблема при применении {} для вложенного {}: {}", luName + paramFrom, childName, e.getMessage());
                    }
                });
                log.info("Применили {}={}, обновлено {} объектов", luName + paramFrom, newValue, updated.get());
            }
        });
    }
}
