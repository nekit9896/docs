package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.KipParameters;
import tnt.evo.hydro.calculation.structure.LuParameters;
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
 * HYDRO-151 Снятие ТУ с контроля
 */
public class LuControlUnsetAlg extends BaseAlgorithm {
    MtProps props;
    private static final String LU_CONTROL = LuParameters.LuStructure.LU_CONTROL;
    private static final String LU_SETCONTROLOFF = LuParameters.LuStructure.LU_SETCONTROLOFF;
    private static final String LU_GRAVITYSEGSREG = LuParameters.LuStructure.LU_GRAVITYSEGSREG;
    private static final String SGLU_CONTROLON = SgluParameters.SgluStructure.SGLU_CONTROLON;
    private static final String KIP_PRESSSTATION = KipParameters.KipStructure.KIP_PRESSSTATION;

    public LuControlUnsetAlg(Evo evo, MtProps mtProps) {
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
        try {
            Tag tagSetControlOff = evo.findTag(luName + LU_SETCONTROLOFF);
            knownSubscriptions.add(evo.tagSubscribe(l -> calcUnsetControlCB(l,
                            tagSetControlOff,
                            evo.findTag(luName + LU_CONTROL),
                            luName),
                    false, Set.of(tagSetControlOff)));
        } catch (Exception e) {
            try {
                var tagRoot = evo.findTag(luName + ANY_ROOT);
                if (tagRoot.getObjectTypeName().equals(LU_TYPE)) {
                    log.error("Не удалось оформить подписку на объект {}: {}", luName, e.getMessage());
                }
            } catch (Exception ignored) {

            }
        }
    }

    private void calcUnsetControlCB(List<TagValue> tagValuesIgnored,
                                    Tag tagSetControlOff,
                                    Tag tagControl,
                                    String luName) {
        try {
            var offValue =  evo.tagGet(tagSetControlOff);
            var setControlOff = getBooleanValueOrNull(offValue);

            if (setControlOff != null && setControlOff) {
                log.info("Пришла команда {}={} от пользователя {}", tagSetControlOff.getTagName(), setControlOff, offValue.getUser());
                var lastControl = getIntegerValueOrNull(evo.tagGet(tagControl));
                if (lastControl != null && lastControl != 0) {
                    {
                        // зачистка данных по зарегистрированным самотёкам
                        var gravitySegsRegisteredTagName = luName + LuParameters.LuStructure.LU_GRAVITYSEGSREG;
                        updateLastValueAndInvalid(gravitySegsRegisteredTagName);
                        setValueAndInvalid(gravitySegsRegisteredTagName, List.of(), true);
                    }
                    List<String> tagList = evo.getObjectChildren(luName);
                    tagList.forEach(tagName -> {
                        try {
                            Tag tag = evo.findTag(tagName + ANY_ROOT);
                            if (tag.getObjectTypeName().equals(KIP_TYPE)) {
                                TagValue tagValuePressStation = evo.tagGet(tagName + KIP_PRESSSTATION);
                                float pressStation = tagValuePressStation.getValue();
                                evo.tagSet(tagName + KIP_PRESSSTATION,
                                        pressStation,
                                        true);
                            } else if (tag.getObjectTypeName().equals(SGLU_TYPE)) {
                                evo.tagSet(tagName + SGLU_CONTROLON,
                                        0,
                                        false);
                            }
                        } catch (TagNotFoundException ignored) {
                        }
                    });
                    evo.tagSet(luName + LU_CONTROL, 0);
                    evo.tagSet(luName + LuParameters.LuStructure.LU_CONTROLAUTOTIMELEFT, -1);
                }
                log.debug("Устанавливаем {}={}", luName + LU_SETCONTROLOFF, false);
                tagSetWithFutureCheck(luName + LU_SETCONTROLOFF, false, offValue);
            }
        } catch (Exception e) {
            log.error("Ошибка сброса параметров при снятии с контроля: {}, {}, {}, {}, {}",
                    luName,
                    LU_GRAVITYSEGSREG,
                    KIP_PRESSSTATION,
                    SGLU_CONTROLON,
                    e.getMessage());
        }
    }
}
