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
 * HYDRO-234 Порядок запуска алгоритмов при постановке на автоматический контроль
 */
public class LuAutoControlOnAlg extends BaseAlgorithm {
    MtProps props;

    public LuAutoControlOnAlg(Evo evo, MtProps mtProps) {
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
                    log.debug("{} не принадлежит типу объектов {} ",
                            tag,
                            LU_TYPE);
                }
            });
        }
    }

    private void processLu(String luName) {
        try {
            Tag tagSetAutoControlOn = evo.findTag(luName + LuParameters.LuStructure.LU_SETAUTOCONTROLON);

            knownSubscriptions.add(evo.tagSubscribe(l -> calcAutoControlOnCB(l,
                            tagSetAutoControlOn,
                            luName + LuParameters.LuStructure.LU_AUTOCONTROLON,
                            luName + LuParameters.LuStructure.LU_SETAUTOCONTROLON),
                    true, Set.of(tagSetAutoControlOn)));
        } catch (Exception e) {
            try {
                if (evo.findTag(luName + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    log.error("Не удалось оформить подписку на объект {}, {}, {} ",
                            luName,
                            LuParameters.LuStructure.LU_SETAUTOCONTROLON,
                            e.getMessage());
                }
            } catch (Exception ignored) {

            }
        }
    }

    private void calcAutoControlOnCB(List<TagValue> tagValuesIgnored,
                                     Tag tagSetAutoControlOn,
                                     String tagNameAutoControlOn,
                                     String tagNameSetAutoControlOn) {

        try {
            boolean setAutoControlOn = evo.tagGet(tagSetAutoControlOn).getValue();

            if (setAutoControlOn) {
                evo.tagSet(tagNameAutoControlOn, true, false);
                evo.tagSet(tagNameSetAutoControlOn, false, false);
            }

        } catch (Exception e) {
            log.error("Не смогли установить автоматический контроль включен: {}, {}", tagNameAutoControlOn, e.getMessage());
        }
    }
}
