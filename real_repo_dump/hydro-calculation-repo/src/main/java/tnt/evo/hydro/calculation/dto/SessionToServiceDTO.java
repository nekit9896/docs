package tnt.evo.hydro.calculation.dto;

import java.time.ZonedDateTime;
import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class SessionToServiceDTO {
    @Schema(description = "Идентификатор сессии",
            example = "123")
    private Long sessionId;
    @Schema(description = "Режим сессии",
            example = "model")
    private String mode;
    @Schema(description = "Топик Kafka для значений",
            example = "model-session-123")
    private String valueTopic;
    @Schema(description = "Топик Kafka для Сообщений",
            example = "model-session-123-alarms")
    private String alarmTopic;
    @Schema(description = "Начало временного интервала сессии")
    private ZonedDateTime startTime;
    @Schema(description = "Список LU, по которым будет работать сессиия")
    private Set<String> lus;
    @Schema(description = "Тег сигнала, в котором будет вещаться текущее время для сессии",
            example = "_Player.Time")
    private String timeTag;
}
