package tnt.evo.hydro.calculation.prop;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Slf4j
@ConfigurationProperties(prefix = "tn-scada.hydro.plan-scanner")
@Getter
@Setter
@Validated
public class PlanScannerProps {
    /**
     * Корневая папка для приёмки и обработки Плановых Значений из АРМ Технолог
     */
    private String rootFolder;

    @PostConstruct
    private void logProperties() {
        log.info("{}", this);
    }

    @Override
    public String toString() {
        return "PlanScannerProps{" +
                "rootFolder=" + rootFolder +
               '}';
    }

}
