package tnt.evo.hydro.calculation.utils;

import java.lang.annotation.*;

@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireServerReady {
    /**
     * Сообщение об ошибке, если сервер не готов
     */
    String message() default "Сервер ещё инициализируется";

    /**
     * Время ожидания в секундах для Retry-After заголовка
     */
    int retryAfter() default 5;
}
