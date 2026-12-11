package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.KipParameters;
import tnt.evo.hydro.calculation.structure.SgluParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
/*
 * HYDRO-174 Контроль выхода давления за границы коридора
 */
public class KipAlmDevRangeMaxMinAlg extends BaseAlgorithm {
    KipParameters.KipStructure kipStructure;
    private final Map<String, String> kipToLastAlarm = new ConcurrentHashMap<>();
    private final Map<String, String> kipToSglu = new ConcurrentHashMap<>();

    public KipAlmDevRangeMaxMinAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initSubscribeSGLU();
        initSubscribeKip();
    }

    private void initSubscribeSGLU() {
        initCallBackFn(this::updateStructurKipInSg,
                List.of(SGLU_TYPE),
                List.of(SgluParameters.SgluStructure.SGLU_PARTKIP),
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST
        );
    }

    private void initSubscribeKip() {
        initCallBackFn(this::calcAlmDevRangeMaxMinCB,
                List.of(KIP_TYPE, SGLU_TYPE),
                List.of(SgluParameters.SgluStructure.SGLU_CONTROLON,
                        kipStructure.KIP_DISABLE,
                        kipStructure.KIP_PRESS,
                        kipStructure.KIP_PRESSRANGEMIN,
                        kipStructure.KIP_PRESSRANGEMAX),
                List.of(KIP_TYPE),
                List.of()
        );
    }

    private void updateStructurKipInSg(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(sgLuName -> {
            List<String> partKipList = getValue(sgLuName + SgluParameters.SgluStructure.SGLU_PARTKIP, List.class);
            Set<String> newKipListInSglu = new HashSet<>();
            Set<String> prevKipList = kipToSglu.entrySet().stream()
                    .filter( e -> e.getValue().equals(sgLuName))
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toSet());

            Integer sgluControlOn = getIntegerValueOrNull(sgLuName + SgluParameters.SgluStructure.SGLU_CONTROLON);
            boolean luAlarmsNeeded = isAlarmsNeededForLu(evo.getObjectParent(sgLuName));
            for (String tagKip : partKipList) {
                if (!evo.objectExists(tagKip))
                    continue;
                if (evo.findTag(tagKip + ANY_ROOT).getObjectTypeName().equals(KIP_TYPE)) {
                    newKipListInSglu.add(tagKip);
                    setAlmDevRangeMinMaxKip(tagKip,  sgluControlOn == null ? 0 : sgluControlOn, luAlarmsNeeded);
                }
            }

            if (prevKipList != null) {
                for (String tagKipPev : prevKipList) {
                    if (!newKipListInSglu.contains(tagKipPev)) {
                        var doubleCheckSglu = kipToSglu.get(tagKipPev);
                        if (doubleCheckSglu != null && doubleCheckSglu.equals(sgLuName)) {
                            kipToSglu.remove(tagKipPev);
                            setAlmDevRangeMinMaxKip(tagKipPev, 0, luAlarmsNeeded);
                        }
                    }
                }
            }
            newKipListInSglu.forEach(kip -> kipToSglu.put(kip, sgLuName));
        });
    }

    private void calcAlmDevRangeMaxMinCB(List<TagValue> tagValues) {
       getUniqueObjects(tagValues).forEach(kipOrSgluName -> {
            String sgLuName = kipToSglu.get(kipOrSgluName);
            if (sgLuName == null)
                return;
            Integer controlOn = getIntegerValueOrNull(sgLuName + SgluParameters.SgluStructure.SGLU_CONTROLON);
            boolean luAlarmsNeeded = isAlarmsNeededForLu(evo.getObjectParent(sgLuName));
            setAlmDevRangeMinMaxKip(kipOrSgluName, controlOn == null ? 0 : controlOn, luAlarmsNeeded);
        });
    }

    private void setAlmDevRangeMinMaxKip(String kipName, int segmentControlOn, boolean luAlarmsNeeded) {
        try {
            Boolean kipIsDisabled = getBooleanValueOrNull(kipName + kipStructure.KIP_DISABLE);
            Float pressure = getFiniteValueOrNull(kipName + kipStructure.KIP_PRESS);

            boolean maxLimitAlarm = false;
            boolean minLimitAlarm = false;
            if ( (kipIsDisabled != null && kipIsDisabled) || segmentControlOn == 0 || pressure == null || !luAlarmsNeeded) {
            } else {
                maxLimitAlarm = getMaxLimitAlarm(pressure, kipName);
                minLimitAlarm = getMinLimitAlarm(pressure, kipName);
            }
            setValue(kipName + kipStructure.KIP_ALMDEVRANGEMAX, maxLimitAlarm);
            setValue(kipName + kipStructure.KIP_ALMDEVRANGEMIN, minLimitAlarm);
        } catch (Exception e) {
            log.error("Не смогли расчитать выход давления за границы коридора : {}, {}, {}",
                    kipName + kipStructure.KIP_ALMDEVRANGEMAX,
                    kipName + kipStructure.KIP_ALMDEVRANGEMIN,
                    e.getMessage(), e);
        }
    }

    private boolean getMaxLimitAlarm(float press, String kipName) {
        TagValue pressRangeMaxTagValue = evo.tagGet(kipName + kipStructure.KIP_PRESSRANGEMAX);
        boolean pressRangeMaxInvalid = pressRangeMaxTagValue.getInvalid();
        float pressRangeMaxValue = pressRangeMaxTagValue.getValue();
        if (pressRangeMaxInvalid) {
           return false;
        } else {
            if (press > pressRangeMaxValue) {
                return true;
            } else {
                return false;
            }
        }
    }

    private boolean getMinLimitAlarm(float press, String kipName) {
        TagValue pressRangeMinTagValue = evo.tagGet(kipName + kipStructure.KIP_PRESSRANGEMIN);
        boolean pressRangeMinInvalid = pressRangeMinTagValue.getInvalid();
        float pressRangeMinValue = pressRangeMinTagValue.getValue();
        if (pressRangeMinInvalid) {
            return false;
        } else {
            if (press < pressRangeMinValue) {
                return true;
            } else {
                return false;
            }
        }
    }
}
