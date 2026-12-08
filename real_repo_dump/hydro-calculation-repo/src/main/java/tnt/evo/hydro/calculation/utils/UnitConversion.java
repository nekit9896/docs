package tnt.evo.hydro.calculation.utils;

public class UnitConversion {
    public static double pressureMpaToKgs(float pressureMpa) {
        return (double) pressureMpa * 10.19716213;
    }
    public static double pressureKgsToMpa(double pressureKgs) {
        return pressureKgs * 0.0980665;
    }
}
