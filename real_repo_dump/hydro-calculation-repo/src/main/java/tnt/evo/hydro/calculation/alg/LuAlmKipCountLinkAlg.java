package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
/*
 * HYDRO-94 Контроль уменьшения количества датчиков на связи меньше допустимого
 */
public class LuAlmKipCountLinkAlg extends BaseAlgorithm {
    MtProps props;

    public LuAlmKipCountLinkAlg(Evo evo, MtProps mtProps) {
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
                    log.debug("{} не принадлежит типу объектов {} ", tag, LU_TYPE);
                }
            });
        }
    }

    private void processLu(String luName) {
        try {
            Tag tagCounterKip = evo.findTag(luName + LuParameters.LuStructure.LU_COUNTERKIP);
            Tag tagLimitKip = evo.findTag(luName + LuParameters.LuStructure.LU_LIMITKIP);
            knownSubscriptions.add(evo.tagSubscribe(l -> calcAlmKipCountLinkCB(l,
                            tagCounterKip,
                            tagLimitKip),
                    true, Set.of(tagCounterKip, tagLimitKip)));
        }
        catch (Exception e){
            try {
                var tagRoot = evo.findTag(luName + ANY_ROOT);
                if (tagRoot.getObjectTypeName().equals(LU_TYPE)) {
                    log.error("Не удалось оформить подписку на объект {}: {}, {}, {}",
                            luName,
                            LuParameters.LuStructure.LU_COUNTERKIP,
                            LuParameters.LuStructure.LU_LIMITKIP,
                            e.getMessage());
                }
            } catch (Exception ignored) {

            }
        }
    }

    private void calcAlmKipCountLinkCB(List<TagValue> tagValuesIgnored, Tag tagCounterKip,Tag tagLimitKip) {
        var objectName = tagCounterKip.getObjectName();
        try {
            setValue(objectName + LuParameters.LuStructure.LU_ALMKIPCOUNTLINK,
                    calcAlmKipCountLinkState(evo.tagGet(tagCounterKip).getValue(), evo.tagGet(tagLimitKip).getValue()));
        } catch (Exception e) {
            log.error("Не смогли посчитать контроль потери связи со всеми датчиками {}: {}", objectName, e.getMessage());
        }
    }

    private Boolean calcAlmKipCountLinkState(Integer counterKip, Integer limitKip) {
        return counterKip <= limitKip;
    }
}
