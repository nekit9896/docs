package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static tnt.evo.hydro.calculation.structure.SgluParameters.SgluStructure.SGLU_ACTIVITY;

@Slf4j
/*
 * HYDRO-146 Определение активности сегмента
 */
public class SgluPartGrzdvActivityAlg extends BaseAlgorithm {
    private static final String SGLU_PARTGRZDV = ".PartGRZDV";
    private static final String GRZDV_STATUS = ".Status";
    private static final String GRZDV_ACTIVITY = ".Activity";
    MtProps props;

    public SgluPartGrzdvActivityAlg(Evo evo, MtProps mtProps) {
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
                    log.debug("{} не принадлежит типу объектов {}",
                            tag,
                            LU_TYPE);
                }
            });
        }
    }

    private void processLu(String luName) {
        List<String> nestedNameList = evo.getObjectChildren(luName);

        nestedNameList.forEach(sgluName -> {
            try {
                if (evo.findTag(sgluName + ANY_ROOT).getObjectTypeName().equals(SGLU_TYPE)) {
                    try {
                        List<String> partGrzdv = evo.tagGet(sgluName + SGLU_PARTGRZDV).getValue();
                        if (!partGrzdv.isEmpty()) {
                            Set<Tag> tagZdvs = new HashSet<>();
                            partGrzdv.forEach(tagGrZdv -> {
                                if (evo.objectExists(tagGrZdv)) {
                                    if (evo.findTag(tagGrZdv + ANY_ROOT).getObjectTypeName().equals(GRZDV_TYPE)) {
                                        tagZdvs.add(evo.findTag(tagGrZdv + GRZDV_STATUS));
                                        knownSubscriptions.add(evo.tagSubscribe(l -> calcSgluPartGrzdvActivityCB(l,
                                                        tagZdvs,
                                                        sgluName + SGLU_ACTIVITY),
                                                true,
                                                tagZdvs, 1000));
                                    }
                                }
                            });
                        } else {
                            evo.tagSet(sgluName + SGLU_ACTIVITY, true, false);
                        }

                    } catch (Exception e) {
                        log.error("Не удалось оформить подписку на определение активности сегмента: {}, {} ",
                                sgluName + SGLU_PARTGRZDV,
                                e.getMessage());
                    }
                }
            } catch (TagNotFoundException ignored) {

            }
        });
    }

    private void calcSgluPartGrzdvActivityCB(List<TagValue> tagValuesIgnored,
                                             Set<Tag> tagZdvs,
                                             String tagRezultActivity) {

        try {

            boolean activity = false;
            for (Tag tagZdv : tagZdvs) {
                int state = evo.tagGet(tagZdv).getValue();
                if (state == 3) {
                    //закрытые не интересуют
                } else {
                    activity = true;
                    break;
                }
            }
            setValue(tagRezultActivity, activity);
        } catch (Exception e) {
            log.error("Не смогли вычислить активность сегмента {}: {}",
                    tagRezultActivity,
                    e.getMessage());
        }
    }
}
