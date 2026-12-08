package tnt.evo.hydro.calculation.modelling;

import tnt.evo.services.WallClockProvider;
import tnt.evo.services.alarm.dto.GenerateAlarmDto;


/**
 * Грязный хак, чтобы пока избегать изменений оттестированного evo-manager и его зависимостей
 * Через полиморфизм подпихиваю DTO с доп-полем sessionId. Остальные поля копипаста. Конструкторы базового класса не использую, лишь бы компилировалось
 * В итоге toString() в логах алармСервиса будет без доп.поля, но Jackson-сериализация поле передает
 */
public class GenerateModelAlarmDto extends GenerateAlarmDto{
    public  String tagName;
    public  Long timeStamp;
    public  String value;
    public  String alertClassName;
    public  String text;
    public  String text0;
    public  int range;
    public  int seq;

    public  Long sessionId; // расширение класса ради этого поля

    public GenerateModelAlarmDto(String tagName, String alertClassName, String text,
                                 WallClockProvider cp) {
        super(tagName, alertClassName, text, cp);
    }

    public GenerateModelAlarmDto(String tagName, String alertClassName, String text, Long timeStamp) {
        super(tagName, alertClassName, text, timeStamp);
    }

    private GenerateModelAlarmDto(String tagName, Long timeStamp, String value, String alertClassName, String text,
                                 String text0, int range, int seq, Long sessionId) {
        super(tagName, alertClassName, text, timeStamp); //вынужден вызывать конструктор, т.к. тут тоже конструктор
        this.tagName = tagName;
        this.timeStamp = timeStamp;
        this.value = value;
        this.alertClassName = alertClassName;
        this.text = text;
        this.text0 = text0;
        this.range = range;
        this.seq = seq;
        this.sessionId = sessionId;
    }

    public static GenerateModelAlarmDto of(GenerateAlarmDto dto, Long sessionId) {
        return new GenerateModelAlarmDto(
                dto.getTagName(),
                dto.getTimeStamp(),
                dto.getValue(),
                dto.getAlertClassName(),
                dto.getText(),
                dto.getText0(),
                dto.getRange(),
                dto.getSeq(),
                sessionId);
    }

}
