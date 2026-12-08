package tnt.evo.hydro.calculation.alg;

import com.google.common.util.concurrent.AtomicDouble;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import tnt.evo.hydro.calculation.utils.CommaFormatter;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.*;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.*;

@Slf4j
/*
 * HYDRO-173 Расчёт самотечных участков на ТУ
 */
public class LuGravitySegsAlg extends BaseAlgorithm {
    private static  DecimalFormatSymbols otherSymbols;
    private static  DecimalFormat format;

    static {
        otherSymbols = new DecimalFormatSymbols(Locale.getDefault());
        otherSymbols.setDecimalSeparator('.');
        format = new DecimalFormat("#.#######", otherSymbols);
    }

    private Map<String, LuData> dataForLus = new ConcurrentHashMap<>();
    private Map<String, Map<String, Boolean>> lu2kip2Alarm = new ConcurrentHashMap<>();

    public LuGravitySegsAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::updateDataLuByLuEvents,
                List.of(LU_TYPE),
                List.of(LU_KM, LU_HEIGHT, LU_GRAVITYPOSSIBLE, LU_CONTROL),
                List.of(LU_TYPE),
                List.of(LU_GRAVITYSEGS, LU_PASSPOINTS, LU_PASSPOINTSPOSSIBLE, LU_ALMGRAVITYPOSSIBLE, LU_ALMGRAVITY, LU_GRAVITYSEGSSCHEDULE)
        );

        initCallBackFn(this::updateDataLuByKipEvents,
                List.of(KIP_TYPE),
                List.of(KIP_KM),
                List.of(LU_TYPE),
                List.of(LU_GRAVITYSEGS, LU_PASSPOINTS, LU_PASSPOINTSPOSSIBLE, LU_ALMGRAVITYPOSSIBLE, LU_ALMGRAVITY, LU_GRAVITYSEGSSCHEDULE)
        );

        initCallBackFn(this::calcByKipEvents,
                List.of(KIP_TYPE),
                List.of(KIP_HEAD, KIP_VISIBLE, KIP_DISABLE),
                List.of(LU_TYPE),
                List.of(LU_GRAVITYSEGS, LU_PASSPOINTS, LU_PASSPOINTSPOSSIBLE, LU_ALMGRAVITYPOSSIBLE, LU_ALMGRAVITY)
        );

        initCallBackFn(this::calcByKipEventsSchedule,
                List.of(KIP_TYPE),
                List.of(KIP_HEADSCHEDULE, KIP_VISIBLE, KIP_DISABLE),
                List.of(LU_TYPE),
                List.of(LU_GRAVITYSEGSSCHEDULE)
        );
    }

    private void calcByKipEventsSchedule(List<TagValue> tagValues) {
        var lusUpdated = getUniqueParentObjects(tagValues);
        lusUpdated.forEach(luName -> calcGravityScheduleForLu(luName));
    }

    private void updateDataLuByLuEvents(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(this::updateAndCalcLu);
    }
    private void updateDataLuByKipEvents(List<TagValue> tagValues) {
        getUniqueParentObjects(tagValues).forEach(this::updateAndCalcLu);
    }

    private void updateAndCalcLu(String luName) {
        List<Float> luKmList = evo.tagGet(luName + LU_KM).getValue();
        List<Float> luHeightList = evo.tagGet(luName + LU_HEIGHT).getValue();

        if (luKmList == null || luHeightList == null || luKmList.isEmpty() || luHeightList.isEmpty()) {
            log.info("Не подгрузились высотные или километровые отметки ЛУ: {}", luName);
            return;
        }

        if (luKmList.size() != luHeightList.size()) {
            log.info("Массивы высотных и километровых отметок ЛУ не равны: {}", luName);
            return;
        }


        List<String> nestedNameList = evo.getObjectChildren(luName);
        List<Pair<Float, String>> allKipsWithKm = new ArrayList<>();
        nestedNameList.forEach(tag -> {
            try {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(KIP_TYPE)) {
                    allKipsWithKm.add(Pair.of(evo.tagGet(tag + KIP_KM).getValue(), tag));
                }
            } catch (TagNotFoundException ignored) {

            }
        });
        var allKipsSortedByKm = allKipsWithKm.stream()
                .sorted(Comparator.comparing(Pair::getLeft))
                .collect(Collectors.toList());
        lu2kip2Alarm.computeIfAbsent(luName, l -> new HashMap<>());
        dataForLus.put(luName, new LuData(allKipsSortedByKm, luKmList, luHeightList,
                findPeakIndexes(luHeightList),
                getIntegerValueOrNull( luName + LU_CONTROL),
                getFiniteValueOrNull(luName + LU_GRAVITYPOSSIBLE))
                );
        calcGravityForLu(luName);
        calcGravityScheduleForLu(luName);
    }

    private void calcByKipEvents(List<TagValue> tagValues) {
        var lusUpdated = getUniqueParentObjects(tagValues);
        lusUpdated.forEach(luName -> calcGravityForLu(luName));
    }

    private void calcGravityScheduleForLu(String luName) {
        try {
            var luData = dataForLus.get(luName);
            if (luData == null) {
                return;
            }
            if (luData.allKipsSortedByKm == null || luData.allKipsSortedByKm.isEmpty()) {
                return;
            }
            AtomicReference<Pair<Float, String>> previousPair = new AtomicReference<>();
            AtomicReference<StringBuilder> report = new AtomicReference<>(new StringBuilder());
            List<String> gravitySegsList = new ArrayList<>();
            AtomicDouble continiousZeroPressFromKm = new AtomicDouble(Double.NaN);
            luData.allKipsSortedByKm.forEach( pair -> {
                var kipName = pair.getRight();
                var kipKm = pair.getLeft();
                var kipVisible = getBooleanValueOrNull(kipName + KIP_VISIBLE);
                if (kipVisible != null && !kipVisible) {
                    if (log.isDebugEnabled()) report.get().append(kipKm).append("км ").append(kipName).append(" невидимый\n");
                    return;
                }
                var kipDisabled = getBooleanValueOrNull(kipName + KIP_DISABLED);
                if (kipDisabled != null && kipDisabled) {
                    if (log.isDebugEnabled()) report.get().append(kipKm).append("км ").append(kipName).append(" выключен\n");
                    return;
                }
                var kipHead = getFiniteValueOrNull(kipName + KIP_HEADSCHEDULE);
                if (kipHead == null) {
                    if (log.isDebugEnabled()) report.get().append(kipKm).append("км ").append(kipName).append(" невалидное значение\n");
                    return;
                }

                if(previousPair.get() == null) {
                    previousPair.set(pair);
                    return;
                }

                var leftKm = previousPair.get().getLeft();
                var leftName = previousPair.get().getRight();
                GravityReport dataValue = calcGravitySegs(leftKm, kipKm,
                        getFiniteValueOrNull(leftName + KIP_HEADSCHEDULE),
                        getFiniteValueOrNull(kipName + KIP_HEADSCHEDULE),
                        luData.luKmList,
                        luData.luHeightList,
                        luData.heightPeakIndexes,
                        null //не нужно считать возможные самотёки
                );
                var gravityTriggered = false;
                if (dataValue != null && (dataValue.gravitySegsList != null && dataValue.gravitySegsList.size() > 0)) {
                    gravityTriggered = true;
                    registerZeroPressSegmentIfDetected(continiousZeroPressFromKm, leftKm, gravitySegsList);
                    // есть самотёк
                   gravitySegsList.addAll(dataValue.gravitySegsList);
                   log.debug("Участок планового самотёка {}-{}; внутри {}", leftKm, kipKm, report);
                }

                if (!gravityTriggered) {
                    if (isZeroPressSegment(leftName, kipName, KIP_PRESSSCHEDULE)) {
                        // участок с нулевыми давлениями. Если он первый, то регаем начало в переменную. Будем группировать смежные в единый.
                        if (Double.isNaN(continiousZeroPressFromKm.get())) {
                            continiousZeroPressFromKm.set(leftKm);
                        }
                        log.debug("Участок плановых нулевых значений {}-{}; внутри {}", leftKm, kipKm, report);
                    } else {
                        registerZeroPressSegmentIfDetected(continiousZeroPressFromKm, leftKm, gravitySegsList);
                    }
                }
                report.set(new StringBuilder());
                previousPair.set(pair);
            });
            {
                if (previousPair.get() != null) {
                    // последний сегмент дорегистрируем, если он был нулёвым
                    var lastKipKm = previousPair.get().getLeft();
                    registerZeroPressSegmentIfDetected(continiousZeroPressFromKm, lastKipKm, gravitySegsList);
                }
            }
            updateLastValueAndInvalid(luName + LU_GRAVITYSEGSSCHEDULE);
            setValue(luName + LU_GRAVITYSEGSSCHEDULE, gravitySegsList);

        } catch (Exception e) {
            log.error("Не смогли посчитать/записать плановые самотечные участки для: {}{}: {}",
                    luName,
                    LU_GRAVITYSEGSSCHEDULE,
                    e.getMessage());
        }
    }

    private boolean isZeroPressSegment(String kipLeft, String kipRight, String pressParameterName) {
        var pressLeft = getFiniteValueOrNull(kipLeft + pressParameterName);
        if (pressLeft != null && Float.compare(pressLeft, 0) <= 0) {
            var pressCurrent = getFiniteValueOrNull(kipRight + pressParameterName);
            if (pressCurrent != null && Float.compare(pressCurrent, 0) <= 0) {
                return true;
            }
        }
        return false;
    }
    private static void registerZeroPressSegmentIfDetected(AtomicDouble fromKm, Float tillKm, List<String> gravitySegsListToAppend) {
        if (!Double.isNaN(fromKm.get())) {
            gravitySegsListToAppend.add(getFormattedSegment(Double.valueOf(fromKm.get()).floatValue(), tillKm));
            fromKm.set(Double.NaN);
        }
    }

    private void calcGravityForLu(String luName) {
        try {
            var luData = dataForLus.get(luName);
            if (luData == null) {
                return;
            }
            if (luData.controlState == null || luData.controlState != 1) {
                lu2kip2Alarm.get(luName).clear();
                setValue(luName + LU_GRAVITYSEGS, List.of());
                setValue(luName + LU_PASSPOINTS, List.of());
                setValue(luName + LU_PASSPOINTSPOSSIBLE, List.of());
                return;
            }
            if (luData.allKipsSortedByKm == null || luData.allKipsSortedByKm.isEmpty()) {
                return;
            }

            AtomicInteger alarmSequenceId = new AtomicInteger();
            var alarmTime = getWallclock();
            AtomicReference<Pair<Float, String>> previousPair = new AtomicReference<>();
            AtomicReference<StringBuilder> report = new AtomicReference<>(new StringBuilder());
            List<String> gravitySegsList = new ArrayList<>();
            List<Float> passPointsList = new ArrayList<>();
            List<Float> passPointsPossibleList = new ArrayList<>();
            AtomicDouble continiousZeroPressFromKm = new AtomicDouble(Double.NaN);
            luData.allKipsSortedByKm.forEach( pair -> {
                var kipName = pair.getRight();
                var kipKm = pair.getLeft();
                var kipVisible = getBooleanValueOrNull(kipName + KIP_VISIBLE);
                if (kipVisible != null && !kipVisible) {
                    if (log.isDebugEnabled()) report.get().append(kipKm).append("км ").append(kipName).append(" невидимый\n");
                    return;
                }
                var kipDisabled = getBooleanValueOrNull(kipName + KIP_DISABLED);
                if (kipDisabled != null && kipDisabled) {
                    if (log.isDebugEnabled()) report.get().append(kipKm).append("км ").append(kipName).append(" выключен\n");
                    return;
                }
                var kipHead = getFiniteValueOrNull(kipName + KIP_HEAD);
                if (kipHead == null) {
                    if (log.isDebugEnabled()) report.get().append(kipKm).append("км ").append(kipName).append(" невалидное значение\n");
                    return;
                }

                if(previousPair.get() == null) {
                    previousPair.set(pair);
                    return;
                }

                var leftKm = previousPair.get().getLeft();
                var leftName = previousPair.get().getRight();
                GravityReport dataValue = calcGravitySegs(leftKm, kipKm,
                        getFiniteValueOrNull(leftName + KIP_HEAD),
                        getFiniteValueOrNull(kipName + KIP_HEAD),
                        luData.luKmList,
                        luData.luHeightList,
                        luData.heightPeakIndexes,
                        luData.gravityPossible);
                var gravityTriggered = false;
                if (dataValue != null) {
                    if (dataValue.passPointPossible != null) {
                        passPointsPossibleList.add(dataValue.passPointPossible);
                        // есть угроза самотёка
                        registerAlarm(leftName, kipName, true, dataValue.passPointPossible, luName,
                                report.get(), alarmSequenceId.getAndIncrement(), alarmTime);
                    }

                    if (dataValue.passPoint != null) {
                        // есть самотёк
                        gravityTriggered = true;
                        registerZeroPressSegmentIfDetected(continiousZeroPressFromKm, leftKm, gravitySegsList);
                        passPointsList.add(dataValue.passPoint);
                        gravitySegsList.addAll(dataValue.gravitySegsList);
                        registerAlarm(leftName, kipName, false, dataValue.passPoint, luName,
                                report.get(), alarmSequenceId.getAndIncrement(), alarmTime);
                    } else {
                        // "нормальный" участок
                        clearAlarm(leftName, luName);
                    }
                } else {
                    clearAlarm(leftName, luName);
                }

                if (!gravityTriggered) {
                    if (isZeroPressSegment(leftName, kipName, KIP_PRESS)) {
                        // участок с нулевыми давлениями. Если он первый, то регаем начало в переменную. Будем группировать смежные в единый.
                        if (Double.isNaN(continiousZeroPressFromKm.get())) {
                            continiousZeroPressFromKm.set(leftKm);
                        }
                        log.debug("Участок нулевых значений: {}", report);
                    } else {
                        registerZeroPressSegmentIfDetected(continiousZeroPressFromKm, leftKm, gravitySegsList);
                    }
                }
                report.set(new StringBuilder());
                previousPair.set(pair);
            });

            {
                if (previousPair.get() != null) {
                    // последний сегмент дорегистрируем, если он был нулёвым
                    var lastKipKm = previousPair.get().getLeft();
                    registerZeroPressSegmentIfDetected(continiousZeroPressFromKm, lastKipKm, gravitySegsList);
                }
            }
            updateLastValueAndInvalid(luName + LU_PASSPOINTS);
            updateLastValueAndInvalid(luName + LU_GRAVITYSEGS);
            updateLastValueAndInvalid(luName + LU_PASSPOINTSPOSSIBLE);
            setValue(luName + LU_PASSPOINTS, passPointsList);
            setValue(luName + LU_GRAVITYSEGS, gravitySegsList);
            setValue(luName + LU_PASSPOINTSPOSSIBLE, passPointsPossibleList);

            // Установка самотёков на момент постановки на контроль. По факту это будет первое вычисленное, т.к. без контроля самотёки не высчитываются.
            var gravitySegsRegisteredTagName = luName + LU_GRAVITYSEGSREG;
            var gravitySegsRegistered = evo.tagGet(gravitySegsRegisteredTagName);
            if (gravitySegsRegistered.getInvalid()) { // верим только полю валидности (при постановке на контроль ставим invalid=true)
                updateLastValueAndInvalid(gravitySegsRegisteredTagName);
                setValue(gravitySegsRegisteredTagName, gravitySegsList);
            }
        } catch (Exception e) {
            log.error("Не смогли посчитать самотечные участки для: {}, {}, {}, {}",
                    luName,
                    LU_PASSPOINTS,
                    LU_GRAVITYSEGS,
                    e.getMessage());
        }
    }

    private void registerAlarm(String leftName, String rightName, boolean isPossible, Float passPoint, String  luName,
    StringBuilder report, int seqId, Instant time) {
        var lastState = lu2kip2Alarm.get(luName).get(leftName);
        if (lastState == null || lastState != isPossible) {
            if (isPossible) {
                setAlarm(luName + LU_ALMGRAVITYPOSSIBLE,
                        getParseableAlarmMessageForLu(luName,
                            String.format("Возможно возникновение самотечного участка на %s км",
                                    CommaFormatter.format2digits(passPoint))),
                        "Возможно возникновение самотёка", true, "AC1", seqId, time);
                log.debug("{}, возможно возникновение самотёка между {} и {}", luName, leftName, rightName);
            } else {
                setAlarm(luName + LU_ALMGRAVITY,
                        getParseableAlarmMessageForLu(luName,
                                String.format("Cамотечный участок на %s км", CommaFormatter.format2digits(passPoint))),
                        "Возникновение самотёка", true, "AC0", seqId, time);

                log.debug("{}, самотёк между {} и {}{}", luName, leftName, rightName,
                        report.isEmpty() ? "": "; Внутри скрыты KIP:\n"+report);

            }
            lu2kip2Alarm.get(luName).put(leftName, isPossible);
        }
    }

    private void clearAlarm(String key, String luName) {
        var wasPossible = lu2kip2Alarm.get(luName).remove(key);
        if (wasPossible != null) {
            log.debug("{}, зачистка {} на участке {} - ХХ", luName, wasPossible ? "возможного самотёка" : "самотёка" , key);
        }
    }

    private GravityReport calcGravitySegs(Float leftKipKm,
                                          Float rightKipKm,
                                          Float leftKipHead,
                                          Float rightKipHead,
                                          List<Float> luKmList,
                                          List<Float> luHeightList,
                                          List<Integer> heightPeakIndexes, Float possibleDelta) {

        if (leftKipKm == null || rightKipKm == null || leftKipHead == null || rightKipHead == null) {
            return null;
        }

        // индексы границ сегмента
        int leftBorderIndex = findClosestIndex(luKmList, leftKipKm);
        int rightBorderIndex = findClosestIndex(luKmList, rightKipKm);

        List<String> gravitySegsListLeft = new ArrayList<>();
        List<String> gravitySegsListRight = new ArrayList<>();

        if (leftBorderIndex == -1 || rightBorderIndex == -1 || leftBorderIndex > rightBorderIndex) {
            log.info("Не удалось найти границы сегмента левая граница:{}км={}, правая {}км={}. luKmList: {}",
                    leftKipKm, leftBorderIndex,
                    rightKipKm, rightBorderIndex,
                    luKmList == null ? "null" : ("size()=" + luKmList.size())
            );
            return null;
        }

        if (leftBorderIndex == rightBorderIndex && (rightBorderIndex + 1) < luKmList.size())
            rightBorderIndex++;

        { // правим вакуумные случаи (напор ниже профиля трубы)
            var borderIndexesLeft = getBorderIndex(luKmList, leftKipKm);
            var borderIndexesRight = getBorderIndex(luKmList, rightKipKm);
            Float heightCheckLeft = null;
            Float heightCheckRight = null;
            if (borderIndexesLeft.size() == 2) {
                heightCheckLeft = calculateInterpolated(luKmList.get(borderIndexesLeft.get(0)),
                        leftKipKm,
                        luKmList.get(borderIndexesLeft.get(1)),
                        luHeightList.get(borderIndexesLeft.get(0)),
                        luHeightList.get(borderIndexesLeft.get(1)));
            } else if (borderIndexesLeft.size() == 1) {
                heightCheckLeft = luHeightList.get(borderIndexesLeft.get(0));
            }
            if (borderIndexesRight.size() == 2) {
                heightCheckRight = calculateInterpolated(luKmList.get(borderIndexesRight.get(0)),
                        rightKipKm,
                        luKmList.get(borderIndexesRight.get(1)),
                        luHeightList.get(borderIndexesRight.get(0)),
                        luHeightList.get(borderIndexesRight.get(1)));
            } else if (borderIndexesRight.size() == 1) {
                heightCheckRight = luHeightList.get(borderIndexesRight.get(0));
            }
            if (heightCheckLeft != null && leftKipHead < heightCheckLeft) {
                log.trace("Датчик начала интервала {} с вакуумом. Исправляем {} -> {}", leftKipKm, leftKipHead, heightCheckLeft);
                leftKipHead = heightCheckLeft;
            }
            if (rightKipHead < heightCheckRight) {
                log.trace("Датчик конца интервала {} с вакуумом. Исправляем {} -> {}", leftKipKm, leftKipHead, heightCheckRight);
                rightKipHead = heightCheckRight;
            }
        }

        float maxHsg = Collections.max(luHeightList.subList(leftBorderIndex, rightBorderIndex));
        //условия при котором напоры выше перевальной точки здесь точно нет самотека
        if (leftKipHead > maxHsg && rightKipHead > maxHsg) {
            //Проверим на "Возможные самотёки"
            if (possibleDelta != null && possibleDelta > 0) {
                NavigableSet<Integer> sortedPeakIndexes = new TreeSet<>(heightPeakIndexes);
                Integer passPointIndex =
                        getPassPointIndex(leftKipKm, rightKipKm, leftKipHead - possibleDelta, rightKipHead - possibleDelta, luKmList, luHeightList, leftBorderIndex,
                                rightBorderIndex, sortedPeakIndexes);
                if (passPointIndex == null) {
                    return null;
                } else {
                    return new GravityReport(null, null, luKmList.get(passPointIndex));
                }
            }
            return null;
        }

        NavigableSet<Integer> sortedPeakIndexes = new TreeSet<>(heightPeakIndexes);
        Integer passPointIndex =
                getPassPointIndex(leftKipKm, rightKipKm, leftKipHead, rightKipHead, luKmList, luHeightList, leftBorderIndex,
                        rightBorderIndex, sortedPeakIndexes);
        if (passPointIndex == null) {
            return null;
        }

        {
            var passPointKm = luKmList.get(passPointIndex);
            var passPointHeight = luHeightList.get(passPointIndex);

            //коэфециент k линейной функции для расчета самотека
            double kGravityLine;
            //коэфециент b линейной функции для расчета самотека ищем для правого датчика
            double bGravityLine;
            {
                if (leftKipHead > rightKipHead) {
                    kGravityLine = (double) (passPointHeight - leftKipHead) / (passPointKm - leftKipKm);
                    bGravityLine = rightKipHead - rightKipKm * kGravityLine;
                } else {
                    kGravityLine = (double) (rightKipHead - passPointHeight) / (rightKipKm - passPointKm);
                    bGravityLine = leftKipHead - leftKipKm * kGravityLine;
                }
            }

            //log.info("Линия самотёка: Y = {} * X + {}", kGravityLine, bGravityLine);

            //В случае если значение максимальной высоты профиля превышает значения напоров обоих датчиков,
            // ограничивающих сегмент, сегмент считается остановленным
            boolean segmentIsStopped = false;
            if (leftKipHead < maxHsg && rightKipHead < maxHsg) {
                segmentIsStopped = true;
            }
            //log.info("Давления слева,перевал,справа: {}, {}, {} => {}", leftKipHead, maxHsg, rightKipHead, segmentIsStopped ? "не течёт": "течёт");


            /*
            Анализируем самотёчную (!) часть справа от перевальной точки
            Сканируем от правого края, идём к перевальной точке

            Если справа напорный кусок, то такой анализ не нужен
             */
            if ( leftKipHead > rightKipHead || segmentIsStopped) {
                if (segmentIsStopped) {
                    kGravityLine = 0;
                    bGravityLine = rightKipHead;
                }
                int indexRight = rightBorderIndex;
                while (passPointIndex < indexRight) {
                    //log.info("Поиск справа {} - {}", passPointIndex, indexRight);
                    var intersectionData = findIntersectionWalkFromRight(
                            luKmList,
                            luHeightList,
                            kGravityLine,
                            bGravityLine,
                            passPointIndex,
                            indexRight
                    );

                    if (intersectionData == null) {
                        //Справа самотёк, но пересечения не найдены
                        break;
                    }
                    try {
                        int nextPossiblePeak = sortedPeakIndexes.floor(intersectionData.getLeft());

                        gravitySegsListRight.add(0, getFormattedSegment(luKmList.get(nextPossiblePeak), intersectionData.getRight().getLeft()));
                        indexRight = nextPossiblePeak - 1;
                        bGravityLine = luHeightList.get(nextPossiblePeak) - luKmList.get(nextPossiblePeak) * kGravityLine;

                    } catch (NullPointerException e) {
                        log.error("err while calc gravitySegs", e);
                        break;
                    }
                }
            }

            if (leftKipHead < rightKipHead || segmentIsStopped) {
                if (segmentIsStopped) {
                    kGravityLine = 0;
                    bGravityLine = leftKipHead;
                }
                int indexLeft = leftBorderIndex;
                while (indexLeft < passPointIndex) {
                    //log.info("Поиск слева {} - {}", indexLeft, passPointIndex);
                    var intersectionData = findIndexIntersectionWalkFromLeft(
                            luKmList,
                            luHeightList,
                            kGravityLine,
                            bGravityLine,
                            indexLeft,
                            passPointIndex
                    );

                    if (intersectionData == null) {
                        // Слева самотёк, но пересечения не найдены
                        break;
                    }
                    try {
                        int nextPossiblePeak = sortedPeakIndexes.ceiling(intersectionData.getLeft());

                        gravitySegsListLeft.add(getFormattedSegment(intersectionData.getRight().getLeft(), luKmList.get(nextPossiblePeak)));
                        indexLeft = nextPossiblePeak + 1;
                        bGravityLine = luHeightList.get(nextPossiblePeak) - luKmList.get(nextPossiblePeak) * kGravityLine;

                    } catch (NullPointerException e) {
                        log.error("err while calc gravitySegs", e);
                        break;
                    }
                }
            }
            //совмещаем списки. Так будет нагляднее, если смотреть глазами массив отрезков
            gravitySegsListLeft.addAll(gravitySegsListRight);
            return new GravityReport(passPointKm, gravitySegsListLeft, null);
        }
    }

    private static @NotNull String getFormattedSegment(float leftKm, float rightKm) {
        return String.format("%s,%s", format.format(leftKm),format.format(rightKm));
    }

    @Nullable
    private static Integer getPassPointIndex(Float leftKipKm, Float rightKipKm, Float leftKipHead, Float rightKipHead,
                                      List<Float> luKmList, List<Float> luHeightList, int leftBorderIndex,
                                      int rightBorderIndex, NavigableSet<Integer> sortedPeakIndexes) {
        // Уравнения прямой:
        // Y = kX + b
        // b = Y - kX
        // k = коэф-т наклона
        // b = отправная точка
        AtomicInteger passPointIndex = new AtomicInteger(-1);

        //Поправки на индексы учитываемх точек профиля
        //var leftIndexedKm = luKmList.get(leftBorderIndex);
        //var rightIndexedKm = luKmList.get(rightBorderIndex);
        //if (leftIndexedKm > leftKipKm && leftBorderIndex > 0) {
        //    leftBorderIndex--;
        //}
        //if (rightIndexedKm < rightKipKm && rightBorderIndex < luKmList.size() -1 ) {
        //    rightBorderIndex++;
        //}
        {
            var maxDelta = new AtomicReference<>(Double.MIN_VALUE);
            SortedSet<Integer> peaksIndexesInSegment = sortedPeakIndexes.subSet(leftBorderIndex, true, rightBorderIndex, true);

            double kHydroLine = (rightKipHead - leftKipHead) / (rightKipKm - leftKipKm);
            double bHydroLine = rightKipHead - rightKipKm * kHydroLine;
            //log.info("Линия напора: Y = {} * X + {}", kHydroLine, bHydroLine);
            //ищем перевальную точку
            peaksIndexesInSegment.forEach(index -> {
                double headHeight = kHydroLine * luKmList.get(index) + bHydroLine;
                float pipeHeight = luHeightList.get(index);
                if (headHeight < pipeHeight ) {
                    var delta = pipeHeight - headHeight;
                    if(delta > maxDelta.get()) {
                        maxDelta.set(delta);
                        passPointIndex.set(index);
                    }
                }
            });
        }
        //не нашли перевальную точку. Скорее всего лишняя проверка, т.к. это значит, что участок напорный, проверили выше
        if (passPointIndex.get() == -1) {
            return null;
        }
        return passPointIndex.get();
    }

    private static List<Integer> findPeakIndexesPlateauVersion(List<Float> data) {
        List<Integer> peaksIndex = new ArrayList<>();
        int n = data.size();
        if (n == 0) return peaksIndex;
        int i = 0;
        while (i < n) {
            // Найти начало повышающегося участка или плато
            int j = i;
            // пропуск равных в начале сегмента, чтобы корректно обработать плато в начале
            while (j + 1 < n && Float.compare(data.get(j + 1), data.get(j)) == 0) j++;
            // если дальше идёт повышение — двигаемся до плато/пика
            if (j + 1 < n && Float.compare(data.get(j + 1), data.get(j)) > 0) {
                // идём по возрастанию
                while (j + 1 < n && Float.compare(data.get(j + 1), data.get(j)) > 0) j++;
                // теперь возможное плато вершины
                int plateauStart = j;
                while (plateauStart - 1 >= 0 && Float.compare(data.get(plateauStart), data.get(plateauStart - 1)) == 0)
                    plateauStart--;
                int plateauEnd = plateauStart;
                while (plateauEnd + 1 < n && Float.compare(data.get(plateauEnd + 1), data.get(plateauEnd)) == 0)
                    plateauEnd++;
                // если после плато идёт спад — это пик
                if (plateauEnd + 1 < n && Float.compare(data.get(plateauEnd + 1), data.get(plateauEnd)) < 0) {
                    int center = (plateauStart + plateauEnd) / 2;
                    peaksIndex.add(center);
                }
                i = plateauEnd + 1;
            } else {
                // если не повышение — двигаем i вперёд
                i = Math.max(i + 1, j + 1);
            }
        }
        return peaksIndex;
    }

    private static List<Integer> findPeakIndexes(List<Float> data) {
        List<Integer> peaksIndex = new ArrayList<>();
        if (data.size() < 2) {
            return peaksIndex;
        }
        int lastDirection = 0;
        for(var i = 1; i < data.size(); i++) {
            switch (Float.compare(data.get(i-1), data.get(i))) {
                case 1:
                    // видим понижение
                    if (lastDirection == -1) {
                        //после повышения тут понижение, значит пик был пройден
                        peaksIndex.add(i-1);
                    } else if (lastDirection == 0) {
                        //после плато тут понижение, значит перегиб был пройден
                         peaksIndex.add(i-1);
                    }
                    lastDirection = 1;
                    break;
                case -1:
                    // видим повышение
                    if (lastDirection == 1) {
                        //после понижения тут повышение, значит прошли седловину
                    } else if (lastDirection == 0) {
                         //после плато тут повышение, значит только начали подъём
                     }
                    lastDirection = -1;
                    break;
                default:
                    // изменений нет
                    if (lastDirection == 1) {
                        //после понижения тут ровно, значит спустились в ровную низину
                    } else if (lastDirection == -1) {
                        //после повышения ровно, поднялись на плато. полупик(перегиб) позади
                        peaksIndex.add(i-1);
                    }
                    lastDirection = 0;
                    break;
            }
        }
        return peaksIndex;
    }

    //получить индекс последнего пересечения с профилем
    private static Pair<Integer, Pair<Float, Float>> findIntersectionWalkFromRight(List<Float> xList,
                                                     List<Float> yList,
                                                     double k,
                                                     double b,
                                                     int indexLeft,
                                                     int indexRight) {
        final float EPS = 1e-9f;
        if (xList == null || yList == null) return null;
        if (indexRight > xList.size() - 1)
            return null;

        // обходим справа налево
        for (int i = indexRight; i > indexLeft; i--) {
            float xi = xList.get(i), xj = xList.get(i - 1);
            float yi = yList.get(i), yj = yList.get(i - 1);
            double d0 = yi - (k * xi + b);
            double d1 = yj - (k * xj + b);

            //если совпало
            if (Math.abs(d0) <= EPS)
                return Pair.of(i, Pair.of(xi, yi));
            //если протыкаем насквозь
            if (Math.signum(d1) != Math.signum(d0)) {
                double kLocal = (double)  (yi - yj) / (xi - xj);
                double bLocal = yi -  xi * kLocal;
                //double x = (line.b - this.b) / (this.k - line.k);
                //double y = this.k * x + this.b;
                double interX = (b - bLocal) / (kLocal - k);
                double interY = kLocal * interX + bLocal;


                var pointer = i;
                if (Math.abs(d1) < Math.abs(d0))
                    pointer = i - 1;

                return Pair.of(pointer, Pair.of((float)interX, (float)interY));
            }
        }
        return null;
    }

    //получить индекс первого пересечения с профилем
    private static Pair<Integer, Pair<Float, Float>> findIndexIntersectionWalkFromLeft(List<Float> xList,
                                                         List<Float> yList,
                                                         double k,
                                                         double b,
                                                         int indexLeft,
                                                         int indexRight) {
        final float EPS = 1e-9f;
        if (xList == null || yList == null) return null;
        if (indexRight > xList.size() - 1)
            return null;

        // обходим слева направо
        for (int i = indexLeft; i < indexRight; i++) {
            float xi = xList.get(i), xj = xList.get(i + 1);
            float yi = yList.get(i), yj = yList.get(i + 1);
            double d0 = yi - (k * xi + b);
            double d1 = yj - (k * xj + b);

            //log.info("Индексы: {}-{}, дельты: {}-{}", i, i+1, d0,d1);
            //если совпало
            if (Math.abs(d0) <= EPS)
                return Pair.of(i, Pair.of(xi, yi));
            //если протыкаем насквозь
            if (Math.signum(d1) != Math.signum(d0)) {
                double kLocal = (double) (yj - yi) / (xj - xi);
                double bLocal = yi -  xi * kLocal;
                //double x = (line.b - this.b) / (this.m - line.m);
                //double y = this.m * x + this.b;
                double interX = (b - bLocal) / (kLocal - k);
                double interY = kLocal * interX + bLocal;


                var pointer = i;
                if (Math.abs(d1) < Math.abs(d0))
                    pointer = i + 1;

                return Pair.of(pointer, Pair.of((float)interX, (float)interY));
            }
        }
        return null;
    }

    private record LuData(List<Pair<Float, String>> allKipsSortedByKm,
                          List<Float> luKmList,
                          List<Float> luHeightList,
                          List<Integer> heightPeakIndexes,
                          Integer controlState,
                          Float gravityPossible){ }

    public record GravityReport(Float passPoint, List<String> gravitySegsList, Float passPointPossible){ }
}
