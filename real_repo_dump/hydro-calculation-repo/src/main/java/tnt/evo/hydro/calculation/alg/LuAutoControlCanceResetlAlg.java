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
 * HYDRO-190 Отмена и отложение автоматической постановки на контроль
 */
public class LuAutoControlCanceResetlAlg extends BaseAlgorithm {
    MtProps props;

    public LuAutoControlCanceResetlAlg(Evo evo, MtProps mtProps) {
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
            Tag tagSetAutoControlCancel = evo.findTag(luName + LuParameters.LuStructure.LU_SETAUTOCONTROLCANCEL);
            Tag tagSetAutoControlReset = evo.findTag(luName + LuParameters.LuStructure.LU_SETAUTOCONTROLRESET);

            knownSubscriptions.add(evo.tagSubscribe(l -> calcControlAutoTimeLeftCB(l,
                            tagSetAutoControlCancel,
                            tagSetAutoControlReset,
                            evo.findTag(luName + LuParameters.LuStructure.LU_CONTROLAUTOTIMEOUT),
                            luName + LuParameters.LuStructure.LU_CONTROLAUTOTIMELEFT,
                            luName + LuParameters.LuStructure.LU_SETAUTOCONTROLCANCEL,
                            luName + LuParameters.LuStructure.LU_SETAUTOCONTROLRESET),
                    true, Set.of(tagSetAutoControlCancel, tagSetAutoControlReset)));
        } catch (Exception e) {
            try {
                if (evo.findTag(luName + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    log.error("Не удалось оформить подписку на объект {}, {}, {}, {}",
                            luName,
                            LuParameters.LuStructure.LU_SETAUTOCONTROLCANCEL,
                            LuParameters.LuStructure.LU_SETAUTOCONTROLRESET,
                            e.getMessage());
                }
            } catch (Exception ignored) {

            }
        }
    }

    private void calcControlAutoTimeLeftCB(List<TagValue> tagValuesIgnored,
                                           Tag tagSetAutoControlCancel,
                                           Tag tagSetAutoControlReset,
                                           Tag tagControlAutoTimeOut,
                                           String tagNameControlAutoTimeLeft,
                                           String tagNameSetAutoControlCancel,
                                           String tagNameSetAutoControlReset) {

        try {
            var setAutoControlCancel = getBooleanValueOrNull(evo.tagGet(tagSetAutoControlCancel));

            if (setAutoControlCancel != null && setAutoControlCancel) {
                evo.tagSet(tagNameControlAutoTimeLeft, -2, false);
                evo.tagSet(tagNameSetAutoControlCancel, false, false);
            }

            var setAutoControlReset = getBooleanValueOrNull(evo.tagGet(tagSetAutoControlReset));

            if (setAutoControlReset != null && setAutoControlReset) {
                evo.tagSet(tagNameControlAutoTimeLeft, evo.tagGet(tagControlAutoTimeOut).getValue(), false);
                evo.tagSet(tagNameSetAutoControlReset, false, false);
            }
        } catch (Exception e) {
            log.error("Не смогли установить автопостановку на контроль: {}, {}", tagNameControlAutoTimeLeft, e.getMessage());
        }
    }
}
