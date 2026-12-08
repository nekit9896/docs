package tnt.evo.hydro.calculation.utils;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;

import java.io.IOException;

public class JsonValidator {
        private static final JsonFactory FACTORY = new JsonFactory();

        public static boolean isJsonValidOrThrow(String jsonContent) throws IOException {
        if (jsonContent == null || jsonContent.isBlank()) return false;

        try (JsonParser parser = FACTORY.createParser(jsonContent)) {
            // Идем по всем токенам до конца файла
            while (parser.nextToken() != null) {
                // Просто перебираем токены, заставляя Jackson проверять синтаксис
            }
            return true;
        } catch (IOException e) {
           throw new RuntimeException("Содержимое не соответствует синтаксису JSON", e);
        }
    }

}
