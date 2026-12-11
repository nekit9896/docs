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
 * HYDRO-92 Расчёт индикатора связи
 */
public class LuIndicatorLinkAlg extends BaseAlgorithm {
    MtProps props;

    public LuIndicatorLinkAlg(Evo evo, MtProps mtProps) {
        super(evo);
        this.props = mtProps;
    }

    @Override
    protected void calc() {
        HashSet<String> mtNames = getMtNames(props.getScope());
        log.info("Обработаем Линейные Участки в Магистральных Трубопроводах {}", mtNames);
        mtNames.forEach(tagName -> processAllNestedAt(tagName));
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
            Tag tagAlmKipAllLink = evo.findTag(luName + LuParameters.LuStructure.LU_ALMKIPALLLINK);
            Tag tagAlmKipCountLink = evo.findTag(luName + LuParameters.LuStructure.LU_ALMKIPCOUNTLINK);
            knownSubscriptions.add(evo.tagSubscribe(l -> calcIndicatorLinkCB(l,
                            tagAlmKipAllLink,
                            tagAlmKipCountLink),
                    true, Set.of(tagAlmKipAllLink, tagAlmKipCountLink)));
        }
        catch (Exception e){
            try {
                if (evo.findTag(luName + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    log.error("Не удалось оформить подписку на объект {}, {}, {}, {}",
                            luName,
                            LuParameters.LuStructure.LU_ALMKIPALLLINK,
                            LuParameters.LuStructure.LU_ALMKIPCOUNTLINK,
                            e.getMessage());
                }
            } catch (Exception ignored) {

            }
        }
    }

    private void calcIndicatorLinkCB(List<TagValue> tagValuesIgnored, Tag tagAlmKipAllLink, Tag tagAlmKipCountLink) {
        String objectName = tagAlmKipAllLink.getObjectName();
        try {
            setValue(objectName + LuParameters.LuStructure.LU_INDICATORLINK,
                    calcIndicatorLinkState(evo.tagGet(tagAlmKipAllLink).getValue(), evo.tagGet(tagAlmKipCountLink).getValue()));
        } catch (Exception e){
            log.error("Не смогли посчитать контроль потери связи со всеми датчиками {}: {}", objectName, e.getMessage());
        }
    }

    private int calcIndicatorLinkState(boolean almKipAllLink, boolean almKipCountLink) {

        if (almKipAllLink)
            return IndicatorLinkState.AlmKipAllLink.getStatus();
        if (almKipCountLink)
            return IndicatorLinkState.AlmKipCountLink.getStatus();

        return IndicatorLinkState.Norm.getStatus();
    }

    private enum IndicatorLinkState {
        AlmKipAllLink(2),
        AlmKipCountLink(1),
        Norm(0);
        private final int status;

        IndicatorLinkState(int status) {
            this.status = status;
        }

        public int getStatus() {
            return status;
        }
    }
}
