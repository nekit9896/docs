package tnt.evo.hydro.calculation.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tnt.evo.hydro.calculation.prop.FormattingProps;

import static tnt.evo.hydro.calculation.utils.UnitConversion.pressureMpaToKgs;

@RequiredArgsConstructor
@Component
public class PressureFormatter {
    private final FormattingProps formattingProps;

    public String format(float pressureMpa) {
        return switch (formattingProps.getPressureUnits()) {
            case KGS -> CommaFormatter.format2digits(pressureMpaToKgs(pressureMpa)) + " кгс/см²";
            default ->  CommaFormatter.format2digits(pressureMpa) + " МПа";
        };
    }
}
