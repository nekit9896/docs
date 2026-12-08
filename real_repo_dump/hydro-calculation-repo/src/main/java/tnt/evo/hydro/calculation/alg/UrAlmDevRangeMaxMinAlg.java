package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.SgluParameters.SgluStructure;
import tnt.evo.hydro.calculation.structure.UrParameters.UrStructure;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
/*
 * HYDRO-228 Контроль выхода расхода за границы коридора
 */
public class UrAlmDevRangeMaxMinAlg extends BaseAlgorithm {

    private final MtProps props;

    public UrAlmDevRangeMaxMinAlg(Evo evo, MtProps mtProps) {
        super(evo);
        this.props = mtProps;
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
            log.info("Внутри {} содержатся {}", parentObjectName, nestedObjectNameList);
            nestedObjectNameList.forEach(tag -> {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    processLu(tag);
                } else {
                    log.debug("{} не принадлежит типу объектов {} ", tag, LU_TYPE);
                }
            });
        }
    }

    private void processLu(String luName) {
        List<String> nestedNameList = evo.getObjectChildren(luName);

        nestedNameList.forEach(tagSG -> {
            try {
                if (evo.findTag(tagSG + ANY_ROOT).getObjectTypeName().equals(SGLU_TYPE)) {
                    try {
                        Tag tagControlOn = evo.findTag(tagSG + SgluStructure.SGLU_CONTROLON);

                        var partUrTagValue = evo.tagGet(tagSG + SgluStructure.SGLU_PARTUR);
                        if (partUrTagValue.getInvalid()) {
                            return;
                        }
                        List<String> partUrs = partUrTagValue.getValue();
                        partUrs.forEach(tagUr -> {
                            if (!evo.objectExists(tagUr))
                                return;
                            if (evo.findTag(tagUr + ANY_ROOT).getObjectTypeName().equals(UR_TYPE)) {
                                Tag tagDisable = evo.findTag(tagUr + UrStructure.UR_DISABLE);
                                Tag tagQvmomDelta = evo.findTag(tagUr + UrStructure.UR_QVMOMDELTA);
                                Tag tagQVmomDeltaRangeMax = evo.findTag(tagUr + UrStructure.UR_QVMOMDELTARANGEMAX);
                                Tag tagQVmomDeltaRangeMin = evo.findTag(tagUr + UrStructure.UR_QVMOMDELTARANGEMIN);

                                knownSubscriptions.add(evo.tagSubscribe(l -> calcAlmDevRangeMaxMinCB(l,
                                                tagControlOn,
                                                tagDisable,
                                                tagQvmomDelta,
                                                tagQVmomDeltaRangeMax,
                                                tagQVmomDeltaRangeMin,
                                                tagUr + UrStructure.UR_ALMQVMOMRANGEMAX,
                                                tagUr + UrStructure.UR_ALMQVMOMRANGEMIN
                                        ),
                                        true, Set.of(tagControlOn,
                                                tagDisable,
                                                tagQvmomDelta,
                                                tagQVmomDeltaRangeMax,
                                                tagQVmomDeltaRangeMin),
                                        1000));
                            }
                        });
                    } catch (Exception e) {
                        log.error("Не удалось оформить подписку на датчики расхода сегмента: {}, {}",
                                tagSG + SgluStructure.SGLU_CONTROLON,
                                e.getMessage());
                    }
                }
            } catch (TagNotFoundException ignored) {

            }
        });
    }

    private void calcAlmDevRangeMaxMinCB(List<TagValue> ignored,
                                         Tag tagControlOn,
                                         Tag tagDisable,
                                         Tag tagQvmomDelta,
                                         Tag tagQVmomDeltaRangeMax,
                                         Tag tagQVmomDeltaRangeMin,
                                         String tagNameAlmDevRangeMax,
                                         String tagNameAlmDevRangeMin) {

        try {
            var deltaTagValue = evo.tagGet(tagQvmomDelta);
            if (deltaTagValue.getInvalid()
                    || (boolean) evo.tagGet(tagDisable).getValue()
                    || (int) evo.tagGet(tagControlOn).getValue() == 0 ) {
                setValue(tagNameAlmDevRangeMax, false);
                setValue(tagNameAlmDevRangeMin, false);
                return;
            }

            float qvmomDelta = deltaTagValue.getValue();
            float qvmomDeltaRangeMax = evo.tagGet(tagQVmomDeltaRangeMax).getValue();
            float qvmomDeltaRangeMin = evo.tagGet(tagQVmomDeltaRangeMin).getValue();

            setValue(tagNameAlmDevRangeMax, qvmomDelta > qvmomDeltaRangeMax);
            setValue(tagNameAlmDevRangeMin, qvmomDelta < qvmomDeltaRangeMin);

        } catch (Exception e) {
            log.error("Не смогли расчитать выход расхода за границы коридора {}, {}: {}",
                    tagNameAlmDevRangeMax,
                    tagNameAlmDevRangeMin,
                    e.getMessage());
        }
    }
}
