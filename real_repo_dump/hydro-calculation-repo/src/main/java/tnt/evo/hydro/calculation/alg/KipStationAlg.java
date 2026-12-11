package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.KipParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.*;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.LU_TIMEINTSETSTATION;

@Slf4j
/*
 * HYDRO-159 Обновление значения стационарного давления
 * HYDRO-160 Контроль стационарности значений датчиков давления
 *
 * Установка стационарности допускает ожидание, обработку "срезами" данных по таймеру и т.д.
 * Снятие стационарности не допускает пренебрежения даже единичным фактом выхода за кордиор колебаний
 **/
public class KipStationAlg extends BaseAlgorithm {
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
   // private ConcurrentHashMap<String, Long> dataLastTimeStatMode = new ConcurrentHashMap<>();
   private ConcurrentHashMap<String, TagValue> luIntervals = new ConcurrentHashMap<>();


    public KipStationAlg(Evo evo) {
        super(evo);
        knownExecutors.add(scheduledExecutorService);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::updateLuIntervals,
                List.of(LU_TYPE), List.of(LU_TIMEINTSETSTATION),
                List.of(), List.of());

        initCallBackFn(this::processKipPress,
                List.of(KIP_TYPE),
                List.of(KIP_PRESS),
                List.of(KIP_TYPE),
                List.of(KIP_STATION, KIP_PRESSSTATIONARYMODE));

        initCallBackFn(this::processKipSettings,
                List.of(KIP_TYPE), List.of(KIP_DEVMINSTATION, KIP_DEVMAXSTATION),
                List.of(KIP_TYPE), List.of(KIP_STATION, KIP_PRESSSTATIONARYMODE));

        scheduledExecutorService.scheduleWithFixedDelay(this::calcIfStationTrue,
                1000,
                2000,
                TimeUnit.MILLISECONDS);
    }

    private void updateLuIntervals(List<TagValue> tagValues) {
        // Сохраняем инфу + по факту обновления переесчитать стационары датчиков внутри ЛУ, если сменилась инвалидность
        getUniqueObjects(tagValues).forEach(luName -> {
            TagValue intervalTagValue = evo.tagGet(luName + LU_TIMEINTSETSTATION);
            luIntervals.put(luName, intervalTagValue);
            getKipFromLu(luName).forEach(kip -> {
                try {
                    calsKipNoStation(evo.tagGet(kip + KIP_PRESS));
                } catch (Exception e) {
                    log.error("Не удалось сразу применить настройки из ЛУ {} для {}", luName, kip, e);
                }
            });
        });
    }

    private void processKipPress(List<TagValue> pressTagValues) {
        // нужно  не пропустить ни единого выскакивания за коридор, поэтому срез раз в секунду не подходит.
        // будем смотреть каждый чих в подписке
        pressTagValues.forEach(tv -> calsKipNoStation(tv));
    }

    private void processKipSettings(List<TagValue> tagValues) {
        // настройки меняются редко. Прогоним разово пересчёт
        getUniqueObjects(tagValues).forEach(kip -> {
            try {
                calsKipNoStation(evo.tagGet(kip + KIP_PRESS));
            } catch (Exception e) {
                log.error("Не удалось сразу применить настройки для {}", kip, e);
            }
        });
    }

    private void calsKipNoStation(TagValue pressTagValue) {
        var tagNameKip = pressTagValue.getTag().getObjectName();
        try {
            // Давление текущее
            var press = getFiniteValueOrNull(pressTagValue);

            // Стационар-кандидат
            var pressStationaryMode = getFiniteValueOrNull(tagNameKip + KIP_PRESSSTATIONARYMODE);

            // Границы стационара (положительные отклонения относительно стационар-кандидата)
            var devMinStation = getFiniteValueOrNull(tagNameKip + KIP_DEVMINSTATION);
            var devMaxStation = getFiniteValueOrNull(tagNameKip + KIP_DEVMAXSTATION);

            // Задан ли интервал выжидания стационара для всего ЛУ
            var intervalIsInvalid = isLuIntervalIsInvalid(tagNameKip);

            // нет валидных настроек вывода в стационар - ставим НЕВАЛИДНЫЙ нестационар, киляем стационар-кандидата
            if (devMinStation == null || devMaxStation == null || intervalIsInvalid) {
                setValueAndInvalid(tagNameKip + KIP_STATION, false, true);
                setValueAndInvalid(tagNameKip + KIP_PRESSSTATIONARYMODE, Float.NaN, true);
                return;
            }

            // прилетело невалидное значение - ставим НЕВАЛИДНЫЙ нестационар, киляем стационар-кандидата
            if (press == null) {
                setValueAndInvalid(tagNameKip + KIP_STATION, false, true);
                setValueAndInvalid(tagNameKip + KIP_PRESSSTATIONARYMODE, Float.NaN, true);
                return;
            }

            // Тут имеем все верные настройки + валидное давление
            if (pressStationaryMode == null  // первая инициация стационар-кандидата после невалидности, не смотрим коридоры.
                    || press > (pressStationaryMode + devMaxStation) // выскочили вверх
                    || press < (pressStationaryMode - devMinStation) // выскочили вниз
            ) {
                // Ставим ВАЛИДНЫЙ Нестационар + регаем стационар-кандидата
                setValue(tagNameKip + KIP_STATION, false);
                setValue(tagNameKip + KIP_PRESSSTATIONARYMODE, press);
            }

        } catch (Exception e) {
            log.error("Не смогли расчитать нестационар: {}, {}",
                    tagNameKip, e.getMessage());
        }
    }

    private boolean isLuIntervalIsInvalid(String tagNameKip) {
        var intervalIsInvalid = false;
        var luName = evo.getObjectParent(tagNameKip);
        if (luName != null) {
            var storedInterval = luIntervals.get(evo.getObjectParent(tagNameKip));
            if (storedInterval != null) {
                intervalIsInvalid = storedInterval.getInvalid();
            }
        }
        return intervalIsInvalid;
    }


    private void calcIfStationTrue() {
        luIntervals.forEach((luName, intervalTagValue) -> {
           var intervalSecs = getIntegerValueOrNull(intervalTagValue);
           if (intervalSecs != null && intervalSecs > 0) {
               var intervalMillis = intervalSecs * 1000;
               getKipFromLu(luName).forEach(kipName -> {
                   try {
                       // интересуют только валидные значения текущие и стационар-кандидата
                       // если стационар невалиден, значит алгоритм "отключен" или не было нормальных данных
                       // если уже стационарен, то пропускаем вычисления
                       var isStation = getBooleanValueOrNull(kipName + KIP_STATION);
                       if (isStation == null || isStation) {
                           return;
                       }
                       var pressStationaryTagValue = evo.tagGet(kipName + KIP_PRESSSTATIONARYMODE);
                       if (pressStationaryTagValue == null) {
                           return;
                       }
                       var registeredTime = pressStationaryTagValue.getTimestamp().getTime();
                       long curTime = getWallclock().toEpochMilli();
                       // За время выжидания стационар-кандидат не сменился.
                       // Значит ставим датчику KIP_STATION=true; KIP_PRESSSTATIONARYMODE не обновляем ни по времени ни по значению
                       //     Выбивать в статус KIP_STATION=false будет другой кусок алгоритма
                       if ((curTime - registeredTime) > intervalMillis) {
                           setValue(kipName + KIP_STATION, true);
                       }
                   } catch (TagNotFoundException ignored) {
                   }
               });
           }
        });
    }


}
