package tnt.evo.hydro.calculation.alg;

import java.util.*;
import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.*;
import lombok.extern.slf4j.Slf4j;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;

@Slf4j
/*
 * HYDRO-349 Контроль отклонения давления от предельного давления ЦСПА
 * HYDRO-368 Контроль достоверности значений, получаемых с сервера СДКУ
 */
public class KipAlarmsAlg extends BaseAlgorithm {

    public KipAlarmsAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::calcKip,
                List.of(KIP_TYPE), List.of(KIP_PRESS, KIP_PRESSLIMITMAXCSPA, KIP_DISABLED),
                List.of(KIP_TYPE), List.of(KIP_ALMLIMITHICSPA, KIP_ALMFAILOFF)
        );
    }

    private void calcKip(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(obj -> {
            try {
                //KIP_ALMFAILOFF не зависит от DISABLED
                //KIP_ALMLIMITHICSPA считаем только если все данные валидны и датчик активен. Иначе ставим false
                var pressure  = getFiniteValueOrNullIgnoreTagNotFound(obj + KIP_PRESS);
                if (pressure == null) {
                    setValue(obj + KIP_ALMFAILOFF, true);
                } else {
                    setValue(obj + KIP_ALMFAILOFF, false);
                }

                var disabledValue = getBooleanValueOrNull(obj + KIP_DISABLED);
                if (disabledValue == null || !disabledValue) {
                    // если датчик включен
                    var threshold = getFiniteValueOrNullIgnoreTagNotFound(obj + KIP_PRESSLIMITMAXCSPA);
                    if (pressure != null && threshold != null) {
                        setValue(obj + KIP_ALMLIMITHICSPA, Float.compare(pressure, threshold) >=0);
                    } else {
                        //если нет данных для достоверного расчёта
                        setValue(obj + KIP_ALMLIMITHICSPA, false);
                    }
                } else {
                    //если датчик выключен
                    setValue(obj + KIP_ALMLIMITHICSPA, false);
                }
            } catch (Exception e) {
                log.error("Не удалось посчитать алармы для {}", obj, e);
            }
        });
    }
}
