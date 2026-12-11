package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.*;
import static tnt.evo.hydro.calculation.structure.PltmParameters.PltmStructure.*;
import static tnt.evo.hydro.calculation.structure.UrParameters.UrStructure.*;

/**
 * EVOSCADA-21706 Связь ручного отключения датчиков и отключения через ВТОР (OutOfService)
 */
@Slf4j
public class DisableAndRemontStatusAlg extends BaseAlgorithm {
    public DisableAndRemontStatusAlg(Evo evo) {
        super(evo);
    }
    private Map<String, Integer> lastOOS = new ConcurrentHashMap<>();

    @Override
    protected void calc() {
        initCallBackFn(this::calcByKipOOS,
                List.of(KIP_TYPE),
                List.of(KIP_REMONTSTATUS),
                List.of(), List.of());

        initCallBackFn(this::calcByUrOOS,
                List.of(UR_TYPE),
                List.of(UR_REMONTSTATUS),
                List.of(), List.of());

        initCallBackFn(this::calcByPltmOOS,
                List.of(PLTM_TYPE),
                List.of(PLTM_REMONTSTATUS),
                List.of(), List.of());

        initCallBackFn(this::calcByKipCommandOff,
                List.of(KIP_TYPE), List.of(KIP_TU_SETOFF),
                List.of(KIP_TYPE), List.of(KIP_DISABLE));

        initCallBackFn(this::calcByUrCommandOff,
                List.of(UR_TYPE), List.of(UR_TU_SETOFF),
                List.of(UR_TYPE), List.of(UR_DISABLE));

        initCallBackFn(this::calcByPltmCommandOff,
                List.of(PLTM_TYPE), List.of(PLTM_TU_SETOFF),
                List.of(PLTM_TYPE), List.of(PLTM_DISABLE));

        initCallBackFn(this::calcByKipCommandOn,
                List.of(KIP_TYPE), List.of(KIP_TU_SETON),
                List.of(KIP_TYPE), List.of(KIP_DISABLE));

        initCallBackFn(this::calcByUrCommandOn,
                List.of(UR_TYPE), List.of(UR_TU_SETON),
                List.of(UR_TYPE), List.of(UR_DISABLE));

        initCallBackFn(this::calcByPltmCommandOn,
                List.of(PLTM_TYPE), List.of(PLTM_TU_SETON),
                List.of(PLTM_TYPE), List.of(PLTM_DISABLE));
    }

    private void calcByKipCommandOn(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(obj -> {
            processOnCommand(obj, KIP_TU_SETON, KIP_DISABLE, KIP_REMONTSTATUS);
        });
    }

    private void calcByUrCommandOn(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(obj -> {
            processOnCommand(obj, UR_TU_SETON, UR_DISABLE, UR_REMONTSTATUS);
        });
    }

    private void calcByPltmCommandOn(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(obj -> {
            processOnCommand(obj, PLTM_TU_SETON, PLTM_DISABLE, PLTM_REMONTSTATUS);
        });
    }

    private void calcByKipCommandOff(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(obj -> {
            processOffCommand(obj, KIP_TU_SETOFF, KIP_DISABLE);
        });
    }

    private void calcByUrCommandOff(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(obj -> {
            processOffCommand(obj, UR_TU_SETOFF, UR_DISABLE);
        });
    }

    private void calcByPltmCommandOff(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(obj -> {
            processOffCommand(obj, PLTM_TU_SETOFF, PLTM_DISABLE);
        });
    }

    private void processOnCommand(String obj, String tuSetOn, String disable, String remontStatus) {
        var commandTag = obj + tuSetOn;
        var commandTagValue = evo.tagGet(commandTag);
        var isActiveCommand = getBooleanValueOrNull(commandTagValue);
        if (isActiveCommand != null && isActiveCommand) {
            tagSetWithFutureCheck(commandTag, false, commandTagValue);
            var remontStatusValue = getIntegerValueOrNull(obj + remontStatus);
            var isOutOfService = remontStatusValue != null && remontStatusValue != 0;
            if (isOutOfService) {
                log.info("Пытались включить датчик {}, но датчик в ремонте", obj);
            } else {
                log.info("Включение датчика {} через ТУ-команду", obj);
                setValue(obj + disable, false);
            }
        }
    }

    private void processOffCommand(String obj, String tuSetoff, String disable) {
        var commandTag = obj + tuSetoff;
        var commandTagValue = evo.tagGet(commandTag);
        var isActiveCommand = getBooleanValueOrNull(commandTagValue);
        if (isActiveCommand != null && isActiveCommand) {
            tagSetWithFutureCheck(commandTag, false, commandTagValue);
            evo.tagSet(commandTag, false);
            log.info("Выключение датчика {} через ТУ-команду", obj);
            setValue(obj + disable, true);
        }
    }

    private void calcByKipOOS(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(kip -> {
            applyOutOfServiceToDisable(kip, KIP_REMONTSTATUS, KIP_DISABLE);
        });
    }

    private void calcByUrOOS(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(ur -> {
            applyOutOfServiceToDisable(ur, UR_REMONTSTATUS, UR_DISABLE);
        });
    }

    private void calcByPltmOOS(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(ur -> {
            applyOutOfServiceToDisable(ur, PLTM_REMONTSTATUS, PLTM_DISABLE);
        });
    }

    private void applyOutOfServiceToDisable(String objName, String remontStatus, String parameterDisable) {
        var remontTagName = objName + remontStatus;
        var newRemontStatusTagValue = evo.tagGet(remontTagName);
        var newRemontStatusValue = getIntegerValueOrNull(newRemontStatusTagValue);

        var lastRemontStatusValue = lastOOS.get(remontTagName);
        if (newRemontStatusValue == null) {
            lastOOS.remove(remontTagName);
        } else {
            lastOOS.put(remontTagName, newRemontStatusValue);
        }

        // Игнорим последовательные одинаковые сигналы от ВТОР
        if (Objects.equals(lastRemontStatusValue, newRemontStatusValue)) {
            return;
        }

        if (newRemontStatusValue != null) {
            var isOutOfService = newRemontStatusValue != 0;
            var currentlyDisabled = getBooleanValueOrNull(objName + parameterDisable);
            if (currentlyDisabled == null) {
                currentlyDisabled = false;
            }
            if (isOutOfService && !currentlyDisabled) {
                log.info("Датчик {} выведен в ремонт, отключаем", objName);
                setValue(objName + parameterDisable, isOutOfService);
            } else if (!isOutOfService && currentlyDisabled) {
                log.info("Датчик {} вернули из ремонта, включаем", objName);
                setValue(objName + parameterDisable, isOutOfService);
            }
        }
    }
}
