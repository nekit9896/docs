package tnt.evo.hydro.calculation;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import tnt.evo.hydro.calculation.utils.PumpingPlanTransformer;

import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
public class PumpingPlanTransformerTest {

    private final ObjectMapper jsonMapper = new ObjectMapper();

    @Test
    public void pipeTest() throws Exception {
       var inputXmlString = readResourceToString("/pumpPlans/case1/in.xml");
       var expectedJson = jsonMapper.readTree(readResourceToString("/pumpPlans/case1/out.json"));
       var outputJson = PumpingPlanTransformer.processPipeXml(PumpingPlanTransformer.parseXml(inputXmlString));
        Assertions.assertEquals(
                jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(expectedJson),
                jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(outputJson));
    }
    @Test
    public void pumpTest() throws Exception {
        var inputXmlString = readResourceToString("/pumpPlans/case2/in.xml");
        var expectedJson = jsonMapper.readTree(readResourceToString("/pumpPlans/case2/out.json"));
        var outputJson = PumpingPlanTransformer.processPlanXml(PumpingPlanTransformer.parseXml(inputXmlString));
        Assertions.assertEquals(
                jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(expectedJson),
                jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(outputJson));
    }

    private String readResourceToString(String resourcePath) throws Exception {
        var resPath = getClass().getResource(resourcePath);
        if (resPath == null) {
            throw new RuntimeException("В ресурсах не существует файла " + resourcePath);
        }
        Path path = Path.of(resPath.toURI());
        return Files.readString(path);
    }
}
