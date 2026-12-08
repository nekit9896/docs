package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.*;

@Slf4j
/*
 * HYDRO-184 Установка таймера обратного отсчёта для отмены автоматической постановки на контроль
 * HYDRO-234 Порядок запуска алгоритмов при постановке на автоматический контроль
 */
public class LuAutoControlTimeLeftAlg extends BaseAlgorithm {
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, Integer> luData = new ConcurrentHashMap<>();



    public LuAutoControlTimeLeftAlg(Evo evo) {
        super(evo);
        knownExecutors.add(scheduledExecutorService);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::collectLuNames,
                List.of(LU_TYPE), List.of(LU_CONTROL), // Любой параметр, который будет чем-то инициирован даже на свежем стенде
                List.of(), List.of());

        scheduledExecutorService.scheduleWithFixedDelay(this::tryToTriggerAutocontrolCountdown,
                2000,
                1000,
                TimeUnit.MILLISECONDS);

        scheduledExecutorService.scheduleWithFixedDelay(this::tickAutocontrolCountdown,
                2000,
                1000,
                TimeUnit.MILLISECONDS);
    }

    private void tickAutocontrolCountdown() {
        luData.keySet().forEach( luName -> {
            try {
                var timeleftTagValue = evo.tagGet(luName + LU_CONTROLAUTOTIMELEFT);
                var timeleft = getIntegerValueOrNull(timeleftTagValue);
                if (timeleft != null && timeleft > 0) {
                    var isStationary = getBooleanValueOrNull(luName + LU_STATION);
                    if (isStationary == null || !isStationary) {
                        // ЛУ  стал нестационарным, отменяем отсчёт
                        setValue(luName + LU_CONTROLAUTOTIMELEFT, -1);
                        return;
                    }
                    var isAutoEnabled = getBooleanValueOrNull(luName + LU_AUTOCONTROLON);
                    if (isAutoEnabled == null || !isAutoEnabled) {
                        // Автопостановку отключили
                        setValue(luName + LU_CONTROLAUTOTIMELEFT, -1);
                        return;
                    }
                    var timespentMillis = getWallclock().toEpochMilli() - timeleftTagValue.getTimestamp().getTime();
                    var timespentSecs = (int) (timespentMillis / 1000);
                    if (timespentSecs > 0) { // если время вообще сдвинулось
                        var timeleftRecheck = getIntegerValueOrNull(luName + LU_CONTROLAUTOTIMELEFT);
                        if (Objects.equals(timeleftRecheck, timeleft)) { // могла успеть записаться отмена счётчика
                            setValue(luName + LU_CONTROLAUTOTIMELEFT, Math.max(0, timeleft - timespentSecs));
                        }
                    }
                }
            } catch (TagNotFoundException ignored) {
            } catch (Exception e) {
                log.error("Проблема в цикле обратного отсчёта для {}", luName, e);
            }
        });
    }

    private void tryToTriggerAutocontrolCountdown() {
        luData.keySet().forEach( luName -> {
            checkAndInitCountdown(luName);
        });
    }

    private void collectLuNames(List<TagValue> tv) {
        getUniqueObjects(tv).forEach(luName -> luData.computeIfAbsent(luName, k -> 0));
    }

    private void checkAndInitCountdown(String luName) {
        try {
            if (!needToStartCountdown(luName)) return;
            var countdownStartFrom = getIntegerValueOrNull(luName + LU_CONTROLAUTOTIMEOUT);
            if (countdownStartFrom != null && countdownStartFrom >= 0) {
                //метка времени свойства [LU].State.Station задаётся равной текущему времени сервера
                var currentStationMode = getBooleanValueOrNull(luName + LU_STATION);
                evo.tagSet(luName + LU_STATION, currentStationMode);
                evo.tagSet(luName + LU_CONTROLAUTOTIMELEFT, countdownStartFrom);
            }
        } catch (Exception e) {
            log.error("Не смогли установить таймер обратного отсчета: {}, {}", luName + LU_CONTROLAUTOTIMEOUT, e.getMessage());
        }
    }

    private boolean needToStartCountdown(String luName) {
        var stationTagValue = evo.tagGet(luName + LU_STATION);
        var station = getBooleanValueOrNull(stationTagValue);
        // не пытаемся взводить таймер автопостановки на контроль при любом условии из списка:
        if (station != null && !station) {
            // нет стационарности - нет будет и контроля
            return false;
        }
        var stationEstablishedTime = stationTagValue.getTimestamp().getTime();

        var controlTagValue = evo.tagGet(luName + LU_CONTROL);
        var control = getIntegerValueOrNull(controlTagValue);
        if (control != null && control == 1) {
            // уже и так на контроле
            return false;
        }
        var waitIntervalSecs = getIntegerValueOrNull(luName + LU_TIMEINTSETSTATION);

        var autoControlOnTagValue = evo.tagGet(luName + LU_AUTOCONTROLON);
        var autoControlOn = getBooleanValueOrNull(autoControlOnTagValue);
        if (autoControlOn == null || !autoControlOn) {
            // Буквально не нужна автопостановка на контроль
            return false;
        } else {
            if (waitIntervalSecs != null && waitIntervalSecs > 0) {
                // Если настройку поменяли в последнюю очередь, то ждём от этого события тоже.
                // Дополнительный случай
                // Нестационарно -> Поставили галку автоконтроля -> Стационарно => взводим счётчик
                // Стационарно   -> Поставили галку автоконтроля                => взводим счётчик после ожидания
                var autoControlOnTime = autoControlOnTagValue.getTimestamp().getTime();
                if (stationEstablishedTime < autoControlOnTime) { // раз мы тут, то уже стационарно (проверка выше по коду)
                    // ожидаем
                    var thresholdMillis = waitIntervalSecs * 1000;
                    var waitTillMillis = autoControlOnTime + thresholdMillis;
                    if (waitTillMillis > getWallclock().toEpochMilli()) {
                        return false;
                    }
                }
            }
        }

        var controlAutoTimeLeftTagValue = evo.tagGet(luName + LU_CONTROLAUTOTIMELEFT);
        var controlAutoTimeLeft = getIntegerValueOrNull(controlAutoTimeLeftTagValue);
        if (controlAutoTimeLeft != null) {
            var timerIsRunning = controlAutoTimeLeft >=  0;  // -1 => false; -2 => false
            var autoOnCanceled = controlAutoTimeLeft == -2;  // -1 => false; -2 => true
            if (timerIsRunning) {
                // если таймер уже запущен, то нет смысла запускать ещё раз
                // если явно попрошено временно не взводить таймер (ждём события повторной записи station = false), когда -2 сменится на -1
                return false;
            }
            if (autoOnCanceled) {
                // теперь autoOnCanceled тут надо допроверять. Если стационарность не переинициировалась ранее, то не ждём вечность,
                // а ждём максимум [LU].State.TimeIntSetStation от события перевода в режим Перехода
                if (waitIntervalSecs != null && waitIntervalSecs > 0) {
                    var tagMillis = controlAutoTimeLeftTagValue.getTimestamp().getTime();
                    var thresholdMillis = waitIntervalSecs * 1000;
                    var waitTillMillis = tagMillis + thresholdMillis;
                    if (waitTillMillis > getWallclock().toEpochMilli()) {
                        return false;
                    }
                }

            }
        }
        if (control != null && control == 2) { // контроль перехода не оставляем навсегда. Отсчёт тоже не сразу стартовать.
            if (waitIntervalSecs != null && waitIntervalSecs > 0) {
                var tagMillis = controlTagValue.getTimestamp().getTime();
                var thresholdMillis = waitIntervalSecs * 1000;
                var waitTillMillis = tagMillis + thresholdMillis;
                if (waitTillMillis > getWallclock().toEpochMilli()) {
                    return false;
                }
            }
        }
        return true;
    }

}
