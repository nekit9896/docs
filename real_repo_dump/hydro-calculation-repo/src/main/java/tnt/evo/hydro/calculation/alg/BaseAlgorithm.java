package tnt.evo.hydro.calculation.alg;

import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import tnt.evo.hydro.calculation.dto.AlgoStatus;
import tnt.evo.hydro.calculation.modelling.EvoCoreDelegated;
import tnt.evo.hydro.calculation.structure.LuParameters;
import tnt.evo.hydro.calculation.structure.MtParameters;
import tnt.evoscada.api.DataCallback;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.Query;
import tnt.evoscada.api.Subscription;
import tnt.evoscada.api.data.Attributes;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.dto.AlarmDto;
import tnt.evoscada.api.err.TagNotFoundException;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
public abstract class BaseAlgorithm {
    protected final static String MT_TYPE = "MT";
    protected final static String LU_TYPE = "LU";
    protected final static String KIP_TYPE = "KIP";
    protected final static String GRZDV_TYPE = "GRZDV";
    protected final static String SGLU_TYPE = "SGLU";
    protected final static String ZDV_TYPE = "ZDV";
    protected final static String UR_TYPE = "UR";
    protected final static String PLTM_TYPE = "PLTM";

    protected final static String ANY_ROOT = ".";

    protected static final float MIN_DENSITY = 500f;
    protected final Evo evo;

    private ConcurrentHashMap<String, Object> data = new ConcurrentHashMap<>();
    private ConcurrentHashMap<String, Boolean> dataInvalid = new ConcurrentHashMap<>();
    private ConcurrentHashMap<String, String> luName2MtReadable = new ConcurrentHashMap<>();
    protected List<Subscription> knownSubscriptions = new ArrayList<>();
    protected List<ExecutorService> knownExecutors = new ArrayList<>();
    private Instant lastClock;


    public BaseAlgorithm(Evo evo) {
        this.evo = evo;
        lastClock = getWallclock();
    }

    static protected boolean isInRange(float value, float rangeBorder1, float rangeBorder2) {
            /*
                     1 (2) 3 = внутри
                     3 (2) 1 = внутри
                     1 (0) 3 = снаружи
                     1 (4) 3 = снаружи
                     3 (0) 1 = снаружи
                     3 (4) 1 = снаружи
                     */
        if (rangeBorder1 <= rangeBorder2) {
            return rangeBorder1 <= value && value <= rangeBorder2;
        } else {
            return rangeBorder2 <= value && value <= rangeBorder1;
        }
    }

    protected static float fitInRange(float value, float rangeBorder1, float rangeBorder2) {
        if (rangeBorder1 <= rangeBorder2) {
            var result = Math.max(rangeBorder1, value);
            result = Math.min(rangeBorder2, value);
            return result;
        } else {
            var result = Math.max(rangeBorder2, value);
            result = Math.min(rangeBorder1, value);
            return result;
        }
    }

    final public AlgoStatus run() {
        String algoName = getClass().getSimpleName();
        long start = System.currentTimeMillis();
        try {
            log.info("Запуск алгоритма {}", algoName);
            calc();
            double startUpTime = (System.currentTimeMillis() - start) / 1000.0;
            log.info("Алгоритм {} запущен за {} сек.", algoName, String.format("%.2f", startUpTime));
            return new AlgoStatus(algoName, startUpTime, true, null);
        } catch (Exception e) {
            String errorMsg = e.getMessage();
            log.error("Error in {}, message: {}", algoName, errorMsg, e);
            return new AlgoStatus(algoName, (System.currentTimeMillis() - start) / 1000.0, false, errorMsg);
        }
    }


    public void destroy() {
        log.debug("Деструктор класса {}, подписок {}шт, очередей заданий {}шт",
                this.getClass().getSimpleName(), knownSubscriptions.size(), knownExecutors.size());
        knownSubscriptions.forEach(s -> {
            try {
                evo.tagUnsubscribe(s);
            } catch (Exception e) {
                log.error("Не удалось завершить подписку на теги {}", s.getTags().stream().map(Tag::getTagName).collect(
                        Collectors.toSet()), e);
            }
        });

        //Окончание приёма заданий
        knownExecutors.forEach(ExecutorService::shutdown);
        //Добиваем ждущие и выполняющиеся
        knownExecutors.forEach(e -> {
            try {
                e.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                e.shutdownNow();
            }
        });
    }

    protected abstract void calc();

    @NotNull
    protected HashSet<String> getMtNames(List<String> scope) {
        var mtNameList = evo.objectNames(".*", MT_TYPE);
        var filteredNames = new HashSet<String>();
        if (scope != null && !scope.isEmpty()) {
            mtNameList.forEach(m -> {
                if (scope.contains(m)) {
                    filteredNames.add(m);
                }
            });
        } else {
            filteredNames.addAll(mtNameList);
        }
        return filteredNames;
    }

    protected static Float calculateHead(Float pressure, Float density, Float height) {
        if (density == null) {
            density = MIN_DENSITY;
        } else {
            if (density < MIN_DENSITY) {
                density = MIN_DENSITY;
            }
        }
        if (pressure == null || height == null) {
            return null;
        }
        return Double.valueOf((pressure.doubleValue() / density.doubleValue()) * 101970 + height).floatValue();
    }


    protected static float calculateInterpolated(float coordLeft, float coordTarget, float coordRight,
                                                 float valueLeft, float valueRight) {
        if (Float.valueOf(valueLeft).compareTo(valueRight) == 0) {
            return valueLeft;
        }
        // вещественные рассчёты уводим в пространство повышенной точности, на выходе понижаем точность.
        double coordDelta = coordRight - coordLeft;
        double valueDelta = valueRight - valueLeft;
        double coordFactor = (coordTarget - coordLeft) / coordDelta;
        float valueResult = Double.valueOf(valueLeft + coordFactor * valueDelta).floatValue();
        //После рассчётов формально можем не попасть в исходный интервал из-за приблизительности типа данных, исправляем
        return fitInRange(valueResult, valueLeft, valueRight);
    }

    protected boolean setValue(String tagName, Object value) {
        return setValueAndInvalid(tagName, value, false);
    }

    protected void setDataValue(String tagName, Object value) {
        if (value != null)
            data.put(tagName, value);
    }

    protected void removeDataValue(String tagName) {
        data.remove(tagName);
    }

    protected Object getDataValue(String tagName) {
        return data.get(tagName);
    }

    protected Object getDataInvalid(String tagName) {
        return dataInvalid.get(tagName);
    }

    protected static int findClosestIndex(List<Float> list, float target) {
        if (list == null || list.isEmpty()) return -1;
        // Обработка NaN/Infinite по нужной логике. Здесь считаем NaN невалидным.
        if (Float.isNaN(target)) return -1;

        int idx = Collections.binarySearch(list, target);
        if (idx >= 0) {
            // Точное совпадение найдено — возвращаем индекс (первый из возможных равных может быть любой)
            return idx;
        }

        int insertionPoint = -idx - 1;

        // Сравниваем соседей insertionPoint-1 и insertionPoint
        int left = insertionPoint - 1;
        int right = insertionPoint;

        if (left < 0) return right < list.size() ? right : -1;
        if (right >= list.size()) return left;

        float lv = list.get(left);
        float rv = list.get(right);

        // Если элементы могут быть null/NaN — добавить проверки
        float dl = Math.abs(lv - target);
        float dr = Math.abs(rv - target);

        return (dl <= dr) ? left : right;
    }

    //метод для определения индексов между какмим точками из множества находится искомая
    protected static List<Integer> getBorderIndex(List<Float> list, float target) {
        List<Integer> borderIndexList = new ArrayList<>();
        if (list == null || list.isEmpty()) return borderIndexList;
        // Обработка NaN/Infinite по нужной логике. Здесь считаем NaN невалидным.
        if (Float.isNaN(target)) return borderIndexList;

        int idx = Collections.binarySearch(list, target);
        if (idx >= 0) {
            // Точное совпадение найдено — возвращаем индекс (первый из возможных равных может быть любой)
            borderIndexList.add(idx);
            return borderIndexList;
        }

        int insertionPoint = -idx - 1;

        // Сравниваем соседей insertionPoint-1 и insertionPoint
        int left = insertionPoint - 1;
        int right = insertionPoint;


        if (left < 0 && right < list.size()) {
            borderIndexList.add(right);
        } else if (right >= list.size()) {
            borderIndexList.add(left);
        } else {
            borderIndexList.add(left);
            borderIndexList.add(right);
        }
        return borderIndexList;
    }

    protected boolean setValueAndInvalid(String tagName, Object value, boolean invalid) {
        if (!dataInvalid.containsKey(tagName)) {
            var tagValue = evo.tagGet(tagName);
            if (tagValue != null) {
                data.put(tagName, tagValue.getValue());
                dataInvalid.put(tagName, tagValue.getInvalid());
            }
        }
        if (data.get(tagName) == null || !Objects.equals(value, data.get(tagName))
                || dataInvalid.get(tagName) == null || invalid != dataInvalid.get(tagName)) {
            evo.tagSet(tagName, value, invalid);
            data.put(tagName, value);
            dataInvalid.put(tagName, invalid);
            return true;
        }
        return false;
    }

    protected void setAlarm(String tagName,
                            String text,
                            String text0,
                            Object value,
                            String alertClassName, int sequencedId, Instant occuredAt) {
        try {
            AlarmDto alarmDto = AlarmDto.builder()
                    .tag(evo.findTag(tagName))
                    .alertClassName(alertClassName)
                    .text(text)
                    .text0(text0)
                    .value(value)
                    .timestamp(Date.from(occuredAt))
                    .seq(sequencedId)
                    .build();
            evo.makeAlarm(alarmDto);
            log.debug("Отправлен Аларм: [{} - {}] {} ", alarmDto.getTimestamp().toInstant(), alarmDto.getSeq(),  alarmDto.getText());
        } catch (Exception e) {
            log.error("Не смогли сформировать Аларм:  {}, {}",
                    tagName,
                    e.getMessage());
        }
    }



    protected String getParseableAlarmMessageForLu(String luName, String message) {
        /*
        Ожидаемая маска сообщения
        ДП.МП.ТУ.ЛУ.ТО.Текст.Установлен\снят
        В реальности будет так
        ДП - пустая строка
        МП - соответствующий событию [MT].Name (вытащить по иерархии)
        ТУ - [LU].Name
        ЛУ - [LU].Name (да, два раза одно и то же)
        ТО - Пустая строка (обычно у нас нет привязки к одному конкретному объекту ИМ)
        Текст - Текст аларма без точек
        Установлен\снят - любая непустая строка без точек. Например, ff (почему-то с пустой строкой тут парсер не отрабатывает)
         */
        var luNameReadable = getLuReadableName(luName);
        var sb = new StringBuilder(".")
                .append(getMtReadableNameForLuName(luName))
                .append(".")
                .append(luNameReadable)
                .append(".")
                .append(luNameReadable)
                .append("..")
                .append(message)
                .append(".n");
        return sb.toString();
    }

    protected String getLuReadableName(String luName) {
        String mtReadable = getStringValueOrNull(luName + LuParameters.LuStructure.LU_NAME);
        if (mtReadable != null) {
            return mtReadable;
        }
        return "";
    }
    protected String getMtReadableNameForLuName(String luName) {
        var mtName = evo.getObjectParent(luName);
        if (mtName != null) {
            String mtReadable = getStringValueOrNull(mtName + MtParameters.MT_NAME);
            if (mtReadable != null) {
                return mtReadable;
            }
        }
        return "";
    }

    protected void initCallBackFn(DataCallback<TagValue> callback,
                                  List<String> types_in,
                                  List<String> tags_in,
                                  List<String> types_out,
                                  List<String> tags_out) {
       initCallBackFn(callback, types_in, tags_in, types_out, tags_out, true);

    }
    protected void initCallBackFn(DataCallback<TagValue> callback,
                                  List<String> types_in,
                                  List<String> tags_in,
                                  List<String> types_out,
                                  List<String> tags_out,
                                  boolean triggerImmediately) {

        if (types_in.size() > 0) {
            String pattern_in = getlistToPattern(tags_in);
            var queryBuilder = Query.newBuilder().setParameterPattern(pattern_in);
            for (final var type : types_in) {
                queryBuilder.addObjectTypeName(type);
            }
            var subscription = evo.tagQuerySubscribe(callback, queryBuilder.build(), triggerImmediately, 1000);
            knownSubscriptions.add(subscription);
        }
        if (types_out.size() > 0) {
            String pattern_out = getlistToPattern(tags_out);
            var queryBuilderOut = Query.newBuilder().setParameterPattern(pattern_out);
            for (final var type : types_out) {
                queryBuilderOut.addObjectTypeName(type);
            }

            var subscription = evo.tagQuerySubscribe((this::updateLastValueAndInvalid), queryBuilderOut.build(), true, 1000);
            knownSubscriptions.add(subscription);
        }
    }

    private void updateLastValueAndInvalid(List<TagValue> tagValues) {
        tagValues.forEach(tagValue -> {
            String tagName = tagValue.getTag().getTagName();
            data.put(tagName, tagValue.getValue());
            dataInvalid.put(tagName, tagValue.getInvalid());
        });
    }

    protected void updateLastValueAndInvalid(String tagName) {
        updateLastValueAndInvalid(List.of(evo.tagGet(tagName)));
    }

    protected String getlistToPattern(final List<String> list) {
        String pattern = list.stream().map(tag -> tag.startsWith(".") ? tag.substring(1) : tag).collect(Collectors.joining("|"));
        return "(" + pattern + ")";
    }

    protected Set<String> getUniqueObjects(List<TagValue> tagValues) {
        Set<String> data = new HashSet<>();
        for (final var tagValue : tagValues) {
            data.add(tagValue.getTag().getObjectName());
        }
        return data;
    }

    public <T> T getValue(String tagName, Class<T> tClass) {
        if (!isActiveValue(tagName)) {
            return getDefaultValue(tClass);
        }
        var tagValue = evo.tagGet(tagName);
        return tagValue.getValue();
    }

    protected boolean isActiveValue(String tagName) {
        try {
            evo.findTag(tagName);
        } catch (tnt.evoscada.api.err.TagNotFoundException e) {
            log.debug("Тег {} не найден", tagName);
            return false;
        }
        return true;
    }

    private <T> T getDefaultValue(Class<T> tClass) {
        if (tClass == Boolean.class) {
            return (T) Boolean.valueOf(false);
        } else if (tClass == Integer.class) {
            return (T) Integer.valueOf(0);
        } else if (tClass == Float.class) {
            return (T) Float.valueOf(0.0f);
        } else if (tClass == Double.class) {
            return (T) Double.valueOf(0.0d);
        } else if (tClass == String.class) {
            return (T) "";
        } else if (tClass == List.class) {
            return (T) new ArrayList<>();
        } else {
            throw new RuntimeException("Используется неподдерижваемый тип данных");
        }
    }

    protected boolean getInvalid(String tagName) {
        try {
            boolean invalid = evo.tagGet(tagName).getInvalid();
            if (invalid) {
                return true;
            }
        } catch (TagNotFoundException e) {
            log.debug("Не найден тег {} при проверке на недостоверность", tagName);
        }
        return false;
    }

    protected Float getFiniteValueOrNull(TagValue tagValue) {
        if (tagValue == null) return null;
        if (tagValue.getInvalid()) return null;
        var value = (Float) tagValue.getValue();
        if (value.isNaN()) return null;
        if (value.isInfinite()) return null;
        return value;
    }

    protected Float getFiniteValueOrNull(String tagName) {
        var tagValue = evo.tagGet(tagName);
        updateLastValueAndInvalid(List.of(tagValue));
        return getFiniteValueOrNull(tagValue);
    }

    protected Float getFiniteValueOrNullIgnoreTagNotFound(String tagName) {
        try {
            return getFiniteValueOrNull(tagName);
        } catch (TagNotFoundException ignore){
            return null;
        }
    }

    protected Integer getIntegerValueOrNull(TagValue tagValue) {
        if (tagValue == null) return null;
        if (tagValue.getInvalid()) return null;
        return tagValue.getValue();
    }

    protected Integer getIntegerValueOrNull(String tagName) {
        var tagValue = evo.tagGet(tagName);
        updateLastValueAndInvalid(List.of(tagValue));
        return getIntegerValueOrNull(tagValue);
    }

    protected Integer getIntegerValueOrNullIgnoreTagNotFound(String tagName) {
        try {
            return getIntegerValueOrNull(tagName);
        } catch (TagNotFoundException ignore){
            return null;
        }
    }

    protected String getStringValueOrNull(TagValue tagValue) {
        if (tagValue == null) return null;
        if (tagValue.getInvalid()) return null;
        return tagValue.getValue();
    }

    protected String getStringValueOrNull(String tagName) {
        var tagValue = evo.tagGet(tagName);
        updateLastValueAndInvalid(List.of(tagValue));
        return getStringValueOrNull(tagValue);
    }
    protected List<String> getListStringOrNull(TagValue tagValue) {
        if (tagValue == null) return null;
        if (tagValue.getInvalid()) return null;
        return tagValue.getValue();
    }

    protected List<String> getListStringOrNull(String tagName) {
        var tagValue = evo.tagGet(tagName);
        updateLastValueAndInvalid(List.of(tagValue));
        return getListStringOrNull(tagValue);
    }


    protected Boolean getBooleanValueOrNull(TagValue tagValue) {
        if (tagValue == null) return null;
        if (tagValue.getInvalid()) return null;
        return tagValue.getValue();
    }

    protected Boolean getBooleanValueOrNull(String tagName) {
        var tagValue = evo.tagGet(tagName);
        updateLastValueAndInvalid(List.of(tagValue));
        return getBooleanValueOrNull(tagValue);
    }

    protected Set<String> getKipFromLu(String luName) {
        List<String> nestedNameList = evo.getObjectChildren(luName);
        Set<String> setKip = new HashSet<>();
        nestedNameList.forEach(tag -> {
            try {
                if (evo.findTag(tag + ANY_ROOT).getObjectTypeName().equals(KIP_TYPE)) {
                    setKip.add(tag);
                }
            } catch (TagNotFoundException ignored) {

            }
        });
        return setKip;
    }

    /**
     * Метод вызывается для множеств, в которых содержатся KIP с разных LU
     * @param luName для отсева по LU
     * @param kip2km
     * @return
     */
    protected LinkedHashMap<String, Float> getKipsSortedByKm(String luName, Map<String, Float> kip2km) {
        Set<String> kipList = getKipFromLu(luName);
        return kip2km.entrySet().stream()
                .filter(e -> kipList.contains(e.getKey()) && e.getValue() != null && e.getValue().isInfinite())
                .sorted(Comparator.comparingDouble(Map.Entry::getValue))
                .collect(LinkedHashMap::new,
                        (m, e) -> m.put(e.getKey(), e.getValue()),
                        LinkedHashMap::putAll);
    }

    protected TagValue getTagValue(Tag automaticTag, Tag manualTag, Tag isManualTag, Tag isDisabledTag) {
        var isDisabledTagValue = evo.tagGet(isDisabledTag);
        if (!isDisabledTagValue.getInvalid() && (boolean) isDisabledTagValue.getValue()) {
            return null;
        }
        return getTagValue(automaticTag, manualTag, isManualTag);
    }
    protected TagValue getTagValue(Tag automaticTag, Tag manualTag, Tag isManualTag) {
        var isManualTagValue = evo.tagGet(isManualTag);
        var isManual = !isManualTagValue.getInvalid() && (boolean) isManualTagValue.getValue();
        if (isManual) {
            return evo.tagGet(manualTag);
        } else {
            return evo.tagGet(automaticTag);
        }
    }
    protected TagValue getTagValue(String automaticTag, String manualTag, String isManualTag) {
        var isManualTagValue = evo.tagGet(isManualTag);
        var isManual = !isManualTagValue.getInvalid() && (boolean) isManualTagValue.getValue();
        if (isManual) {
            return evo.tagGet(manualTag);
        } else {
            return evo.tagGet(automaticTag);
        }
    }

    protected TagValue getTagValue(String automaticTag, String manualTag, String isManualTag, Map<String, TagValue> valuesMap) {
        var isManualTagValue = valuesMap.get(isManualTag);
        var isManual = isManualTagValue != null
                && !isManualTagValue.getInvalid()
                && (boolean) isManualTagValue.getValue();
        if (isManual) {
            return valuesMap.get(manualTag);
        } else {
            return valuesMap.get(automaticTag);
        }
    }

    public Evo getEvo() {
        return evo;
    }

    /** В контексте сессий моделирования время будет отличаться от серверного, в т.ч. может вообще не меняться */
    final protected Instant getWallclock() {
        if ( evo instanceof EvoCoreDelegated delegated) {
            return delegated.getWallclock();
        } else {
            return Instant.now();
        }
    }

    protected void tagSetWithFutureCheck(String tagName, Object value, TagValue causedTagValue) {
        var ts = causedTagValue.getTimestamp();
        var now = Date.from(getWallclock());
        if (ts.after(now)) {
            var deltaMs = ts.getTime() - now.getTime();
            log.warn("На сервере с приложением '{}' время убежало вперед на {}мс; Установим значение для {} со сдвигом в будущее",
                    causedTagValue.getService(), deltaMs, tagName);
            ts = new Date(ts.getTime() + 1);
        }
        evo.tagSet(tagName, value, false, ts);
    }

    protected boolean isAlarmsNeededForLu(String luName) {
        //HYDRO-520 + HYDRO-815
        Integer luControl = getIntegerValueOrNull(luName + LuParameters.LuStructure.LU_CONTROL);
        boolean luAlarmsNeeded = false;
        if (luControl != null && luControl == 1) {
            luAlarmsNeeded = true;
        }
        return luAlarmsNeeded;
    }

    @NotNull
    protected Set<String> getUniqueParentObjects(List<TagValue> tagValues) {
        return getUniqueObjects(tagValues).stream()
                .map(evo::getObjectParent)
                .collect(Collectors.toSet());
    }

    protected boolean isPaused() {
        var now = getWallclock();
        if (lastClock.equals(now)) {
            return true;
        } else {
            lastClock = now;
        }
        return false;
    }
}
