package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.LuParameters.LuStructure;
import tnt.evo.hydro.calculation.structure.KipParameters.KipStructure;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;


import java.util.*;
import java.util.stream.Collectors;

@Slf4j
/**
 * HYDRO-76 Вычисление высотных отметок датчиков давления (KIP) на основе профиля трубы (профиль задан в LU)
 */
public class KipHeightAlg extends BaseAlgorithm {
    public KipHeightAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
        initCallBackFn(this::calcByLuEvents,
                List.of(LU_TYPE),
                List.of(LuStructure.LU_KM, LuStructure.LU_HEIGHT),
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_HEIGHT)
        );

        initCallBackFn(this::calcByKipEvents,
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_KM),
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_HEIGHT)
        );
    }

    private void calcByLuEvents(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(objName -> {
            processLu(objName, null);
        });
    }

    private void calcByKipEvents(List<TagValue> tagValues) {
        var kipNames = getUniqueObjects(tagValues);
        var parents = kipNames.stream().map(o -> evo.getObjectParent(o)).collect(Collectors.toSet());
        parents.forEach(parent -> {
            processLu(parent, kipNames);
        });
    }


    private void processLu(String luName, Set<String> kipFilter) {
        TagValue luHeightTag;
        TagValue luKmTag;
        try {
            luHeightTag = evo.tagGet(luName + LuStructure.LU_HEIGHT);
            luKmTag = evo.tagGet(luName + LuStructure.LU_KM);
        } catch (TagNotFoundException e) {
            log.error("Не нашли Тег при обработке ЛУ {}", luName, e);
            return;
        }

        List<Float> heightArr;
        List<Float> kmArr;
        try {
            heightArr = luHeightTag.getValue();
            kmArr = luKmTag.getValue();
            if (heightArr == null || heightArr.isEmpty()) {
                throw new Exception(LuStructure.LU_HEIGHT+" не задано, либо ещё не подгрузилось");
            }
            if (kmArr == null || kmArr.isEmpty()) {
                throw new Exception(LuStructure.LU_KM+" не задано, либо ещё не подгрузилось");
            }
            if (kmArr.size() != heightArr.size()) {
                throw new Exception(String.format("Не совпадают длины массивов %s и %s: %d против %d",
                        LuStructure.LU_KM, LuStructure.LU_HEIGHT, kmArr.size(), heightArr.size()));
            }
        } catch (Exception e) {
            log.error("Ошибка проверки свойств {} и {} для объекта {}", LuStructure.LU_KM, LuStructure.LU_HEIGHT, luName);
            return;
        }

        var foundKIPSet = new HashSet<String>();
        var updatedKIPSet = new HashSet<String>();
        var nestedNameList = evo.getObjectChildren(luName);
        nestedNameList.forEach(n -> {
            if (kipFilter != null && !kipFilter.contains(n)) {
                return;
            }
            var tag = evo.findTag(n+ANY_ROOT);
            if (tag.getObjectTypeName().equals(KIP_TYPE)) {
                foundKIPSet.add(n);
                if(processKip(n, kmArr, heightArr)){
                    updatedKIPSet.add(n);
                }
            }
        });
        log.info("Внутри {} содержится {}шт KIP, обновлено {}шт: {}", luName, foundKIPSet.size(), updatedKIPSet.size(), updatedKIPSet);
    }

    private boolean processKip(String kipName, List<Float> kmArr, List<Float> heightArr) {
        TagValue kipKmTag;
        try {
            kipKmTag = evo.tagGet(kipName+ KipStructure.KIP_KM);
        } catch (TagNotFoundException e) {
            log.error("Не нашли Тег при обработке КИП {}", kipName, e);
            return false;
        }

        Float km = getFiniteValueOrNull(kipKmTag);
        if (km == null) {
            log.error("У КИП {} Отсутствует километровая отметка {}", kipName, KipStructure.KIP_KM);
            setValueAndInvalid(kipName + KipStructure.KIP_HEIGHT, Float.NaN, true);
            return false;
        }

        log.debug("КИП {} расположен на отметке {}км", kipName, km);

        var binaryWindow = kmArr.size();
        var pointerBinarySearched = Math.max(0, binaryWindow - 1);
        var pointerBinaryLastLess = 0;
        var limitIterations = kmArr.size()/2;

        while (limitIterations-- > 0 & binaryWindow > 4 ) {
            binaryWindow = binaryWindow / 2;
            if (Float.compare(kmArr.get(pointerBinarySearched), km) > 0){
                pointerBinarySearched = Math.max(0, (pointerBinarySearched - binaryWindow) - 1);
            } else if (Float.compare(kmArr.get(pointerBinarySearched), km) < 0){
                pointerBinaryLastLess = pointerBinarySearched;
                pointerBinarySearched = Math.max(0, (pointerBinarySearched + binaryWindow) - 1);
            }
        }
        log.trace("Оптимизация двоичным поиском, смотрим на ({}м,{}км), limitIterations {}, binaryWindow {}", heightArr.get(pointerBinaryLastLess), kmArr.get(pointerBinaryLastLess), limitIterations, binaryWindow );

        var pointerLess = -1;
        var pointerGreater = -1;
        for(var i=pointerBinaryLastLess; i<kmArr.size(); i++) {
            var val = kmArr.get(i);
            if (Float.compare(val, km)<=0){
                pointerLess = i;
            }
            if (Float.compare(val, km)>=0){
                pointerGreater = i;
                break;
            }
            if (pointerLess == pointerGreater) {
                break;
            }
        }
        if (pointerLess == -1) {
            log.error("Не нашли границы снизу по километрам для объекта {}: Искали {}км, наименьшая известная отметка {}км", kipName, km, kmArr.get(0));
            return false;
        }
        if (pointerGreater == -1) {
            log.error("Не нашли границы сверху по километрам для объекта {}: Искали {}км, наибольшая известная отметка {}км", kipName, km, kmArr.get(kmArr.size()-1));
            return false;
        }

        float kmRight = kmArr.get(pointerGreater);
        float kmLeft = kmArr.get(pointerLess);
        float valueRight = heightArr.get(pointerGreater);
        float valueLeft = heightArr.get(pointerLess);
        float heightResult = calculateInterpolated(kmLeft, km, kmRight, valueLeft, valueRight);
        log.debug("Устройство {} на отметке {}км, соседние высоты ({}м,{}км) и ({}м,{}км), рассчётная высота {}м",
                kipName, km, valueLeft, kmLeft, valueRight, kmRight, heightResult);
        return setValue(kipName + KipStructure.KIP_HEIGHT, heightResult);
    }

}
