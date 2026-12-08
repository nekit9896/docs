package tnt.evo.hydro.calculation.prop;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import static tnt.evo.hydro.calculation.prop.PressureUnits.MPA;

@Slf4j
@ConfigurationProperties(prefix = "tn-scada.hydro.formatting")
@Getter
@Setter
@Validated
public class FormattingProps {
    /**
     * Единицы отображения давления. Например, в Сообщениях
     */
    private PressureUnits pressureUnits = MPA;

}
