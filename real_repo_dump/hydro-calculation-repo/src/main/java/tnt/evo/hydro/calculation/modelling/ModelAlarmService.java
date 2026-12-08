package tnt.evo.hydro.calculation.modelling;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tnt.evo.services.alarm.AlarmService;
import tnt.evo.services.alarm.dto.GenerateAlarmDto;
import tnt.evoscada.api.Evo;
import tnt.tnscada.core.meta.CacheableTagInfoStore;

@RequiredArgsConstructor
@Slf4j
public class ModelAlarmService implements AlarmService{
    private final Long sessionId;
    private final Set<String> lus;
    private final long startTime;
    private final AlarmService alarmService;
    private final CacheableTagInfoStore tagInfoStore;

    private boolean tagNameIsInsideLu(String tagName, String luName) {
        var objectName = tagName.split("\\.",2)[0];
        return objectNameIsInsideLu(objectName, luName);
    }

    private boolean objectNameIsInsideLu(String objectName, String luName) {
        if (objectName.equals(luName)) {
            return true;
        } else {
            var parent = tagInfoStore.getObjectParent(objectName);
            if (parent == null) {
                return false;
            } else {
                return objectNameIsInsideLu(parent.getName(), luName);
            }
        }
    }


    public void sendAlarm(GenerateAlarmDto alarmDto) {
        if (alarmDto.getTimeStamp() != null &&
                alarmDto.getTimeStamp() < startTime) {
            log.debug("[{}] отсекли аларм: {}; дата аларма: {}, старт сессии: {}", sessionId, alarmDto.getText(),
                    Instant.ofEpochMilli(alarmDto.getTimeStamp()),
                    Instant.ofEpochMilli(startTime));
            return;
        }
        if (lus != null && !lus.isEmpty()) {
            if (lus.stream().noneMatch(lu -> tagNameIsInsideLu(alarmDto.getTagName(), lu))) {
                log.debug("[{}] отсекли аларм: {}; тег аларма {}, список участков сессии {}", sessionId, alarmDto.getText(), alarmDto.getTagName(), lus);
                return;
            }
        }
        var dto = GenerateModelAlarmDto.of(alarmDto, sessionId);
        if (log.isDebugEnabled()) {
            log.debug("[{}] отправляем аларм в сессию: {}; дата аларма: {}", sessionId, dto.getText(), Instant.ofEpochMilli(dto.getTimeStamp()));
        }
        alarmService.sendAlarm(dto);
    }
}
