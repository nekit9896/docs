package tnt.evo.hydro.calculation.prop;

import java.util.List;
import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Slf4j
@ConfigurationProperties(prefix = "tn-scada.hydro.mt")
@Getter
@Setter
@Validated
public class MtProps {
    /**
     * Ограничение по именам Магистральных Трубопроводов. Если не указано, то без ограничения
     */
    private List<@Pattern(regexp = "[^\\.]+")String>scope;

    /**
     * Отключить применение рассчитанных данных после прореживания
     */
    private Boolean dryRunThinning = true;
    @PostConstruct
    private void logProperties() {
        log.info("{}", this);
    }

    @Override
    public String toString() {
        return "MtProps{" +
                "scope=" + scope +
                ", dryRunThinning=" + dryRunThinning +
                '}';
    }
}
