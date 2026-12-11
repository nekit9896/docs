package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import tnt.evo.hydro.calculation.structure.KipParameters;
import tnt.evo.hydro.calculation.structure.PltmParameters;
import tnt.evo.hydro.calculation.structure.SgluParameters;
import tnt.evo.hydro.calculation.structure.UrParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
/*
 * HYDRO-199 Расчёт количества отображаемых сегментов/Расчёт количества неопределённых сегментов
 */
public class KipVisibleAlg extends BaseAlgorithm {
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
    private final ConcurrentHashMap<String, Boolean> objectsKmInvalid = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Sglu> dataSglu = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Set<String>> dataLuSglus = new ConcurrentHashMap<>();

    private class Sglu {
        private final String sdLuTagName;
        private Float kmBegin;
        private Boolean visible;
        private Integer objsWithoutKm;
        private Integer priority;
        private List<String> pltmsList;
        private List<String> urList;
        private List<String> kipList;


        Sglu(String sdLuTagName) {
            this.sdLuTagName = sdLuTagName;
        }
    }

    public KipVisibleAlg(Evo evo) {
        super(evo);
        knownExecutors.add(scheduledExecutorService);
    }

    @Override
    protected void calc() {
        initSubscribe();
    }

    private void initSubscribe() {
        initSubscribeKip();
        initSubscribeSglu();
        initScheduledExecutorService();
    }

    private void initSubscribeKip() {
        initCallBackFn(this::registerIfObjectsHasValidKm,
                List.of(KIP_TYPE, UR_TYPE, PLTM_TYPE),
                List.of(KipParameters.KipStructure.KIP_KM,
                        UrParameters.UrStructure.UR_KM,
                        PltmParameters.PltmStructure.PLTM_KM),
                List.of(KIP_TYPE),
                List.of(KipParameters.KipStructure.KIP_VISIBLE)
        );
    }

    private void initSubscribeSglu() {
        initCallBackFn(this::collectSgluData,
                List.of(SGLU_TYPE),
                List.of(SgluParameters.SgluStructure.SGLU_KM,
                        SgluParameters.SgluStructure.SGLU_VISIBLE,
                        SgluParameters.SgluStructure.SGLU_PRIORITY,
                        SgluParameters.SgluStructure.SGLU_PARTKIP,
                        SgluParameters.SgluStructure.SGLU_PARTPLTM,
                        SgluParameters.SgluStructure.SGLU_PARTUR),
                List.of(SGLU_TYPE),
                List.of(SgluParameters.SgluStructure.SGLU_UNSORTED));

    }

    private void initScheduledExecutorService() {
        scheduledExecutorService.scheduleWithFixedDelay(this::calcVisibleKip,
                2000,
                1000,
                TimeUnit.MILLISECONDS);
    }

    private void registerIfObjectsHasValidKm(List<TagValue> tagValues) {
        tagValues.forEach(tagValue -> objectsKmInvalid.put(tagValue.getTag().getObjectName(), tagValue.getInvalid()));
    }

    private void collectSgluData(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(sgluName -> {
            Sglu sglu = dataSglu.computeIfAbsent(sgluName, n -> new Sglu(n));
            sglu.visible = getBooleanValueOrNull(sgluName + SgluParameters.SgluStructure.SGLU_VISIBLE);
            sglu.priority = getIntegerValueOrNull(sgluName + SgluParameters.SgluStructure.SGLU_PRIORITY);
            sglu.kmBegin = getFiniteValueOrNull(sgluName + SgluParameters.SgluStructure.SGLU_KM);
            sglu.urList = getListStringOrNull(sgluName + SgluParameters.SgluStructure.SGLU_PARTUR);
            sglu.pltmsList = getListStringOrNull(sgluName + SgluParameters.SgluStructure.SGLU_PARTPLTM);
            sglu.kipList = getListStringOrNull(sgluName + SgluParameters.SgluStructure.SGLU_PARTKIP);

            String luName = evo.getObjectParent(sgluName);
            var luSgluSet = dataLuSglus.computeIfAbsent(luName, l -> new HashSet<>());
            luSgluSet.add(sgluName);
        });
    }

    private void calcVisibleKip() {
        for (Map.Entry<String, Set<String>> entry : dataLuSglus.entrySet()) {
            try {
                Set<String> sglus = entry.getValue();
                HashMap<Float, Set<Sglu>> dataKmBeginsSglu = new HashMap<>();
                for (String sgluId : sglus) {
                    Sglu sglu = dataSglu.get(sgluId);
                    List<String> objs = new ArrayList<>();
                    if (sglu.kipList != null)
                        objs.addAll(sglu.kipList);
                    if (sglu.pltmsList != null)
                        objs.addAll(sglu.pltmsList);
                    if (sglu.urList != null)
                        objs.addAll(sglu.urList);

                    Integer withoutKmSum = objs.stream()
                            .filter(kip -> objectsKmInvalid.containsKey(kip))
                            .mapToInt(kip -> objectsKmInvalid.get(kip) ? 1 : 0)
                            .sum();

                    setValue(sglu.sdLuTagName + SgluParameters.SgluStructure.SGLU_UNSORTED, withoutKmSum);
                    sglu.objsWithoutKm = withoutKmSum;

                    if (sglu.kmBegin != null) {
                        float kmBegin = sglu.kmBegin;
                        if (!dataKmBeginsSglu.containsKey(kmBegin)) {
                            dataKmBeginsSglu.put(kmBegin, new HashSet<>());
                        }
                        dataKmBeginsSglu.get(kmBegin).add(sglu);
                    }
                }

                for (Map.Entry<Float, Set<Sglu>> kmSglu : dataKmBeginsSglu.entrySet()) {
                    Set<Sglu> sglusInLu = kmSglu.getValue();
                    Set<Sglu> sgluListNoVisible = new HashSet<>();
                    List<Integer> prioryList = new ArrayList<>();
                    List<Sglu> sgluList = new ArrayList<>();

                    for (Sglu sglu : sglusInLu) {
                        if (sglu.objsWithoutKm > 0)
                            continue;
                        if (sglu.visible != null && !sglu.visible)
                            sgluListNoVisible.add(sglu);
                        else {
                            prioryList.add(sglu.priority == null ? 0 : sglu.priority);
                            sgluList.add(sglu);
                        }
                    }

                    if (prioryList.size() > 0) {
                        int maxPriory = Collections.max(prioryList);
                        for (int i = 0; i < prioryList.size(); i++) {
                            Sglu sglu = sgluList.get(i);
                            if (maxPriory == prioryList.get(i)) {
                                setKipVisible(sglu.kipList, true);
                            } else {
                                sgluListNoVisible.add(sglu);
                            }
                        }
                    }
                    sgluListNoVisible.forEach(sglu -> {
                        setKipVisible(sglu.kipList, false);
                    });
                }
            } catch (Exception e) {
                log.error("Не получилось вычислить [KIP]{} по участку {}", KipParameters.KipStructure.KIP_VISIBLE, entry.getKey(), e);
            }
        }

    }

    private void setKipVisible(List<String> tagNames, boolean visible) {
        if (tagNames == null) {
            return;
        }
        tagNames.forEach(tagName -> {
            try {
                if (evo.findTag(tagName + ANY_ROOT).getObjectTypeName().equals(KIP_TYPE)) {
                    setValue(tagName + KipParameters.KipStructure.KIP_VISIBLE, visible);
                }
            } catch (TagNotFoundException ignored) {

            }
        });
    }
}
