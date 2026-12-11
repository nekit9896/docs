package tnt.evo.hydro.calculation.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.commons.io.input.BOMInputStream;
import org.jetbrains.annotations.NotNull;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.SAXParserFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class PumpingPlanTransformer {

    private static final ObjectMapper jsonMapper = new ObjectMapper();

    public static String processPlanXmlGetString(Document xmlContent) throws Exception {
        var result = processPlanXml(xmlContent);
        return jsonMapper.writeValueAsString(result);
    }

    public static ObjectNode processPlanXml(Document doc) throws Exception {
        doc.getDocumentElement().normalize();

        ObjectNode outputRoot = jsonMapper.createObjectNode();
        ObjectNode rootWrapper = jsonMapper.createObjectNode();
        outputRoot.set("PlanGraph", rootWrapper);


        var prNodes = doc.getElementsByTagName("pr");
        if (prNodes.getLength() == 0) {
            throw new RuntimeException("Нет ни одного узла <pr/>");
        } else if (prNodes.getLength() > 1) {
            throw new RuntimeException("Более одного узла <pr/>, нужен один");
        }
        Element prNode = (Element) prNodes.item(0);
        rootWrapper.set("pr", getPrJson(prNode));

        {
            var daysArray = jsonMapper.createArrayNode();
            var dayNodes = prNode.getElementsByTagName("day");
            for (int i = 0; i < dayNodes.getLength(); i++) {
                daysArray.add(getDayJson((Element) dayNodes.item(i)));
            }
            rootWrapper.set("days", daysArray);
        }
        return outputRoot;
    }

    private static JsonNode getPrJson(Node node) {
        var json = jsonMapper.createObjectNode();
        transferTextAttrIfExist(node, "Plan_report_id", json, "id");
        transferTextAttrIfExist(node, "RegimMap_id", json, "MapRegimeId");
        transferTextAttrIfExist(node, "Config_id", json, "tuId");
        transferNumberAttrIfExist(node, "Month", json, "Month");
        transferNumberAttrIfExist(node, "Year", json, "Year");
        return json;
    }

    private static JsonNode getDayJson(Element node) {
        var json = jsonMapper.createObjectNode();
        transferTextAttrIfExist(node, "Day_No", json, "DayId");
        transferNumberAttrIfExist(node, "Q_plan", json, "MassRegime");
        var regimsArray = jsonMapper.createArrayNode();
        var regims = node.getElementsByTagName("regim");
        for (int i = 0; i < regims.getLength(); i++) {
            var regimNode = regims.item(i);
            var regimJson = jsonMapper.createObjectNode();

            transferTextAttrIfExist(regimNode, "Regim_id", regimJson, "RegimeId");
            transferNumberAttrIfExist(regimNode, "Begin_hour", regimJson, "TimeBegin");
            transferNumberAttrIfExist(regimNode, "End_hour", regimJson, "TimeEnd");
            regimsArray.add(regimJson);

        }
        json.set("regims", regimsArray);
        return json;
    }

    public static String processPipeXmlGetString(Document xmlContent) throws Exception {
        var result = processPipeXml(xmlContent);
        return jsonMapper.writeValueAsString(result);
    }

    public static ObjectNode processPipeXml(Document doc) throws Exception {
        doc.getDocumentElement().normalize();

        ObjectNode outputRoot = jsonMapper.createObjectNode();
        ArrayNode regimesArray = jsonMapper.createArrayNode();

        var regimNodes = doc.getElementsByTagName("regim");
        for (int i = 0; i < regimNodes.getLength(); i++) {
            regimesArray.add(getRegimJson((Element) regimNodes.item(i)));
        }
        outputRoot.set("Regimes", regimesArray);

        return outputRoot;
    }

    private static @NotNull ObjectNode getRegimJson(Element regimNode) {
        var regimWrapperJson = jsonMapper.createObjectNode();
        var regimJson = jsonMapper.createObjectNode();
        regimWrapperJson.set("Regim", regimJson);
        transferTextAttrIfExist(regimNode, "regim_ID", regimJson, "Id");
        transferTextAttrIfExist(regimNode, "RegimName", regimJson, "Name");
        transferTextAttrIfExist(regimNode, "config_ID", regimJson, "ConfigurationId");
        transferNumberAttrIfExist(regimNode, "Ro", regimJson, "Density");
        transferNumberAttrIfExist(regimNode, "Nu", regimJson, "Viscosity");

        {
            ArrayNode pumpStationsArray = jsonMapper.createArrayNode();
            var pumpNodes = regimNode.getElementsByTagName("PumpStation");
            for (int i = 0; i < pumpNodes.getLength(); i++) {
                pumpStationsArray.add(getPumpStationJson(pumpNodes.item(i)));
            }
            regimJson.set("PumpStations", pumpStationsArray);
        }

        {
            ArrayNode pipePressuresArray = jsonMapper.createArrayNode();
            var pipePressNodes = regimNode.getElementsByTagName("PipelinePressure");
            for (int i = 0; i < pipePressNodes.getLength(); i++) {
                pipePressuresArray.add(getPipePressJson(pipePressNodes.item(i)));
            }
            regimJson.set("PressureSensors", pipePressuresArray);
        }
        return regimWrapperJson;
    }

    private static @NotNull ObjectNode getPumpStationJson(Node node) {
        var pumpJson = jsonMapper.createObjectNode();
        transferTextAttrIfExist(node, "id", pumpJson, "Id");
        transferTextAttrIfExist(node, "Name", pumpJson, "Name");
        transferNumberAttrIfExist(node, "Pin", pumpJson, "InPressure");
        transferNumberAttrIfExist(node, "Pout", pumpJson, "OutPressure");
        transferNumberAttrIfExist(node, "Pcol", pumpJson, "CollectorPressure");
        transferNumberAttrIfExist(node, "PsetIN", pumpJson, "InSetting");
        transferNumberAttrIfExist(node, "PsetOUT", pumpJson, "OutSetting");
        return pumpJson;
    }

    private static @NotNull ObjectNode getPipePressJson(Node node) {
        var json = jsonMapper.createObjectNode();
        transferTextAttrIfExist(node, "Sensor_ID", json, "Id");
        transferNumberAttrIfExist(node, "Pressure", json, "Pressure");
        transferNumberAttrIfExist(node, "RealKM", json, "Distance");
        return json;
    }

    private static void transferTextAttrIfExist(Node from, String fromAttr, ObjectNode to, String toField) {
        if (from.hasAttributes()) {
            var attr = from.getAttributes().getNamedItem(fromAttr);
            if (attr != null) {
                to.put(toField, attr.getNodeValue());
            }
        }
    }

    /**
     * null -> ничего не пишем <br/>
     * " "  -> "" <br/>
     * "N/A"  -> "" <br/>
     * "123.4500000000e+002"  -> 12345.0 <br/>
     * "Текст234"  -> "Текст234"
     * @param from
     * @param fromAttr
     * @param to
     * @param toField
     */
    private static void transferNumberAttrIfExist(Node from, String fromAttr, ObjectNode to, String toField) {
        if (from.hasAttributes()) {
            var attr = from.getAttributes().getNamedItem(fromAttr);
            if (attr != null) {
                String trimmed =  attr.getNodeValue().trim();
                if (trimmed.isBlank() || trimmed.equals("N/A")) {
                    // to.put(toField, "");
                    // Считаем, что не задано. В конечном результате будет сбрасывать такие в невалидные значения
                } else {
                    try {
                        // Базовый метод Java нативно поддерживает форматы вроде "1.25E3", "5.0e1", "-0.0045"
                        var numericValue = Double.parseDouble(trimmed);
                        to.put(toField, numericValue); // Успешно: записываем как число
                    } catch (NumberFormatException e) {
                        to.put(toField, trimmed);
                    }
                }
            }
        }
    }

    public static Document parseUtf16XmlFromZip(ZipFile zipFile, String xmlEntryName) throws Exception {

            ZipEntry entry = zipFile.getEntry(xmlEntryName);
            if (entry == null) {
                throw new IllegalArgumentException("File " + xmlEntryName + " not found in ZIP archive.");
            }

            // 1. Stream the raw binary bytes straight from the zip file
            try (InputStream zipStream = zipFile.getInputStream(entry)) {

                // 2. Decode the binary stream using UTF-16 safely into a character Reader
                Reader reader = new InputStreamReader(zipStream, StandardCharsets.UTF_16);

                // 3. Build the InputSource using the character reader
                InputSource inputSource = new InputSource(reader);

                // 4. Configure the DocumentBuilderFactory
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(true); // Optional: preserves namespaces if your XML uses them

                DocumentBuilder builder = factory.newDocumentBuilder();

                // 5. Parse and return the DOM Document directly
                return builder.parse(inputSource);
            }

    }

    public static Document parseXml(String xmlString) throws Exception {
        if (xmlString == null || xmlString.trim().isEmpty()) {
            throw new IllegalArgumentException("XML string is empty");
        }
        String cleanXml = xmlString.replaceAll("^[^<]*", "");

        if (cleanXml.startsWith("\uFEFF")) {
            cleanXml = cleanXml.substring(1);
        }
        InputSource inputSource = new InputSource(new java.io.StringReader(cleanXml));
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        return builder.parse(inputSource);
    }

}
