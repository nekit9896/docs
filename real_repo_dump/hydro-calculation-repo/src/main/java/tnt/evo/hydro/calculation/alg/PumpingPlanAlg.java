package tnt.evo.hydro.calculation.alg;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NumericNode;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.data.util.Pair;
import tnt.evo.hydro.calculation.utils.UnitConversion;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.api.err.TagNotFoundException;

import static tnt.evo.hydro.calculation.structure.KipParameters.KipStructure.*;
import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.*;

@Slf4j
public class PumpingPlanAlg extends BaseAlgorithm {

    private static ZoneId zoneId = ZoneId.of("UTC+3");
    private ObjectMapper objectMapper = new ObjectMapper();

    private final ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor();
    private static Map<String, Map< Pair<ZonedDateTime, ZonedDateTime>, Map<String, JsonNode>>> luPlans = new ConcurrentHashMap<>();
    private static Map<String, String> kipArmtId2Name = new ConcurrentHashMap<>();
    public PumpingPlanAlg(Evo evo) {
        super(evo);
        knownExecutors.add(ticker);
    }

    public Set<Pair<ZonedDateTime, ZonedDateTime>> getPlanIntervals() {
        return Set.of();
    }
    public Collection<Map<String, JsonNode>> getPlanItems() {
        return Set.of();
    }

    private void printPlan(String luName) {
        var plan = luPlans.get(luName);
        log.info("Для {} план значений на {} интервалов\n{}", luName, plan.size(), plan.entrySet().stream().map(e -> e.toString()).collect(Collectors.joining("\n")));
    }
    @Override
    protected void calc() {

        initCallBackFn(this::updatePlans,
                List.of(LU_TYPE),
                List.of(LU_ARMT_PUMPPLAN, LU_ARMT_PIPEPRESS),
                List.of(),
                List.of()
        );

        initCallBackFn(this::updatePlansByKipEvent,
                List.of(KIP_TYPE),
                List.of(KIP_ARMTID),
                List.of(),
                List.of()
        );

        long initialDelayMillis = nextMinuteDelayMillis();
        log.debug("Следующая минута случится через {}мс, т.е. через {} секунд", initialDelayMillis, (initialDelayMillis/1000));
        ticker.scheduleAtFixedRate(this::tickPlan, initialDelayMillis, 60 * 1000, TimeUnit.MILLISECONDS);
    }

    private void updatePlansByKipEvent(List<TagValue> tagValues) {
        getUniqueParentObjects(tagValues).forEach(luName -> updatePlanForLu(luName));
    }

    private long nextMinuteDelayMillis() {
        var futureMinute = getWallclock().truncatedTo(ChronoUnit.MINUTES).plusSeconds(60);
        var initialDelay = futureMinute.toEpochMilli() -  getWallclock().toEpochMilli();
        return initialDelay;
    }

    private void tickPlan() {
        var curDateTime = getWallclock().atZone(zoneId);
        luPlans.forEach((luName, luPlan) -> {
            log.trace("Обработка расписания {} на {} пунктов для времени {}", luName, luPlan.size(), curDateTime);
            var keysToDrop = luPlan.keySet().stream()
                    .filter(p -> curDateTime.compareTo(p.getSecond()) > 0)
                    .toList();
            var keysToUse = luPlan.keySet().stream()
                    .filter(p -> p.getFirst().compareTo(curDateTime) <= 0 && curDateTime.compareTo(p.getSecond()) < 0)
                    .toList();
            if (!keysToDrop.isEmpty()) {
                log.debug("Интервалы просроченные:\n{}", keysToDrop);
            }
            if (!keysToUse.isEmpty()) {
                log.debug("Интервалы для сейчас:\n{}", keysToUse);
            }

            var tagsToReset = new HashSet<String>();
            tagsToReset.add(luName + LU_SCHEDULEREGIMNAME);
            getKipFromLu(luName).forEach(kip -> {
                tagsToReset.add(kip + KIP_ROSCHEDULE);
                tagsToReset.add(kip + KIP_PRESSSCHEDULE);
            });


            AtomicBoolean updateHappened = new AtomicBoolean(false);
            keysToUse.forEach(k -> {
                AtomicBoolean errorsHappend = new AtomicBoolean(false);
                try {
                    var data = luPlan.get(k);
                    data.forEach((tagname, value) -> {
                        try {
                            var tag = evo.findTag(tagname);
                            var convertedValue = switch (tag.getValueType()) {
                                case BOOL -> value.asBoolean();
                                case INT -> value.asInt();
                                case LONG -> value.asLong();
                                case FLOAT ->  Double.valueOf(value.asDouble()).floatValue();
                                case DOUBLE -> value.asDouble();
                                default -> value.asText();
                            };
                            log.trace("Setting {}={}", tagname, convertedValue);
                            updateLastValueAndInvalid(tagname);
                            updateHappened.set( setValue(tagname, convertedValue) | updateHappened.get());
                            tagsToReset.remove(tagname);
                        } catch (Exception e) {
                            errorsHappend.set(true);
                            log.error("Не удалось применить план при попытке установить для {} значение {}: {}", tagname, value, e.getMessage(), e);
                        }
                    });
                } catch (Exception e) {
                    errorsHappend.set(true);
                    log.error("Не удалось применить план: {}", e.getMessage(), e);
                }
                if (!errorsHappend.get()) {
                    if (updateHappened.get()) {
                        log.info("Записали плановые значения для интервала {}", k);
                    } else {
                        log.debug("В системе уже были актуальные значения для интервала {}", k);
                    }
                }
            });

            tagsToReset.forEach(tagname -> {
                try {
                    var tag = evo.findTag(tagname);
                    var emptyValue = switch (tag.getValueType()) {
                        case BOOL -> false;
                        case INT, LONG -> 0;
                        case FLOAT -> Float.NaN;
                        case DOUBLE -> Double.NaN;
                        default -> "";
                    };
                    log.trace("Setting (resetting) {}={}", tagname, emptyValue);
                    updateLastValueAndInvalid(tagname);
                    setValueAndInvalid(tagname, emptyValue, true);
                } catch (Exception e) {
                    log.error("Не удалось сбросить значение для {}: {}", tagname, e.getMessage(), e);
                }
            });
            keysToDrop.forEach(luPlan::remove);
        });
    }


    private void updatePlans(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(luName -> {
            updatePlanForLu(luName);
        });
    }

    private void updatePlanForLu(String luName) {
        try {
            var currentDateTime = getWallclock().atZone(zoneId);
            var luPlan = new HashMap< Pair<ZonedDateTime, ZonedDateTime>, Map<String, JsonNode>>();
            var pumpPlan  = getStringValueOrNull(luName + LU_ARMT_PUMPPLAN);
            var pipePress = getStringValueOrNull(luName + LU_ARMT_PIPEPRESS);
            if (pumpPlan != null && pipePress != null) {
                var kipsInLu = getKipFromLu(luName);
                kipsInLu.forEach(kip -> {
                    try {
                        var armtId = getStringValueOrNull(kip + KIP_ARMTID);
                        if (armtId != null && !armtId.isBlank()) {
                            kipArmtId2Name.put(armtId.trim(), kip);
                        }
                    } catch (TagNotFoundException ignored){
                    }
                });

                Map<String, JsonNode> regimesById = getRegimesData(pipePress);
                var  pumpPlanAsJson = objectMapper.readTree(pumpPlan);
                var planGraphNode = pumpPlanAsJson.get("PlanGraph");
                var prNode = planGraphNode.get("pr");
                var  yearNum = prNode.get("Year").asInt();
                var monthNum = prNode.get("Month").asInt();
                var daysArray = (ArrayNode) planGraphNode.get("days");
                daysArray.forEach(dayNode -> {
                    int dayNum = dayNode.get("DayId").asInt();
                    var regimsArray = (ArrayNode) dayNode.get("regims");
                    regimsArray.forEach(regim -> {
                        double hourStartNum = regim.get("TimeBegin").asDouble();
                        double hourTillNum = regim.get("TimeEnd").asDouble();
                        int hourStartInt = (int) hourStartNum;
                        int hourTillInt = (int) hourTillNum;
                        var hourStartFraction = hourStartNum % 1;
                        var hourTillFraction = hourTillNum % 1;
                        long minutesStartInt = Math.round(hourStartFraction * 60);
                        long minutesTillInt = Math.round(hourTillFraction * 60);

                        var date = LocalDate.of(yearNum, Month.of(monthNum), dayNum);
                        var dateTimeStart = LocalDateTime.of(date, LocalTime.of(0, 0)).plusHours(hourStartInt).plusMinutes(minutesStartInt).atZone(zoneId);
                        var dateTimeTill = LocalDateTime.of(date, LocalTime.of(0, 0)).plusHours(hourTillInt).plusMinutes(minutesTillInt).atZone(zoneId);

                        if (currentDateTime.compareTo(dateTimeTill) <= 0) {
                            log.debug("Интервал c {} по {} актуален на момент {}", dateTimeStart, dateTimeTill, currentDateTime);
                            var regimId = regim.get("RegimeId").asText();
                            var planItemKey = Pair.of(dateTimeStart, dateTimeTill);
                            var planItem = luPlan.computeIfAbsent(planItemKey, k -> new HashMap<>());

                            var regimData = regimesById.get(regimId);
                            if (regimData != null) {
                                var regimName = regimData.get("Name");
                                if (regimName != null) {
                                    planItem.put(luName + LU_SCHEDULEREGIMNAME, regimName);
                                }

                                // Regimes.Regim.Density - записать в тег [KIP].TI.RoSchedule для данного ТУ
                                var density = regimData.get("Density");
                                if (density != null) {
                                    kipsInLu.forEach(kip -> planItem.put(kip + KIP_ROSCHEDULE, density));
                                }
                                // Разложить значения Regimes.Regim.PressureSensors.Pressure в теги [KIP].TI.PressSchedule
                                var sensorsArray = (ArrayNode) regimData.get("PressureSensors");
                                if (sensorsArray != null) {
                                    sensorsArray.forEach(sensor -> {
                                        var sId = sensor.get("Id");
                                        var sPressure = sensor.get("Pressure");
                                        if (sId != null && sPressure != null) {
                                            // Для определения в какой KIP записывать, в теге [KIP].ARMTid записано значение id
                                            var targetKip = kipArmtId2Name.get(sId.asText());
                                            if (targetKip != null) {
                                                JsonNode convertedValue = JsonNodeFactory.instance.numberNode(
                                                        UnitConversion.pressureKgsToMpa(sPressure.asDouble()));
                                                planItem.put(targetKip + KIP_PRESSSCHEDULE, convertedValue);
                                            }
                                        }
                                    });
                                }
                                //Разложить значения Regimes.Regim.PumpStations.InPressure и Regimes.Regim.PumpStations.OutPressure в теги [KIP].TI.PressSchedule.
                                var pumpsArray = (ArrayNode) regimData.get("PumpStations");
                                if (pumpsArray != null) {
                                    pumpsArray.forEach(pump -> {
                                        var pId = pump.get("Id");
                                        var inPressure = pump.get("InPressure");
                                        var outPressure = pump.get("OutPressure");
                                        if (pId != null) {
                                            if (inPressure != null) {
                                                var targetKip = kipArmtId2Name.get(pId.asText() + ".InPressure");
                                                if (targetKip != null) {
                                                    JsonNode convertedValue = JsonNodeFactory.instance.numberNode(
                                                            UnitConversion.pressureKgsToMpa(inPressure.asDouble()));
                                                    planItem.put(targetKip + KIP_PRESSSCHEDULE, convertedValue);
                                                }
                                            }
                                            if (outPressure != null) {
                                                var targetKip = kipArmtId2Name.get(pId.asText() + ".OutPressure");
                                                if (targetKip != null) {
                                                    JsonNode convertedValue = JsonNodeFactory.instance.numberNode(
                                                            UnitConversion.pressureKgsToMpa(outPressure.asDouble()));
                                                    planItem.put(targetKip + KIP_PRESSSCHEDULE, convertedValue);
                                                }
                                            }
                                        }
                                    });
                                }
                            }
                        } else {
                            log.debug("Интервал c {} по {} НЕ актуален на момент {}", dateTimeStart, dateTimeTill, currentDateTime);
                        }
                    });
                });
            }
            luPlans.put(luName, luPlan);
            printPlan(luName);
        } catch (Exception e) {
            log.error("Не удалось разобрать обновление плановых данных для {}: {}", luName, e.getMessage(), e);
        }
    }

    private @NotNull HashMap<String, JsonNode> getRegimesData(String pipePress) throws JsonProcessingException {
        var pipePressAsJson = objectMapper.readTree(pipePress);
        var regimesById = new HashMap<String, JsonNode>();
        var regimesPipe = (ArrayNode) pipePressAsJson.get("Regimes");
        regimesPipe.forEach(regim -> {
            var nestedNode = regim.get("Regim");
            regimesById.put(nestedNode.get("Id").asText(), nestedNode);
        });
        return regimesById;
    }

}
