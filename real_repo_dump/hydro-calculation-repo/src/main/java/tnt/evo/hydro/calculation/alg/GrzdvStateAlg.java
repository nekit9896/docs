package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
/*
 * HYDRO-145 Расчёт состояния группы задвижек
 */
public class GrzdvStateAlg extends BaseAlgorithm {
    private static final String GRZDV_PART = ".Part";
    private static final String GRZDV_TYPEGR = ".Type";
    private static final String GRZDV_STATUS = ".Status";
    MtProps props;

    public GrzdvStateAlg(Evo evo, MtProps mtProps) {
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
        boolean exists = evo.objectExists(parentObjectName);
        if (exists) {
            List<String> nestedObjectNameList = evo.getObjectChildren(parentObjectName);
            log.info("Внутри {} содержатся {}", parentObjectName, nestedObjectNameList);
            nestedObjectNameList.forEach(tag -> {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    processLu(tag);
                } else {
                    log.debug("{} не принадлежит типу объектов {}", tag, LU_TYPE);
                }
            });
        }
    }

    private void processLu(String luName) {
        List<String> nestedNameList = evo.getObjectChildren(luName);

        nestedNameList.forEach(tagGrZdv -> {
            try {

                if (evo.findTag(tagGrZdv + ANY_ROOT).getObjectTypeName().equals(GRZDV_TYPE)) {
                    Tag tagGrZdvType = evo.findTag(tagGrZdv + GRZDV_TYPEGR);
                    Tag tagGrZdvPart = evo.findTag(tagGrZdv + GRZDV_PART);

                    List<String> grPart = evo.tagGet(tagGrZdvPart).getValue();
                    Set<Tag> partsTag = new HashSet<>();
                    grPart.forEach(part -> {
                        Tag tag = evo.findTag(part + ANY_ROOT);
                        if (tag.getObjectTypeName().equals(ZDV_TYPE) || tag.getObjectTypeName().equals(GRZDV_TYPE)) {
                            partsTag.add(evo.findTag(part + GRZDV_STATUS));
                        }
                    });
                    if (partsTag.size() > 0) {
                        Set<Tag> tags = new HashSet<>(partsTag);
                        tags.add(tagGrZdvType);
                        knownSubscriptions.add(evo.tagSubscribe(l -> calcGrzdvStateCB(l,
                                        partsTag,
                                        tagGrZdvType,
                                        tagGrZdv + GRZDV_STATUS),
                                true,
                                tags,
                                1000));
                    } else
                        log.error("Не определен состав группы: {}", tagGrZdv);
                }
            } catch (Exception e) {
                try {
                    var tagRoot = evo.findTag(tagGrZdv + ANY_ROOT);
                    if (tagRoot.getObjectTypeName().equals(GRZDV_PART)) {
                        log.error("Не удалось оформить подписку на объект {}: {}", tagGrZdv, e.getMessage());
                    }
                } catch (Exception muted) {

                }
            }
        });
    }

    private void calcGrzdvStateCB(List<TagValue> tagValuesIgnored,
                                  Set<Tag> tags,
                                  Tag tagGrZdvType,
                                  String tagNameGrzdvState) {

        try {
            int type = evo.tagGet(tagGrZdvType).getValue();
            int stateOpenCount = 0;
            int stateCloseCount = 0;
            int stateGrzdv = -1;
            for (Tag tag : tags) {
                int state = evo.tagGet(tag).getValue();
                if (state == 3)
                    stateCloseCount++;
                else
                    stateOpenCount++;
            }
            switch (type) {
                case 1 -> { // параллельно
                    if (stateOpenCount > 0)
                        stateGrzdv = 1;
                    else
                        stateGrzdv = 3;
                }
                case 2 -> { // последовательно
                    if (stateCloseCount == 0)
                        stateGrzdv = 1;
                    else
                        stateGrzdv = 3;
                }
            }
            setValue(tagNameGrzdvState, stateGrzdv);
        } catch (Exception e) {
            log.error("Не смогли посчитать статус группы задвижек: {}, {}", tagNameGrzdvState, e.getMessage());
        }
    }
}
