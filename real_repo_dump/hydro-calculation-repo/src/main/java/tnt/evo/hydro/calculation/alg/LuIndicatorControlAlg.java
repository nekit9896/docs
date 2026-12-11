package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.KipParameters;
import tnt.evo.hydro.calculation.structure.LuParameters.LuStructure;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@Slf4j
/*
 * HYDRO-91 Расчёт индикатора контроля и отклонений.
 */
public class LuIndicatorControlAlg extends BaseAlgorithm {
    MtProps props;

    public LuIndicatorControlAlg(Evo evo, MtProps mtProps) {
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
            nestedObjectNameList.forEach(n -> {
                if (evo.findTag(n + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    processLu(n);
                } else {
                    log.debug("{} не принадлежит типу объектов: {} ", n, LU_TYPE);
                }
            });
        }
    }

    private void processLu(String luName) {

        Tag tagControlAutoTimeLeft;
        Tag tagControl;
        Tag tagAlmPressDev;

        tagControlAutoTimeLeft = evo.findTag(luName + LuStructure.LU_CONTROLAUTOTIMELEFT);
        if (!tagControlAutoTimeLeft.getObjectTypeName().equals(LU_TYPE)) {
            log.error("Не нашли Тег при обработке ЛУ {}", luName + LuStructure.LU_CONTROLAUTOTIMELEFT);
            return;
        }

        tagControl = evo.findTag(luName + LuStructure.LU_CONTROL);
        if (!tagControl.getObjectTypeName().equals(LU_TYPE)) {
            log.error("Не нашли Тег при обработке ЛУ {}", luName + LuStructure.LU_CONTROL);
            return;
        }

        tagAlmPressDev = evo.findTag(luName + LuStructure.LU_ALMDEVPRESS);
        if (!tagAlmPressDev.getObjectTypeName().equals(LU_TYPE)) {
            log.error("Не нашли Тег при обработке ЛУ {}", luName + LuStructure.LU_ALMDEVPRESS);
            return;
        }

        List<Tag> tags = new ArrayList<>();
        tags.add(tagControlAutoTimeLeft);
        tags.add(tagControl);
        tags.add(tagAlmPressDev);

        evo.getObjectChildren(luName).forEach(tag -> {
            try {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(KIP_TYPE)) {
                    tags.add(evo.findTag(tag + KipParameters.KipStructure.KIP_ALMDEVRANGEMIN));
                    tags.add(evo.findTag(tag + KipParameters.KipStructure.KIP_ALMDEVRANGEMAX));
                }
            } catch (TagNotFoundException e) {
                log.warn("Не найден тег для отслеживания IndicatorControl: {}", e.getMessage());
            }
        });

        try {
            knownSubscriptions.add(evo.tagSubscribe(l -> calcIndicatorControlCB(l,
                            tags,
                            luName + LuStructure.LU_INDICATORCONTROL),
                    true, new HashSet<>(tags), 1000
            ));
        } catch (Exception e) {
            log.error("Не удалось оформить подписку на индикаторы контроля отклонения: {} ", e.getMessage());
        }
    }

    private void calcIndicatorControlCB(List<TagValue> tagValuesIgnored, List<Tag> tags, String tagNameIndicatorControl) {
        try {
            updateLastValueAndInvalid(tagNameIndicatorControl);
            setValue(tagNameIndicatorControl, getState(tags));
        } catch (Exception e) {
            log.error(
                    "Не смогли расчитать индикатора контроля и отклонений: {}, {}",
                    tagNameIndicatorControl,
                    e.getMessage()
            );
        }
    }

    private int getState(List<Tag> tags) {
        int controlAutoTimeLeft = evo.tagGet(tags.get(0)).getValue();
        if (controlAutoTimeLeft > 0) {
            return IndicatorControlState.ControlAutoTimeLeft.getStatus();
        }

        int control = evo.tagGet(tags.get(1)).getValue();
        if (control == 0) {
            return IndicatorControlState.ControlOn.getStatus();
        } else if (control == 2) {
            return IndicatorControlState.TransitionOn.getStatus();
        }

        boolean almPressDev = evo.tagGet(tags.get(2)).getValue();
        if (almPressDev) {
            return IndicatorControlState.RangedKipAlarmed.getStatus();
        }

        for (int i = 3; i < tags.size(); i++) {
            boolean almMinMax = evo.tagGet(tags.get(i)).getValue();
            if (almMinMax) {
                return IndicatorControlState.LonesomeKipAlarmed.getStatus();
            }
        }
        return IndicatorControlState.Norm.getStatus();
    }

    private enum IndicatorControlState {
        TransitionOn(5),
        ControlAutoTimeLeft(4),
        RangedKipAlarmed(3),
        LonesomeKipAlarmed(2),
        Norm(1),
        ControlOn(0);
        private final int status;

        IndicatorControlState(int status) {
            this.status = status;
        }

        public int getStatus() {
            return status;
        }
    }
}
