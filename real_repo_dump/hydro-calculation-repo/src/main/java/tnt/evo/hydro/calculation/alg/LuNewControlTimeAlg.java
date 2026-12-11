package tnt.evo.hydro.calculation.alg;

import java.time.Instant;
import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import tnt.evo.hydro.calculation.structure.KipParameters.KipStructure;
import tnt.evo.hydro.calculation.structure.LuParameters.LuStructure;
import tnt.evo.hydro.calculation.structure.SgluParameters;
import tnt.evo.hydro.calculation.structure.UrParameters;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.data.Tag;
import tnt.evoscada.api.data.TagValue;
import tnt.evoscada.manager.data.ProtoTagValueImpl;
import tnt.evoscada.manager.data.TagImpl;

@Slf4j
public class LuNewControlTimeAlg extends BaseAlgorithm {

    public LuNewControlTimeAlg(Evo evo) {
        super(evo);
    }

    @Override
    protected void calc() {
            initCallBackFn(this::calcByEvent,
                    List.of(LU_TYPE),
                    List.of(
                            LuStructure.LU_SETTIMESHIFT
                    ),
                    List.of(LU_TYPE),
                    List.of(LuStructure.LU_SETTIMESHIFT ));


    }

    private void calcByEvent(List<TagValue> tagValues) {
        getUniqueObjects(tagValues).forEach(lu -> {
            var triggerOnTagValue = evo.tagGet(lu + LuStructure.LU_SETTIMESHIFT);
            var triggerOn = getBooleanValueOrNull(triggerOnTagValue);
            if (triggerOn != null && triggerOn) {
                var tagValue = evo.tagGet(lu + LuStructure.LU_NEWCONTROLTIME);
                if (!tagValue.getInvalid()) {
                    Date newControlDate = tagValue.getValue();
                    log.info("Новое время контроля участка {}: {}", lu, newControlDate.toInstant());
                    if (newControlDate.before(Date.from(Instant.now()))) {
                        var tagsToLoad = getTagsForLu(lu);
                        var valuesMap = loadHistorySliceAtDatetime(newControlDate, tagsToLoad);
                        performTimeshift(lu, newControlDate, valuesMap);
                    } else {
                        log.warn("Попытка установить время контроля участка {} в БУДУЩЕЕ: {}", lu, newControlDate);
                    }

                    tagSetWithFutureCheck(lu + LuStructure.LU_SETTIMESHIFT, false, triggerOnTagValue);
                }
            }
        });

    }

    private void performTimeshift(String luName, Date newControlDate, Map<String, TagValue> valuesMap) {
        var controlTagName = luName + LuStructure.LU_CONTROL;
        int lastControl = evo.tagGet(controlTagName).getValue();
        setDataValue(controlTagName, lastControl);
        var toState = 1;
        List<String> tagList = evo.getObjectChildren(luName);
        tagList.forEach(tag -> {
            try {
                var curTypeName = evo.findTag(tag + ANY_ROOT).getObjectTypeName();
                if (curTypeName.equals(KIP_TYPE)) {
                    TagValue tagValuePress = valuesMap.get(tag + KipStructure.KIP_PRESS);
                    if (tagValuePress != null) {
                        float pressure = tagValuePress.getValue();
                        var stationIsInvalid = tagValuePress.getInvalid();
                        var disabled = getBooleanValueOrNull(valuesMap.get(tag + KipStructure.KIP_DISABLE));
                        if (disabled != null && disabled) {
                            stationIsInvalid = true;
                        }
                        log.trace("Setting {}={} {}", tag + KipStructure.KIP_PRESSSTATION, pressure, stationIsInvalid ? "invalid" : "valid");
                        evo.tagSet(tag + KipStructure.KIP_PRESSSTATION, pressure, stationIsInvalid);
                    }
                } else if (curTypeName.equals(UR_TYPE)) {
                    TagValue tagValueQvmom = getTagValue(
                            tag + UrParameters.UrStructure.UR_QVMOM,
                            tag + UrParameters.UrStructure.UR_QVMOMMANUAL,
                            tag + UrParameters.UrStructure.UR_MANUAL,
                            valuesMap);
                    if (tagValueQvmom != null) {
                        var qvmomStation = tagValueQvmom.getValue();
                        var stationIsInvalid = tagValueQvmom.getInvalid();
                        var disabled = getBooleanValueOrNull(valuesMap.get(tag + UrParameters.UrStructure.UR_DISABLE));
                        if (disabled != null && disabled) {
                            stationIsInvalid = true;
                        }
                        log.trace("Setting {}={} {}", tag + UrParameters.UrStructure.UR_QVMOMSTATION, qvmomStation, stationIsInvalid ? "invalid" : "valid");
                        evo.tagSet(tag + UrParameters.UrStructure.UR_QVMOMSTATION, qvmomStation, stationIsInvalid);
                    }
                } else if (curTypeName.equals(SGLU_TYPE)) {
                    var activityTagValue = valuesMap.get(tag + SgluParameters.SgluStructure.SGLU_ACTIVITY);
                    if (activityTagValue != null) {
                        var activity = getBooleanValueOrNull(activityTagValue);
                        int controlOn = -1;
                        if (activity != null && activity)
                            controlOn = 1;
                        log.trace("Setting {}={} {}",tag + SgluParameters.SgluStructure.SGLU_CONTROLON, controlOn, "valid");
                        evo.tagSet(tag + SgluParameters.SgluStructure.SGLU_CONTROLON, controlOn);
                    }
                }
            } catch (Exception ignored) {
                log.warn("Проблема при переносе постановки на контроль участка {}: {}", luName,
                        ignored.getMessage());
            }
        });

        var controlTagValue = getTagValueWithOverriddenTs2(controlTagName, toState, newControlDate);
        log.trace("Setting {}", controlTagValue);
        evo.tagSet(controlTagValue);
    }

    @NotNull
    private TagValue getTagValueWithOverriddenTs2(String controlTagName, int toState, Date dateForTs2) {
        ProtoTagValueImpl tv = (ProtoTagValueImpl) ProtoTagValueImpl.of(evo.findTag(controlTagName), toState);
        var msg = tv.getMsg();
        var tvs = new ProtoTagValueImpl((TagImpl) tv.getTag(),
                msg.toBuilder()
                        .setValueMsg(msg.getValueMsg().toBuilder()
                                .setChainTimeStamp(0, dateForTs2.getTime())
                                .build())
                        .build());
        return tvs;
    }

    private Map<String, TagValue> loadHistorySliceAtDatetime(Date newControlDate, Set<Tag> tagsToLoad) {
        log.debug("Выгрузим из истории инфу по {} тегам на момент времени {}", tagsToLoad.size(), newControlDate.toInstant());
        var valuesMap = new HashMap<String, TagValue>();
        var batchLimit = 500000;
        var batchOffset = 0;
        List<TagValue> fetchedData;
        do {
            fetchedData = evo.tagGetHistory(tagsToLoad, newControlDate,
                    newControlDate, batchLimit, batchOffset, true);
            fetchedData.forEach(tv -> {
                var tagName = tv.getTag().getTagName();
                if (tv.getTimestamp().compareTo(newControlDate) <= 0) {
                    if (!valuesMap.containsKey(tagName) || valuesMap.get(tagName).getTimestamp().before(tv.getTimestamp())) {
                        valuesMap.put(tagName, tv);
                    } else {
                        log.debug("Значение тега {} с меткой {} раньше, чем полученная в этой выгрузке {}; Отбрасываем",
                                tagName, tv.getTimestamp().toInstant(), newControlDate.toInstant() );
                    }
                } else {
                    log.debug("Значение тега {} с меткой {} позже, чем дата установки контроля {}; Отбрасываем",
                            tagName, tv.getTimestamp().toInstant(), newControlDate.toInstant() );
                }
            });
            batchOffset += batchLimit;
        } while (fetchedData.size() >= batchLimit);
        log.debug("Выгрузили из истории инфу по {} тегам на момент времени {}", valuesMap.size(), newControlDate.toInstant());
        return valuesMap;
    }

    private Set<Tag> getTagsForLu(String luName){
        Set<Tag> tags = new HashSet<>();
        List<String> tagList = evo.getObjectChildren(luName);
        tagList.forEach(tag -> {
            try {
                var curTypeName = evo.findTag(tag + ANY_ROOT).getObjectTypeName();
                if (curTypeName.equals(KIP_TYPE)) {
                    tags.add(evo.findTag(tag + KipStructure.KIP_PRESS));
                    tags.add(evo.findTag(tag + KipStructure.KIP_DISABLE));
                } else if (curTypeName.equals(UR_TYPE)) {
                    tags.add(evo.findTag(tag + UrParameters.UrStructure.UR_QVMOM));
                    tags.add(evo.findTag(tag + UrParameters.UrStructure.UR_QVMOMMANUAL));
                    tags.add(evo.findTag(tag + UrParameters.UrStructure.UR_MANUAL));
                    tags.add(evo.findTag(tag + UrParameters.UrStructure.UR_DISABLE));
                } else if (curTypeName.equals(SGLU_TYPE)) {
                    tags.add(evo.findTag(tag + SgluParameters.SgluStructure.SGLU_ACTIVITY));
                }
            } catch (Exception ignored) {
                log.warn("Проблема при подготовке списка тегов для выгрузки истории при переносе времени контроля для {}: {}", luName,
                        ignored.getMessage());
            }
        });
        return tags;
    }


}
