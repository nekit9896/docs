package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evo.hydro.calculation.utils.CommaFormatter;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.*;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.*;

@Slf4j
/*
 * HYDRO-233 Контроль выхода линии напора за несущую
 */
public class LuAlmDevHeadCarrierAlg extends BaseAlgorithm {

    private final ConcurrentHashMap<String, Set<String>> previousOverheadsKmsForLu = new ConcurrentHashMap<>();
    private Map<String, LuData> dataForLus = new ConcurrentHashMap<>();

    public LuAlmDevHeadCarrierAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::updateDataLuByLuEvents,
                List.of(LU_TYPE),
                List.of(LU_KM, LU_CARRIERHEADDEF),
                List.of(),
                List.of()
        );
        initCallBackFn(this::calcByKipEvents,
                List.of(KIP_TYPE),
                List.of(KIP_KM, KIP_HEAD, KIP_VISIBLE, KIP_DISABLED),
                List.of(),
                List.of()
        );
    }


    private void calcForLu(String luName) {
            var luData = dataForLus.get(luName);
            try {
                if (luData == null) {
                    return;
                }
                if (luData.allKipsSortedByKm().isEmpty()) {
                    return;
                }
                List<Float> kipOverheads = new ArrayList<>();
                List<Float> kipOverheadsKm = new ArrayList<>();
                var timemark = getWallclock();

                luData.allKipsSortedByKm().forEach( ke -> {
                    var kipName = ke.getRight();
                    var kipKm = ke.getLeft();
                    Float kipHead = getFiniteValueOrNull(kipName + KIP_HEAD);
                    if (kipHead == null) {
                        return;
                    }
                    var kipVisible = getBooleanValueOrNull(kipName + KIP_VISIBLE);
                    if (kipVisible != null && !kipVisible) {
                        return;
                    }
                    var kipDisabled = getBooleanValueOrNull(kipName + KIP_DISABLED);
                    if (kipDisabled != null && kipDisabled) {
                        return;
                    }

                    float carrierHeadDef = getCarrierHeadAtKm(luData, kipKm);
                    if (Float.isFinite(carrierHeadDef) && Float.compare(kipHead, carrierHeadDef) > 0) {
                        kipOverheads.add(kipHead - carrierHeadDef);
                    } else {
                        kipOverheads.add(0f);
                    }
                    kipOverheadsKm.add(kipKm);
                });

                var currentOverheadKms = getGroupedOverheadMessages(kipOverheads, kipOverheadsKm);
                var previousOverheadsKms = previousOverheadsKmsForLu.get(luName);
                AtomicInteger alarmSequenceId = new AtomicInteger();
                currentOverheadKms.forEach( message -> {
                    if (previousOverheadsKms == null || !previousOverheadsKms.contains(message)) {
                        setAlarm(luName + LuParameters.LuStructure.LU_ALMDEVHEADCARRIER,
                                getParseableAlarmMessageForLu(luName, message),
                                "Превышение несущей", true, "AC0", alarmSequenceId.getAndIncrement(), timemark);
                    }
                });
                previousOverheadsKmsForLu.put(luName, new HashSet<>(currentOverheadKms));
            } catch (Exception ex) {
                log.warn("Проблема при рассчёте выхода за несущую для {}: {}", luName, ex.getMessage(), ex);
            }
    }

    private static @NotNull Set<String> getGroupedOverheadMessages(List<Float> kipOverHeads, List<Float> kipOverHeadKms) {
        List<Float> currentGroup = new ArrayList<>();
        LinkedHashSet<String> result = new LinkedHashSet<>(); // на случай наслоения километров с округлением тут Set
        for (int i = 0; i < kipOverHeads.size(); i++) {
            float overhead = kipOverHeads.get(i);
            if (Float.compare(overhead, 0f) > 0) {
                currentGroup.add(kipOverHeadKms.get(i));
            } else {
                if (currentGroup.size() >= 1) {
                    result.add(getOverheadMessage(currentGroup));
                }
                currentGroup.clear();
            }
        }
        if (currentGroup.size() >= 1) {
            result.add(getOverheadMessage(currentGroup));
        }
        return result;
    }

    private float getCarrierHeadAtKm(LuData luData, float kmTarget) {
        float carrierHeadDef;
        List<Integer> borderList = getBorderIndex(luData.luKmList(), kmTarget);
        if (borderList.size() == 1) {
            carrierHeadDef = luData.luCarrierHeadList().get(borderList.get(0));
        } else if (borderList.size() == 2) {
            int leftIndex = borderList.get(0);
            int rightIndex = borderList.get(1);
            float leftKm = luData.luKmList().get(leftIndex);
            float rightKm = luData.luKmList().get(rightIndex);
            float leftCarrierHead = luData.luCarrierHeadList().get(leftIndex);
            float rightCarrierHead = luData.luCarrierHeadList().get(rightIndex);
            carrierHeadDef = calculateInterpolated(leftKm, kmTarget, rightKm, leftCarrierHead, rightCarrierHead);
        } else {
            carrierHeadDef = Float.NaN;
            log.trace("Не удалось рассчитать интерполированый напор несущей в точке {}", kmTarget);
        }
        return carrierHeadDef;
    }

    private static @NotNull String getOverheadMessage(List<Float> kms) {
        if (kms.size() == 1) {
            return String.format("Выход за несущую на участке %s км",
                    CommaFormatter.format2digits(kms.get(0)));
        } else {
            float leftKm = Collections.min(kms);
            float rightKm = Collections.max(kms);
            return String.format("Выход за несущую на участке %s км - %s км",
                    CommaFormatter.format2digits(leftKm), CommaFormatter.format2digits(rightKm));
        }
    }

    private void calcByKipEvents(List<TagValue> tagValues) {
        var lusUpdated = getUniqueParentObjects(tagValues);
        lusUpdated.forEach(luName -> calcForLu(luName));
    }

    private void updateDataLuByLuEvents(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(luName -> {
            updateLu(luName);
            calcForLu(luName);
        });
    }

    private void updateLu(String luName) {
        List<Float> luKmList = evo.tagGet(luName + LU_KM).getValue();
        List<Float> luCarrierHeadList = evo.tagGet(luName + LU_CARRIERHEADDEF).getValue();
        if (luKmList == null || luCarrierHeadList == null || luKmList.isEmpty() || luCarrierHeadList.isEmpty()) {
            log.info("Не подгрузились напорные или километровые отметки ЛУ: {}", luName);
            return;
        }
        if (luKmList.size() != luCarrierHeadList.size()) {
            log.info("Массивы напорных и километровых отметок ЛУ не равны: {}", luName);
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
        previousOverheadsKmsForLu.computeIfAbsent(luName, k -> Set.of());
        dataForLus.put(luName, new LuData(allKipsSortedByKm, luKmList, luCarrierHeadList)
        );
    }

    private record LuData(List<Pair<Float, String>> allKipsSortedByKm,
                          List<Float> luKmList,
                          List<Float> luCarrierHeadList){ }
}
