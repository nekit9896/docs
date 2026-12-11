package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.LU_HEIGHT;

@Slf4j
/*
 * HYDRO-77 Расчёт максимальной допустимых значений напоров (несущая)
 */
public class LuCarrierHeadDefAlg extends BaseAlgorithm {
    MtProps props;

    public LuCarrierHeadDefAlg(Evo evo, MtProps mtProps) {
        super(evo);
        this.props = mtProps;
    }

    @Override
    protected void calc() {
        HashSet<String> mtNames = getMtNames(props.getScope());
        log.info("Обработаем Линейные Участки в Магистральных Трубопроводах {}", mtNames);
        mtNames.forEach(this::processAllNestedAt);
    }

    public void processAllNestedAt(String parentObjectName){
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
        try {
            Tag tagCarrierDef = evo.findTag(luName + LuParameters.LuStructure.LU_CARRIERDEF);
            Tag tagDensDef = evo.findTag(luName + LuParameters.LuStructure.LU_DENSDEF);
            Tag tagLuHeight = evo.findTag(luName + LU_HEIGHT);
            String tagNameCarrierHeadDef = luName + LuParameters.LuStructure.LU_CARRIERHEADDEF;

            knownSubscriptions.add(evo.tagSubscribe(l -> calcCarrierHeadDefCB(l,
                            tagLuHeight,
                            tagCarrierDef,
                            tagDensDef,
                            tagNameCarrierHeadDef),
                    true, Set.of(tagLuHeight, tagCarrierDef, tagDensDef)));
        }
        catch (Exception e){
            try {
                Tag tagRoot = evo.findTag(luName + ANY_ROOT);
                if (tagRoot.getObjectTypeName().equals(LU_TYPE)) {
                    log.error("Не удалось оформить подписку на объект: {}, {}, {}, {}",
                            luName,
                            LuParameters.LuStructure.LU_CARRIERDEF,
                            LuParameters.LuStructure.LU_DENSDEF,
                            e.getMessage());
                }
            } catch (Exception ignored) {

            }
        }
    }

    private void calcCarrierHeadDefCB(List<TagValue> tagValuesIgnored,
                                      Tag tagLuHeight,
                                      Tag tagCarrierDef,
                                      Tag tagDensDef,
                                      String tagNameCarrierHeadDef
                                      ) {
        try {
            List<Float> heightList = evo.tagGet(tagLuHeight).getValue();
            if (heightList == null || heightList.isEmpty()) {
                throw new Exception(tagLuHeight.getTagName() + " не задано");
            }
            List<Float> carrDefList = evo.tagGet(tagCarrierDef).getValue();
            if (carrDefList == null || carrDefList.isEmpty()) {
                throw new Exception(tagCarrierDef.getTagName() + " не задано");
            }
            if (carrDefList.size() != heightList.size()) {
                throw new Exception(String.format("Не совпадают длины массивов %s и %s: %d против %d",
                        LuParameters.LuStructure.LU_CARRIERDEF, LU_HEIGHT, carrDefList.size(), heightList.size()));
            }

            float ro = evo.tagGet(tagDensDef).getValue();
            List<Float> carrierHeadDefList = new ArrayList<>();
            for (int i = 0; i < carrDefList.size(); i++) {
                carrierHeadDefList.add(calculateHead(carrDefList.get(i), ro, heightList.get(i)));
            }
            setValue(tagNameCarrierHeadDef, carrierHeadDefList);

        } catch (Exception e) {
            log.error("Ошибка проверки свойств {} и {} для объекта {}",
                    tagCarrierDef.getObjectTypeName(),
                    tagDensDef.getObjectName(),
                    e.getMessage()
            );
        }
    }
}
