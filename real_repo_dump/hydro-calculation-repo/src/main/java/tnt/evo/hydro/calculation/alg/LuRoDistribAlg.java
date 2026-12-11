package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.structure.PltmParameters.PltmStructure;
import tnt.evo.hydro.calculation.structure.KipParameters.KipStructure;
import tnt.evo.hydro.calculation.structure.SgluParameters.SgluStructure;
import tnt.evo.hydro.calculation.structure.LuParameters.LuStructure;
import tnt.evo.hydro.calculation.structure.UrParameters.UrStructure;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
/*
 * HYDRO-224 Расчет распределения плотности по технологическому участку
 */
public class LuRoDistribAlg extends BaseAlgorithm {
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
    MtProps props;
    private final Set<String> dataLuList = new HashSet<>();
    private final ConcurrentHashMap<String, List<Float>> dataRoDistrib = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<Float>> dataKmDistrib = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataEndKm = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataBeginKm = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataDensDef = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataDensLimit = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> dataDensTime = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> dataPrevCalcTime = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Sglu> dataSglu = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Set<String>> dataLuSglus = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataQvmom = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataQvmomKm = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataRo = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Float> dataRoKm = new ConcurrentHashMap<>();

    public LuRoDistribAlg(Evo evo, MtProps mtProps) {
        super(evo);
        this.props = mtProps;
        knownExecutors.add(scheduledExecutorService);
    }

    @Override
    protected void calc() {
        HashSet<String> mtNames = getMtNames(props.getScope());
        log.info("Обработаем Линейные Участки в Магистральных Трубопроводах {}", mtNames);
        mtNames.forEach(this::processAllNestedAt);
        initSubscribe();
    }

    public void processAllNestedAt(String parentObjectName) {
        if (evo.objectExists(parentObjectName)) {
            List<String> nestedObjectNameList = evo.getObjectChildren(parentObjectName);
            log.info("Внутри {} содержатся {}", parentObjectName, nestedObjectNameList);
            nestedObjectNameList.forEach(tag -> {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(LU_TYPE)) {
                    processLu(tag);
                } else {
                    log.debug("{} не принадлежит типу объектов {}",
                            tag,
                            LU_TYPE);
                }
            });
        }
    }

    private void processLu(String luName) {
        try {
            Tag tagLuKm = evo.findTag(luName + LuStructure.LU_KM);
            Tag tagDensTime = evo.findTag(luName + LuStructure.LU_DENSTIME);
            Tag tagDensdef = evo.findTag(luName + LuStructure.LU_DENSDEF);
            Tag tagDensLimit = evo.findTag(luName + LuStructure.LU_DENSLIMIT);
            Tag tagRoDistrib = evo.findTag(luName + LuStructure.LU_RODISTRIB);


            knownSubscriptions.add(evo.tagSubscribe(l -> calcLuParamsCB(l,
                            tagLuKm, tagDensTime, tagDensdef, tagDensLimit, tagRoDistrib, luName),
                    true,
                    Set.of(tagLuKm, tagDensTime, tagDensdef, tagDensLimit), 1000));
            dataLuSglus.put(luName, new HashSet());

            dataPrevCalcTime.put(luName, getWallclock().toEpochMilli());

            Tag tagRoDistManual = evo.findTag(luName + LuStructure.LU_RODISTRIBMANUAL);
            knownSubscriptions.add(evo.tagSubscribe(l -> controlEnterManualCB(l,
                            tagRoDistManual, luName),
                    false,
                    Set.of(tagRoDistManual), 1000));
        } catch (Exception e) {
            log.error("Не удалось оформить подписку на расчет параметров ЛУ {}, {}, {}, {}, {}, {}, {}, {}",
                    luName,
                    LuStructure.LU_KM,
                    LuStructure.LU_DENSTIME,
                    LuStructure.LU_DENSDEF,
                    LuStructure.LU_DENSLIMIT,
                    LuStructure.LU_RODISTRIB,
                    LuStructure.LU_RODISTRIBMANUAL,
                    e.getMessage());
        }
    }

    private void calcLuParamsCB(List<TagValue> tagValuesIgnored,
                                Tag tagLuKm,
                                Tag tagDensTime,
                                Tag tagDensdef,
                                Tag tagDensLimit,
                                Tag tagRoDistrib,
                                String luName) {
        try {
            List<Float> kmList = evo.tagGet(tagLuKm).getValue();
            if (kmList.size() != 0) {
                dataEndKm.put(luName, Collections.max(kmList));
                dataBeginKm.put(luName, Collections.min(kmList));
            } else {
                log.error("Не заданы километровые отметки ЛУ {}, {} расчет напора производиться не будет",
                        luName,
                        tagLuKm.getTagName());
                removeDataLuList(luName);
                return;
            }

            long densTime;
            Integer time = evo.tagGet(tagDensTime).getValue();
            if (time < 1) {
                time = 1;
                log.info("Интервал времени для перерасчета положения партий нефти слишком короткий задана 1 сек {}, {}",
                        luName,
                        tagDensTime.getTagName());
            }
            densTime = time.longValue() * 1000L;

            dataDensTime.put(luName, densTime);

            dataDensDef.put(luName, evo.tagGet(tagDensdef).getValue());
            dataDensLimit.put(luName, evo.tagGet(tagDensLimit).getValue());

            List<String> roDistridList = evo.tagGet(tagRoDistrib).getValue();
            initDataDistrib(luName, roDistridList);

            addDataLuList(luName);
        } catch (Exception e) {
            log.error("Не смогли расчитать параметры по ЛУ : {}, {} распределение плотности не будет расчитано",
                    luName,
                    e.getMessage());
            removeDataLuList(luName);
        }
    }

    private void controlEnterManualCB(List<TagValue> tagValuesIgnored,
                                      Tag tagRoDistManual,
                                      String luName) {
        try {

            List<String> roDistridListManual = evo.tagGet(tagRoDistManual).getValue();
            initDataDistrib(luName, roDistridListManual);
        } catch (Exception e) {
            log.error("Не смогли применить распределение плотности введенное вручную ЛУ : {}, {}",
                    luName,
                    e.getMessage());
        }
    }

    private void initDataDistrib(String luName, List<String> roDistridList) {
        dataKmDistrib.put(luName, new ArrayList<>());
        dataRoDistrib.put(luName, new ArrayList<>());
        if (roDistridList != null && !roDistridList.isEmpty()) {
            for (int i = 0; i < roDistridList.size(); i++) {
                String params[] = roDistridList.get(i).split(",");
                if (params.length == 3) {
                    Float leftKm = Float.valueOf(params[0]);
                    Float rigthKm = Float.valueOf(params[1]);
                    Float ro = Float.valueOf(params[2]);
                    if (leftKm.isNaN() || rigthKm.isNaN() || ro.isNaN())
                        if (i == 0) {
                            dataKmDistrib.get(luName).add(leftKm);
                            dataRoDistrib.get(luName).add(ro);
                        }
                    if (rigthKm > dataEndKm.get(luName))
                        rigthKm = dataEndKm.get(luName);
                    dataKmDistrib.get(luName).add(rigthKm);
                    dataRoDistrib.get(luName).add(ro);
                }
            }
        }
        if (dataKmDistrib.get(luName).size() == 0) {
            dataKmDistrib.get(luName).add(dataBeginKm.get(luName));
            dataRoDistrib.get(luName).add(dataDensDef.get(luName));
            dataKmDistrib.get(luName).add(dataEndKm.get(luName));
            dataRoDistrib.get(luName).add(dataDensDef.get(luName));
        }
        if (dataKmDistrib.get(luName).get(0) > dataBeginKm.get(luName)) {
            dataKmDistrib.get(luName).add(0, dataBeginKm.get(luName));
            dataRoDistrib.get(luName).add(0, dataDensDef.get(luName));
        }
        if (dataKmDistrib.get(luName).get(dataKmDistrib.get(luName).size() - 1) < dataEndKm.get(luName)) {
            dataKmDistrib.get(luName).add(dataEndKm.get(luName));
            dataRoDistrib.get(luName).add(dataDensDef.get(luName));
        }
    }

    synchronized void addDataLuList(String luName) {
        this.dataLuList.add(luName);
    }

    synchronized void removeDataLuList(String luName) {
        this.dataLuList.remove(luName);
    }

    synchronized Set<String> getDataLuList() {
        return this.dataLuList;
    }

    private void initSubscribe() {
        initSubscribeLu();
        initSubscribeSglu();
        initSubscribeUr();
        initSubscribePltm();
        initSubscribeKip();
        initScheduledExecutorService();
    }

    private void initSubscribeLu() {
        initCallBackFn(null,
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST,
                List.of(LU_TYPE),
                List.of(LuStructure.LU_RODISTRIB));
    }

    private void initSubscribeSglu() {
        initCallBackFn(this::calcSgLuParamsCB,
                List.of(SGLU_TYPE),
                List.of(SgluStructure.SGLU_VISIBLE,
                        SgluStructure.SGLU_DIAMETER,
                        SgluStructure.SGLU_PARTUR,
                        SgluStructure.SGLU_PARTPLTM,
                        SgluStructure.SGLU_KM),
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST);

    }

    private void initSubscribeUr() {
        initCallBackFn(this::calcUrParamsCB,
                List.of(UR_TYPE),
                List.of(UrStructure.UR_QVMOM,
                        UrStructure.UR_QVMOMMANUAL,
                        UrStructure.UR_DISABLE,
                        UrStructure.UR_MANUAL,
                        UrStructure.UR_KM),
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST);

    }

    private void initSubscribePltm() {
        initCallBackFn(this::calcPltmParamsCB,
                List.of(PLTM_TYPE),
                List.of(PltmStructure.PLTM_RO,
                        PltmStructure.PLTM_ROMANUAL,
                        PltmStructure.PLTM_DISABLE,
                        PltmStructure.PLTM_ISMANUAL,
                        PltmStructure.PLTM_KM),
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST);

    }

    private void initSubscribeKip() {
        initCallBackFn(null,
                Collections.EMPTY_LIST,
                Collections.EMPTY_LIST,
                List.of(KIP_TYPE),
                List.of(KipStructure.KIP_RO));
    }

    private void initScheduledExecutorService() {
        scheduledExecutorService.scheduleWithFixedDelay(this::calcRoDistrib,
                2000,
                1000,
                TimeUnit.MILLISECONDS);
    }

    private class Sglu {
        private final String sdLuTagName;
        private float diameter;
        private float kmBegin;
        private boolean visible;
        private List<String> pltmsList;
        private List<String> urList;


        Sglu(String sdLuTagName) {
            this.sdLuTagName = sdLuTagName;
        }
    }

    private void calcSgLuParamsCB(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(tagNameSgLu -> {
            boolean visible = getValue(tagNameSgLu + SgluStructure.SGLU_VISIBLE, Boolean.class);
            int diameter = getValue(tagNameSgLu + SgluStructure.SGLU_DIAMETER, Integer.class);
            if (diameter < 0) {
                log.error("Диаметр для сегмента не может быть отрицательным сегмент будет считаться невидимым: {}, {}",
                        tagNameSgLu,
                        SgluStructure.SGLU_DIAMETER);
                visible = false;
            }

            float km = getValue(tagNameSgLu + SgluStructure.SGLU_KM, Float.class);

            List<String> pltmsList = getValue(tagNameSgLu + SgluStructure.SGLU_PARTPLTM, List.class);
            List<String> urList = getValue(tagNameSgLu + SgluStructure.SGLU_PARTUR, List.class);

            if (!dataSglu.containsKey(tagNameSgLu)) {
                Sglu sglu = new Sglu(tagNameSgLu);
                dataSglu.put(tagNameSgLu, sglu);
            }

            Sglu sglu = dataSglu.get(tagNameSgLu);
            sglu.visible = visible;
            sglu.diameter = diameter;
            sglu.urList = urList;
            sglu.pltmsList = pltmsList;
            sglu.kmBegin = km;

            String luName = evo.getObjectParent(tagNameSgLu);
            if (dataLuSglus.containsKey(luName)) {
                dataLuSglus.get(luName).add(tagNameSgLu);
            }
        });

    }

    private void calcUrParamsCB(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(tagNameUr -> {

            float qvmom;
            boolean disable = getValue(tagNameUr + UrStructure.UR_DISABLE, Boolean.class);
            if (!disable) {
                boolean manual = getValue(tagNameUr + UrStructure.UR_MANUAL, Boolean.class);
                if (!manual) {
                    qvmom = getValue(tagNameUr + UrStructure.UR_QVMOM, Float.class);
                } else {
                    qvmom = getValue(tagNameUr + UrStructure.UR_QVMOMMANUAL, Float.class);
                }
            } else {
                qvmom = -1;
            }
            float km = getValue(tagNameUr + UrStructure.UR_KM, Float.class);
            dataQvmom.put(tagNameUr, qvmom);
            dataQvmomKm.put(tagNameUr, km);
        });
    }

    private void calcPltmParamsCB(List<TagValue> tagValues) {
        var objNames = getUniqueObjects(tagValues);
        objNames.forEach(pltmName -> {
            Float ro = null;
            Boolean disable = getBooleanValueOrNull(pltmName + PltmStructure.PLTM_DISABLE);
            if (disable == null || !disable) {
                var tagValueToUse = getTagValue(
                        pltmName + PltmStructure.PLTM_RO,
                        pltmName + PltmStructure.PLTM_ROMANUAL,
                        pltmName + PltmStructure.PLTM_ISMANUAL);
                ro = getFiniteValueOrNull(tagValueToUse);
                setValue(pltmName + PltmStructure.PLTM_ALMROINVALID, ro == null);
            } else {
                setValue(pltmName + PltmStructure.PLTM_ALMROINVALID, false);
            }
            if (ro == null) {
                ro = -1f;
            }
            float km = getValue(pltmName + PltmStructure.PLTM_KM, Float.class);

            var luName = evo.getObjectParent(pltmName);
            var lastRo =  dataRo.get(pltmName);
            if (lastRo == null || Math.abs(lastRo - ro) > dataDensLimit.getOrDefault(luName, 0.01f)) {
                dataRo.put(pltmName, ro);
                dataRoKm.put(pltmName, km);
            }
        });
    }

    private void calcRoDistrib() {
        for (String luName : getDataLuList()) {
            try {
                long dTime = dataDensTime.get(luName);
                long currTime = getWallclock().toEpochMilli();
                long prevTime = dataPrevCalcTime.get(luName);
                if (currTime - prevTime < dTime)
                    continue;

                dTime = dTime / 1000L;
                dataPrevCalcTime.put(luName, currTime);

                Set<String> sglus = dataLuSglus.get(luName);
                Map<Float, Boolean> orMap = new HashMap<>();
                NavigableSet<Float> kmSglulist = new TreeSet<>();

                List<Float> speedList = new ArrayList<>();
                List<Float> speedKmList = new ArrayList<>();
                List<Float> roBorders = new ArrayList<>();
                List<Float> roValueBorders = new ArrayList<>();
                List<Integer> roIndexBorders = new ArrayList<>();
                Float rigthBorder = dataEndKm.get(luName);
                for (String sgluId : sglus) {
                    Sglu sglu = dataSglu.get(sgluId);
                    float kmBegin = sglu.kmBegin;
                    boolean visible = sglu.visible;
                    orMap.put(kmBegin, orMap.getOrDefault(kmBegin, false) || visible);
                    kmSglulist.add(kmBegin);
                    float target = dataEndKm.get(luName);
                    for (Map.Entry<Float, Boolean> entry : orMap.entrySet()) {
                        if (entry.getValue() == false && entry.getKey() < target) {
                            target = entry.getKey();
                        }
                    }

                    rigthBorder = kmSglulist.higher(target);
                    if (rigthBorder == null)
                        rigthBorder = dataEndKm.get(luName);

                    if (sglu.visible) {
                        List<String> urList = sglu.urList;
                        for (String urName : urList) {
                            Float qvmom = dataQvmom.get(urName);
                            Float qvmomkm = dataQvmomKm.get(urName);
                            if (qvmom == null || qvmomkm == null)
                                continue;
                            if (qvmom > 0) {
                                float spped = (float) (((qvmom / 3600) * 4) / (Math.PI * Math.pow((sglu.diameter / 1000), 2)));
                                spped = spped / 1000;
                                speedList.add(spped);
                                speedKmList.add(qvmomkm);
                            }
                        }
                        List<String> pltmsList = sglu.pltmsList;
                        for (String pltmName : pltmsList) {
                            Float ro = dataRo.get(pltmName);
                            Float roKm = dataRoKm.get(pltmName);

                            if (roKm == null || ro == null) {
                                continue;
                            }
                            if (ro < MIN_DENSITY)
                                continue;

                            List<Integer> indexsCurrRo = getBorderIndex(dataKmDistrib.get(luName), roKm);
                            int index = indexsCurrRo.get(indexsCurrRo.size() - 1);
                            float roDist = dataRoDistrib.get(luName).get(index);
                            if (Math.abs(ro - roDist) > dataDensLimit.get(luName)) {
                                roBorders.add(roKm);
                                roValueBorders.add(ro);
                            }
                        }
                    }
                }

                // Создаем вспомогательный список индексов
                List<Integer> indices = new ArrayList<>();
                for (int i = 0; i < speedKmList.size(); i++) {
                    indices.add(i);
                }

                indices.sort(Comparator.comparing(speedKmList::get));

                // Создаем новые списки с отсортированными элементами
                List<Float> sortedList1 = new ArrayList<>();
                List<Float> sortedList2 = new ArrayList<>();

                for (int i : indices) {
                    sortedList1.add(speedKmList.get(i));
                    sortedList2.add(speedList.get(i));
                }

                // Копируем обратно в оригинальные списки, если нужно
                speedKmList.clear();
                speedKmList.addAll(sortedList1);
                speedList.clear();
                speedList.addAll(sortedList2);

                indices.clear();
                for (int i = 0; i < roBorders.size(); i++) {
                    indices.add(i);
                }
                indices.sort(Comparator.comparing(roBorders::get));
                sortedList1.clear();
                sortedList2.clear();
                for (int i : indices) {
                    sortedList1.add(roBorders.get(i));
                    sortedList2.add(roValueBorders.get(i));
                }

                // Копируем обратно в оригинальные списки, если нужно
                roBorders.clear();
                roBorders.addAll(sortedList1);

                roValueBorders.clear();
                roValueBorders.addAll(sortedList2);

                for (int i = 0; i < roBorders.size(); i++) {
                    float roKm = roBorders.get(i);
                    float ro = roValueBorders.get(i);
                    int indexRo = dataKmDistrib.get(luName).indexOf(roKm);
                    if (indexRo < 0) {
                        int sizeKmRoList = dataKmDistrib.get(luName).size() - 1;
                        while (indexRo <= sizeKmRoList) {
                            int midIndex = (indexRo + sizeKmRoList) / 2;

                            float midVal = dataKmDistrib.get(luName).get(midIndex);
                            if (midVal == roKm) {
                                indexRo = midIndex;
                                break;
                            } else if (midVal < roKm) {
                                indexRo = midIndex + 1;
                            } else {
                                sizeKmRoList = midIndex - 1;
                            }
                            if (sizeKmRoList < 0) {
                                indexRo = 0;
                                break;
                            }
                        }
                    } else {
                        int count = Collections.frequency(dataKmDistrib.get(luName), roKm);
                        indexRo += count;
                    }

                    dataKmDistrib.get(luName).add(indexRo, roKm);
                    dataRoDistrib.get(luName).add(indexRo, ro);
                    roIndexBorders.add(indexRo);
                }
                float prevKm = rigthBorder;
                for (int i = dataRoDistrib.get(luName).size() - 1; i >= 0; i--) {
                    float kmRo0 = dataKmDistrib.get(luName).get(i);
                    if (kmRo0 > rigthBorder)
                        continue;

                    List<Integer> indexSpead = getBorderIndex(speedKmList, kmRo0);
                    int count = indexSpead.size();
                    float speedRo = 0;
                    if (count > 0) {
                        for (int j = 0; j < count; j++) {
                            speedRo += speedList.get(indexSpead.get(j));
                        }
                        speedRo = speedRo / count;
                    }
                    float kmRoNew = kmRo0 + speedRo * dTime;

                    if (kmRoNew > prevKm)
                        kmRoNew = prevKm;

                    int indexRigthRo = -1;
                    for (int index : roIndexBorders) {
                        if (index > i) {
                            if (indexRigthRo == -1 || index < indexRigthRo) {
                                indexRigthRo = index;
                            }
                        }
                    }

                    if (indexRigthRo > 0) {
                        if (kmRoNew > roBorders.get(roIndexBorders.indexOf(indexRigthRo))) {
                            kmRoNew = roBorders.get(roIndexBorders.indexOf(indexRigthRo));
                        }
                    }

                    if (kmRoNew > rigthBorder) {
                        kmRoNew = rigthBorder;
                    }

                    dataKmDistrib.get(luName).set(i, kmRoNew);
                    prevKm = kmRoNew;
                }
                for (int i = 0; i < roIndexBorders.size(); i++) {
                    int indBord = roIndexBorders.get(i);
                    float km = roBorders.get(i);
                    indBord--;
                    if (indBord > -1) {
                        dataKmDistrib.get(luName).set(indBord, km);
                    }
                }

                for (int i = 0; i < dataKmDistrib.get(luName).size() - 1; i++) {
                    float km1 = dataKmDistrib.get(luName).get(i);
                    float km2 = dataKmDistrib.get(luName).get(i + 1);
                    if (km1 == km2) {
                        dataRoDistrib.get(luName).remove(i + 1);
                        dataKmDistrib.get(luName).remove(i + 1);
                        i--;
                    }
                }

                for (int i = 0; i < dataRoDistrib.get(luName).size() - 1; i++) {
                    float ro1 = dataRoDistrib.get(luName).get(i);
                    float ro2 = dataRoDistrib.get(luName).get(i + 1);
                    if (ro1 == ro2) {
                        dataRoDistrib.get(luName).remove(i);
                        dataKmDistrib.get(luName).remove(i);
                        i--;
                    }
                }
                List<String> roDistridList = new ArrayList<>();
                for (int i = 0; i < dataKmDistrib.get(luName).size() - 1; i++) {
                    float km1 = dataKmDistrib.get(luName).get(i);
                    float km2 = dataKmDistrib.get(luName).get(i + 1);
                    float ro = dataRoDistrib.get(luName).get(i + 1);
                    if (i == 0 && km1 > dataBeginKm.get(luName)) {
                        roDistridList.add(dataBeginKm.get(luName) + "," + km1 + "," + dataRoDistrib.get(luName).get(i));
                    }
                    roDistridList.add(km1 + "," + km2 + "," + ro);
                }

                if (dataKmDistrib.get(luName).size() == 1) {
                    roDistridList.add(dataBeginKm.get(luName) + "," + dataKmDistrib.get(luName).get(0) + "," + dataRoDistrib.get(luName).get(0));
                }

                setValue(luName + LuStructure.LU_RODISTRIB, roDistridList);

                List<String> nestedNameList = evo.getObjectChildren(luName);

                nestedNameList.forEach(tagKip -> {
                    try {
                        if (evo.findTag(tagKip + ANY_ROOT).getObjectTypeName().equals(KIP_TYPE)) {
                            float km = evo.tagGet(tagKip + KipStructure.KIP_KM).getValue();
                            List<Integer> indexs = getBorderIndex(dataKmDistrib.get(luName), km);
                            int index = indexs.get(indexs.size() - 1);
                            float ro = dataRoDistrib.get(luName).get(index);
                            setValue(tagKip + KipStructure.KIP_RO, ro);
                        }
                    } catch (TagNotFoundException ignored) {

                    }
                });
            } catch (Exception e) {
                log.error("Ошибка расчета распределения плотности {} {} ", luName, e.getMessage());
            }
        }
    }
}
