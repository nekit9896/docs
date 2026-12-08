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
 * HYDRO-369 Снятие признака автоматической постановки на контроль.
 */
public class LuAutoControlOffAlg extends BaseAlgorithm {
    MtProps props;

    public LuAutoControlOffAlg(Evo evo, MtProps mtProps) {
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
            Tag tagSetAutoControlOff = evo.findTag(luName + LuParameters.LuStructure.LU_SETAUTOCONTROLOFF);

            knownSubscriptions.add(evo.tagSubscribe(l -> calcAutoControlOffCB(l,
                            tagSetAutoControlOff,
                            luName + LuParameters.LuStructure.LU_AUTOCONTROLON,
                            luName + LuParameters.LuStructure.LU_SETAUTOCONTROLOFF,
                            luName + LuParameters.LuStructure.LU_CONTROLAUTOTIMELEFT),
                    true, Set.of(tagSetAutoControlOff)));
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

    private void calcAutoControlOffCB(List<TagValue> tagValuesIgnored,
                                      Tag tagSetAutoControlOff,
                                      String tagNameAutoControlOn,
                                      String tagNameSetAutoControlOff,
                                      String tagNameControlAutoTimeLeft) {

        try {
            boolean setAutoControlOff = evo.tagGet(tagSetAutoControlOff).getValue();

            if (setAutoControlOff) {
                evo.tagSet(tagNameAutoControlOn, false, false);
                evo.tagSet(tagNameSetAutoControlOff, false, false);
                evo.tagSet(tagNameControlAutoTimeLeft, -1, false);
            }
        } catch (Exception e) {
            log.error("Не смогли снять автоматический контроль включен: {}, {}, {} ",
                    tagNameAutoControlOn,
                    tagNameControlAutoTimeLeft,
                    e.getMessage());
        }
    }
}
