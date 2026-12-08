package tnt.evo.hydro.calculation.dto;

public class AlgoStatus {
    public final String name;
    public final boolean started;
    public final double startUpTime;
    public final String errorMessage;

    public AlgoStatus(String name, double startUpTime, boolean started, String errorMessage) {
        this.name = name;
        this.startUpTime = startUpTime;
        this.started = started;
        this.errorMessage = errorMessage;
    }

    @Override
    public String toString() {
        var sb = new StringBuilder(name).append(": ").append(started ? "Запущен" : "Ошибка")
                .append(", Время запуска: ").append(String.format("%.2f", startUpTime));

       if (!started) {
           sb.append(", Сообщение ошибки: ").append(errorMessage);
       }
       return sb.toString();
    }
}
