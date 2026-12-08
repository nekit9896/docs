package tnt.evo.hydro.calculation.alg;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Triple;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

@Slf4j
/**
 * HYDRO-74 Прореживание/фильтрация/сглаживание сырых данных LU о трубопроводе
 */
public class LuDataThinningAlg extends BaseAlgorithm {
    MtProps props;

    private static final String LU_KM = LuParameters.LuStructure.LU_KM;
    private static final String LU_CARRIER_DATA1 = LuParameters.LuStructure.LU_PMAXDEFAULT;
    private static final String LU_CARRIER_DATA2 = LuParameters.LuStructure.LU_HEIGHT;

    private static float SMOOTH_EPSILON = 0.001f;


    public LuDataThinningAlg(Evo evo, MtProps props) {
        super(evo);
        this.props = props;
    }

    @Override
    protected void calc() {
        HashSet<String> mtNames = getMtNames(props.getScope());
        log.info("Обработаем Линейные Участки в Магистральных Трубопроводах {}", mtNames);
        mtNames.forEach(tagName -> processAllNestedAt(tagName));
    }

    public void processAllNestedAt(String parentObjectName){
         var nestedLuObjectNameList = evo.getObjectChildren(parentObjectName);
         nestedLuObjectNameList.forEach(n -> {
             var tagRoot = evo.findTag(n+ANY_ROOT);
             if (tagRoot.getObjectTypeName().equals(LU_TYPE)) {
                 processLu(n);
             } else {
                 log.debug("{} не принадлежит типу объектов {}: {}", n, LU_TYPE, tagRoot.getObjectTypeName());
             }
         });
    }

    private void processLu(String luName) {
        TagValue luData1Tag;
        TagValue luData2Tag;
        TagValue luKmTag;
        try {
            luData1Tag = evo.tagGet(luName+LU_CARRIER_DATA1);
            luData2Tag = evo.tagGet(luName+LU_CARRIER_DATA2);
            luKmTag = evo.tagGet(luName+LU_KM);
        } catch (TagNotFoundException e) {
            log.error("Не нашли Тег при обработке ЛУ {}", luName, e);
            return;
        }

        LinkedList<Slice> pipeSlices;
        int initialArrayLength = 0;
        float pipeLengthInitial = 0;
        try {
            var triple = getPipeSlices(luKmTag, luData1Tag, luData2Tag);
            pipeSlices = triple.getLeft();
            initialArrayLength = triple.getMiddle();
            pipeLengthInitial = triple.getRight();
        } catch (Exception e) {
           log.error("Не удалось построить список срезов параметров трубопровода {}: {}", luName, e.getMessage());
           return;
        }
        var pipeLength = pipeSlices.getLast().km - pipeSlices.getFirst().km;
        log.debug("Длина трубопровода {}км, после дедупликации осталось срезов {}шт", pipeLengthInitial, pipeSlices.size());
        if (pipeLength < pipeLengthInitial) {
            log.error("После прореживания укоротилась общая длина трубопровода, отмена рассчётов. {}км -> {}км", pipeLengthInitial, pipeLength);
            return;
        }

        thinByInterpolation(pipeSlices);
        pipeLength = pipeSlices.getLast().km - pipeSlices.getFirst().km;
        log.debug("Длина трубопровода {}км; после прореживания по интерполяции осталось срезов {}шт", pipeLength, pipeSlices.size());
        if (pipeLength < pipeLengthInitial) {
            log.error("После прореживания укоротилась общая длина трубопровода, отмена рассчётов. {}км -> {}км", pipeLengthInitial, pipeLength);
            return;
        }

        thinByScale(pipeSlices);
        pipeLength = pipeSlices.getLast().km - pipeSlices.getFirst().km;
        log.debug("Длина трубопровода {}км; после прореживания по масштабу осталось срезов {}шт", pipeLength, pipeSlices.size());
        if (pipeLength < pipeLengthInitial) {
            log.error("После прореживания укоротилась общая длина трубопровода, отмена рассчётов. {}км -> {}км", pipeLengthInitial, pipeLength);
            return;
        }

        {
            var resultKm = new ArrayList<Float>(pipeSlices.size());
            var resultData1 = new ArrayList<Float>(pipeSlices.size());
            var resultData2 = new ArrayList<Float>(pipeSlices.size());
            var iterator = pipeSlices.iterator();
            while (iterator.hasNext()) {
                var s = iterator.next();
                resultKm.add(s.km);
                resultData1.add(s.v1);
                resultData2.add(s.v2);
            }
            log.debug("До прореживания {} срезов, после прореживания {} срезов", initialArrayLength, resultKm.size());
            if (resultKm.size() != initialArrayLength) {
                if (props.getDryRunThinning()) {
                    log.info("Прореживание в режиме DRY-RUN, запись результата не производится");
                    log.trace("Прореженый {}: {}", luKmTag.getTag().getTagName(), resultKm);
                    log.trace("Прореженый {}: {}", luData1Tag.getTag().getTagName(), resultData1);
                    log.trace("Прореженый {}: {}", luData2Tag.getTag().getTagName(), resultData2);
                } else {
                    try {
                        //Сначала запись в сторонний тег, который будут потреблять другие алгоритмы
                        evo.tagSet(luName + LuParameters.LuStructure.LU_CARRIERDEF, resultData1);
                        evo.tagSet(luKmTag.getTag().getTagName(), resultKm);
                        //Теперь запись в исходный тег. Он будет браться за основу при переопределениях настроек вручную
                        evo.tagSet(luData1Tag.getTag().getTagName(), resultData1);
                        evo.tagSet(luData2Tag.getTag().getTagName(), resultData2);
                    } catch (Exception e) {
                        log.error("Не удалось записать все данные после прореживания для {}", luName);
                        throw e;
                    }
                }
            }
        }
    }

    private static void thinByScale(LinkedList<Slice> pipeSlices) {
        double coordScaleEpsilon  = (Double.valueOf(pipeSlices.getLast().km) - pipeSlices.getFirst().km)/3000f;
        var iterator = pipeSlices.listIterator();
        Slice lastSlice = null;
        while (iterator.hasNext()) {
            var s = iterator.next();
            if (lastSlice != null && iterator.hasNext()) {
                var sPrev = lastSlice;
                var sNext = pipeSlices.get(iterator.nextIndex());

                if (Math.abs(sPrev.km - s.km) >= coordScaleEpsilon) {
                    lastSlice = s;
                    continue;
                }

                if (!isInRange(s.v1, sPrev.v1, sNext.v1)) {
                    lastSlice = s;
                    continue;
                }
                if (!isInRange(s.v2, sPrev.v2, sNext.v2)) {
                    lastSlice = s;
                    continue;
                }
                /*
                log.debug("Прореживание по масштабу с допуском {}км: ({}км, {}, {}) - ({}км, {}, {}) - ({}км, {}, {});",
                        coordScaleEpsilon,
                        sPrev.km, sPrev.v1, sPrev.v2,
                        s.km, s.v1, s.v2,
                        sNext.km, sNext.v1, sNext.v2);
                 */
                iterator.remove();
            } else {
                lastSlice = s;
            }
        }
    }

    private static void thinByInterpolation(LinkedList<Slice> pipeSlices) {
        var iterator = pipeSlices.listIterator();
        Slice lastSlice = null;
        while (iterator.hasNext()) {
            var s = iterator.next();
            if (lastSlice != null && iterator.hasNext()) {
                var sPrev = lastSlice;
                var sNext = pipeSlices.get(iterator.nextIndex());
                var interpolated1 = calculateInterpolated(sPrev.km, s.km, sNext.km, sPrev.v1, sNext.v1);
                if (Math.abs(interpolated1 - s.v1) > SMOOTH_EPSILON) {
                    lastSlice = s;
                    continue;
                }
                var interpolated2 = calculateInterpolated(sPrev.km, s.km, sNext.km, sPrev.v2, sNext.v2);
                if (Math.abs(interpolated2 - s.v2) > SMOOTH_EPSILON) {
                    lastSlice = s;
                    continue;
                }

                /*
                log.debug("Прореживание по интерполяции с погрешностью {}: ({}км, {}, {}) - ({}км, {}, {}) - ({}км, {}, {});",
                        SMOOTH_EPSILON,
                        sPrev.km, sPrev.v1, sPrev.v2,
                        s.km, s.v1, s.v2,
                        sNext.km, sNext.v1, sNext.v2);
                        */
                iterator.remove();
            } else {
                lastSlice = s;
            }
        }
    }

    private static Triple<LinkedList<Slice>, Integer, Float> getPipeSlices(TagValue kmTag, TagValue data1Tag, TagValue data2Tag)
            throws Exception {
        List<Float> data1Arr;
        List<Float> data2Arr;
        List<Float> kmArr;

        data1Arr = data1Tag.getValue();
        data2Arr = data2Tag.getValue();
        kmArr = kmTag.getValue();
        if (data1Arr == null || data1Arr.isEmpty()) {
            throw new Exception(LU_CARRIER_DATA1 + " не задано");
        }
        if (data1Arr == null || data2Arr.isEmpty()) {
            throw new Exception(LU_CARRIER_DATA2 + " не задано");
        }
        if (kmArr == null || kmArr.isEmpty()) {
            throw new Exception(LU_KM + " не задано");
        }
        if (kmArr.size() != data1Arr.size()) {
            throw new Exception(String.format("Не совпадают длины массивов %s и %s: %d против %d",
                    LU_KM, LU_CARRIER_DATA1, kmArr.size(), data1Arr.size()));
        }
        if (kmArr.size() != data2Arr.size()) {
            throw new Exception(String.format("Не совпадают длины массивов %s и %s: %d против %d",
                    LU_KM, LU_CARRIER_DATA2, kmArr.size(), data2Arr.size()));
        }

        log.debug("Число информационных срезов {}шт", kmArr.size());
        var pipeLength = kmArr.get(kmArr.size()-1) - kmArr.get(0);
        var pipeData = new LinkedList<Slice>();
        for(var i = 0 ; i < kmArr.size(); i++) {
            // оптимизация, чтобы не сохранять "внутренние" повторы, но оставить краевые повторы
            // пропускаем циклы, когда идентичны данные сразу у Предыдущего, Текущего и Будущего.
            if (i > 0 && i < kmArr.size() - 1) {
                if (
                        Float.valueOf(data1Arr.get(i)).compareTo(data1Arr.get(i-1)) == 0 &&
                        Float.valueOf(data1Arr.get(i)).compareTo(data1Arr.get(i+1)) == 0 &&
                        Float.valueOf(data2Arr.get(i)).compareTo(data2Arr.get(i-1)) == 0 &&
                        Float.valueOf(data2Arr.get(i)).compareTo(data2Arr.get(i+1)) == 0
                ) {
                    //log.debug("Дедупликация элемента {}: ({}км, {}, {}) - ({}км, {}, {}) - ({}км, {}, {}); Крайний записаный срез {}",
                    //        i,
                    //        kmArr.get(i-1), data1Arr.get(i-1), data2Arr.get(i-1),
                    //        kmArr.get(i), data1Arr.get(i), data2Arr.get(i),
                    //        kmArr.get(i+1), data1Arr.get(i+1), data2Arr.get(i+1),
                     //       pipeData.getLast());
                    continue;
                }
            }
            pipeData.add(new Slice(kmArr.get(i), data1Arr.get(i), data2Arr.get(i)));
        }
        return Triple.of(pipeData, kmArr.size(), pipeLength);
    }

    public record Slice(float km, float v1, float v2){}

}
