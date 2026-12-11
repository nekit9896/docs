package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.SgluParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
/*
 * HYDRO-198 Контроль видимости сегмента
 */
public class SgluVisibleAlg extends BaseAlgorithm {
    private static final String SGLU_PRIORITY = SgluParameters.SgluStructure.SGLU_PRIORITY;
    private static final String SGLU_CONTROLON = SgluParameters.SgluStructure.SGLU_CONTROLON;
    private static final String SGLU_ACTIVITY = SgluParameters.SgluStructure.SGLU_ACTIVITY;
    private static final String SGLU_VISIBLE = SgluParameters.SgluStructure.SGLU_VISIBLE;
    MtProps props;

    public SgluVisibleAlg(Evo evo, MtProps mtProps) {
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
                }
            });
        }
    }

    private void processLu(String luName) {
        List<String> nestedNameList = evo.getObjectChildren(luName);

        nestedNameList.forEach(tagName -> {
            try {
                if (evo.findTag(tagName + ANY_ROOT).getObjectTypeName().equals(SGLU_TYPE)) {
                    try {
                        Tag tagPriority = evo.findTag(tagName + SGLU_PRIORITY);
                        Tag tagControlOn = evo.findTag(tagName + SGLU_CONTROLON);
                        Tag tagActivity = evo.findTag(tagName + SGLU_ACTIVITY);

                        knownSubscriptions.add(evo.tagSubscribe(l -> calcSgluVisibleCB(l,
                                        tagPriority,
                                        tagControlOn,
                                        tagActivity,
                                        tagName + SGLU_VISIBLE),
                                true,
                                Set.of(tagPriority, tagControlOn, tagActivity), 1000));
                    } catch (Exception e) {
                        log.error("Не удалось оформить подписку на определение видимости сегмента: {}, {}, {}, {}, {} ",
                                tagName,
                                SGLU_PRIORITY,
                                SGLU_CONTROLON,
                                SGLU_ACTIVITY,
                                e.getMessage());
                    }
                }
            } catch (TagNotFoundException ignored) {

            }
        });
    }

    private void calcSgluVisibleCB(List<TagValue> tagValuesIgnored,
                                   Tag tagPriority,
                                   Tag tagControlOn,
                                   Tag tagActivity,
                                   String tagNameVisible) {

        try {
            int priority = evo.tagGet(tagPriority).getValue();
            int controlOn = evo.tagGet(tagControlOn).getValue();
            boolean activity = evo.tagGet(tagActivity).getValue();

            boolean visible;
            if (priority == 0) {
                visible = false;
            } else if (controlOn == 0 && activity) {
                visible = true;
            } else if (controlOn == 1 && priority == 1) {
                visible = true;
            } else {
                visible = false;
            }
            setValue(tagNameVisible, visible);
        } catch (Exception e) {
            log.error("Не смогли расчиатть видимости сегмента: {}, {}",
                    tagNameVisible,
                    e.getMessage());
        }
    }
}
