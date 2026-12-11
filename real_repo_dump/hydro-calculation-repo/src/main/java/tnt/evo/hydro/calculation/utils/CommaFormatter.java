package tnt.evo.hydro.calculation.utils;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public class CommaFormatter {
    private static DecimalFormatSymbols otherSymbols;
    private static DecimalFormat formatComma2;
    private static DecimalFormat formatComma5;

    static {
        otherSymbols = new DecimalFormatSymbols(Locale.getDefault());
        otherSymbols.setDecimalSeparator(',');
        formatComma2 = new DecimalFormat("#.##", otherSymbols);
        formatComma5 = new DecimalFormat("#.#####", otherSymbols);
    }

    public static String format2digits(double number) {
        return format2digits(Double.valueOf(number).floatValue());
    }
    public static String format2digits(float number) {
        var result = formatComma2.format(number);
        if (result.equals("0") && Float.compare(0f, number) != 0) {
            result = formatComma5.format(number);
            if (result.equals("0")) {
                if (number < 0) {
                    result = "-0.00001";
                } else {
                    result = "0.00001";
                }
            }
        }
        return result;
    }
}
