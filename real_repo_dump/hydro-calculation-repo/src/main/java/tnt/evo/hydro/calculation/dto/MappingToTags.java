package tnt.evo.hydro.calculation.dto;

import java.util.Map;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class MappingToTags {
    private String key;
    private String value;
    private Map<String, String> routes;
}
