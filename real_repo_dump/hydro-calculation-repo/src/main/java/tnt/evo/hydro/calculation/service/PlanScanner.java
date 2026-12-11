package tnt.evo.hydro.calculation.service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jetbrains.annotations.NotNull;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tnt.evo.hydro.calculation.errors.ApplicationLogicException;
import tnt.evo.hydro.calculation.prop.PlanScannerProps;
import tnt.evo.hydro.calculation.utils.JsonValidator;
import tnt.evo.hydro.calculation.utils.PumpingPlanTransformer;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.Query;
import tnt.evoscada.api.data.TagValue;

import static tnt.evo.hydro.calculation.structure.LuParameters.LuStructure.*;
import static tnt.evo.hydro.calculation.utils.PumpingPlanTransformer.parseUtf16XmlFromZip;

@Service
@Slf4j
@RequiredArgsConstructor
@EnableScheduling
public class PlanScanner {
    public static final String PLAN_DATA_JSON_FILE = "planData.json";
    public static final String PIPE_DATA_JSON_FILE = "pipeData.json";
    private final PlanScannerProps props;
    private final Evo evo;
    private static ZoneId zoneId = ZoneId.of("UTC+3");
    private static String SUBFOLDER_TODO = "TODO";
    private static String SUBFOLDER_PROCESSING = "PROCESSING";
    private static String SUBFOLDER_DONE = "DONE";
    private static String SUBFOLDER_ERROR = "ERROR";
    private static String SUBFOLDER_REPORTS = "REPORTS";
    private static String SUBFOLDER_MONTHLY = "MONTHLY";

    private static Pattern filterPattern = Pattern.compile(".*\\[(\\d+)\\].*\\.zip", Pattern.CASE_INSENSITIVE);


    private static final Map<Integer, String> armtId2luName = new ConcurrentHashMap<>();
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();

    private String monthlyFolderString;

    // Runs at 00:00:00 on the 1st day of every month
    @Scheduled(cron = "0 0 0 1 * *")
    public void executeMonthlyTask() {
        verifyMonthlyForAll();
    }

    private void verifyMonthlyForAll() {
        armtId2luName.values().forEach(luName -> verifyMonthlyDataApplied(luName));
    }

    private void verifyMonthlyDataApplied(String luName) {
        try {
            var now = ZonedDateTime.now(zoneId);
            var year = now.getYear();
            var month = now.getMonthValue();
            var folderToCheck = getStoredPlanPath(luName, year, month);
            log.debug("Проверим наличие папки {}", folderToCheck);
            if (Files.exists(Path.of(folderToCheck))) {
                log.debug("Сверяемся с папкой {}", folderToCheck);
                String planJsonAsString = readFromJsonFile(folderToCheck + File.separator + PLAN_DATA_JSON_FILE);
                String pipeJsonAsString = readFromJsonFile(folderToCheck + File.separator + PIPE_DATA_JSON_FILE);
                if (planJsonAsString != null && pipeJsonAsString != null) {
                    applyIfChanging(luName + LU_ARMT_PUMPPLAN, planJsonAsString);
                    applyIfChanging(luName + LU_ARMT_PIPEPRESS, pipeJsonAsString);
                } else {
                    throw new Exception(String.format("В папке %s нет валидной пары файлов %s (%s) + %s (%s)",
                            folderToCheck,
                            PLAN_DATA_JSON_FILE,  planJsonAsString != null ? "OK" : "ERR",
                            PIPE_DATA_JSON_FILE, pipeJsonAsString != null ? "OK" : "ERR"));
                }
            }
        } catch (Exception e) {
            log.error("Не удалось проверить и применить хранимый план для {}", luName, e);
        }
    }

    public void initScanner(){

        {
            var queryBuilder = Query.newBuilder()
                    //.setObjectPattern(".*")
                    .addObjectTypeName("LU")
                    .setParameterPattern(getPattern(LU_ARMT_ID));

            evo.tagQuerySubscribe(this::updateLuMap, queryBuilder.build(), true, 1000);
        }

        if (props.getRootFolder() == null || props.getRootFolder().isEmpty()) {
            log.warn("Не настроена папка обработки импорта плановых значений");
            return;
        } else {
            log.info("Папка обработки импорта плановых значений: {}", props.getRootFolder());
        }
        createDirIfNotExists(props.getRootFolder());
        String todoFolderString = props.getRootFolder() + File.separator + SUBFOLDER_TODO;
        String doneFolderString = props.getRootFolder() + File.separator + SUBFOLDER_DONE;
        String processingFolderString = props.getRootFolder() + File.separator + SUBFOLDER_PROCESSING;
        String errorFolderString = props.getRootFolder() + File.separator + SUBFOLDER_ERROR;
        String reportsFolderString = props.getRootFolder() + File.separator + SUBFOLDER_REPORTS;
        createDirIfNotExists(todoFolderString);
        createDirIfNotExists(processingFolderString);
        createDirIfNotExists(doneFolderString);
        createDirIfNotExists(errorFolderString);
        createDirIfNotExists(reportsFolderString);
        monthlyFolderString = props.getRootFolder() + File.separator + SUBFOLDER_MONTHLY;
        createDirIfNotExists(monthlyFolderString);

        try {
            { // сканирование при старте приложения
                File folder = new File(todoFolderString);
                if (folder.isDirectory()) {
                    var files = folder.listFiles();
                    if (files != null) {
                        for (File file : files) {
                            if (file.isFile()) {
                                log.debug("Файл найден при старте приложения: {}", file.getName());
                                processFile(file.getName(), todoFolderString, doneFolderString, processingFolderString,
                                        errorFolderString,
                                        reportsFolderString);
                            }
                        }
                    }
                }
            }

            { // сканирование после старта приложения
                Path todoFolder = Paths.get(todoFolderString);
                WatchService watchService = FileSystems.getDefault().newWatchService();
                todoFolder.register(watchService,
                        StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_MODIFY);
                executor.scheduleWithFixedDelay(() -> {
                        try {
                            WatchKey key = watchService.take();
                            for (WatchEvent<?> event : key.pollEvents()) {
                                log.debug("Файл по подписке: {} {}", event.kind(), event.context());
                                processFile(event.context().toString(), todoFolderString, doneFolderString,
                                        processingFolderString, errorFolderString,
                                        reportsFolderString);
                            }
                            key.reset();
                        } catch (Exception e) {
                            log.error("Не получилось цикл опроса подписки на изменения файловой системы", e);
                        }
                    }
                        , 1, 1, TimeUnit.SECONDS);

            }
        }
        catch (IOException e)
        {
            log.error("Не удалось запустить поиск файлов импорта плановых значений", e);
        }
    }

    private void updateLuMap(List<TagValue> tagValues) {
        tagValues.forEach(tv -> {
            var luName = tv.getTag().getObjectName();
            Integer armtId = tv.getValue();
            var oldEntry = armtId2luName.entrySet().stream().filter(e -> e.getValue().equals(luName)).findFirst();
            oldEntry.ifPresentOrElse(oldE -> {
                if (oldE.getKey() != armtId) {
                log.info("Смена ARMT_ID для {}: {}->{}", luName, oldE.getKey(), armtId);
                armtId2luName.remove(oldE.getKey(), oldE.getValue());
            }}, () -> log.info("Регистрация ARMT_ID для {}: {}", luName, armtId));

            armtId2luName.put(armtId, luName);
            verifyMonthlyDataApplied(luName);
        });
    }

    @NotNull
    private static String getPattern(String parameter) {
        return parameter.startsWith(".") ? parameter.substring(1) : parameter;
    }

    private void processFile(String finename, String todoFolderString, String doneFolderString, String processingFolderString,
                                    String errorFolderString, String reportsFolderString) {
        var matcher = filterPattern.matcher(finename);
        if (matcher.matches()) {
            var inFile = new File(todoFolderString + File.separator + finename);
            log.debug("Обрабатываем файл {}", inFile);
            var reportFile = new File(reportsFolderString + File.separator + finename + ".txt");
            var uniqueFileName = System.currentTimeMillis() + "-" + finename;
            var processingFile = new File(processingFolderString + File.separator + uniqueFileName);
            var doneFile = new File(doneFolderString + File.separator + uniqueFileName);
            var errorFile = new File(errorFolderString + File.separator + uniqueFileName);
            File lastKnownLocation = inFile;
            try(PrintWriter reportWriter = new PrintWriter(new BufferedWriter(new FileWriter(reportFile, true)))) {
                Consumer<String> logReport = (msgLine) -> {
                    reportWriter.println(msgLine);
                    log.debug("[{}] {}", uniqueFileName, msgLine);
                };
                try {

                    logReport.accept("Перемещаем файл в папку " + SUBFOLDER_PROCESSING);
                    if (lastKnownLocation.renameTo(processingFile)) {
                        lastKnownLocation = processingFile;
                        /**
                         * Узнать LU по номеру
                         * Прочитать сожержимое
                         * - если внутри json - записать в теги
                         * - если внутри XML - получить JSON и записать в теги
                         */
                        var amrtIdString = matcher.group(1);
                        log.debug("AMRT_ID из названия файла: {}", amrtIdString);
                        var amrtIdInteger = Integer.parseInt(amrtIdString);
                        var luName = armtId2luName.get(amrtIdInteger);
                        if (luName == null) {
                            throw new ApplicationLogicException(String.format("Для ARMT_ID %s не найден ЛУ. Таблица известных ЛУ: %s", amrtIdInteger, armtId2luName));
                        }
                        processZipFile(luName, amrtIdInteger, lastKnownLocation);
                        logReport.accept("Перемещаем файл в папку " + SUBFOLDER_DONE);
                        if (lastKnownLocation.renameTo(doneFile)) {
                            lastKnownLocation = doneFile;
                        }
                    }
                } catch (Exception e) {
                    logReport.accept("Информация для разработчиков: " + Arrays.stream(e.getStackTrace())
                            .map(StackTraceElement::toString)
                            .collect(Collectors.joining("\n#\t", "\n#\t", "")));
                    logReport.accept("Проблема при обработке файла: " + e.getMessage());
                    if (lastKnownLocation.renameTo(errorFile)) {
                        logReport.accept("Перемещаем файл в папку " + SUBFOLDER_ERROR);
                    } else {
                        logReport.accept("Не удалось переместить, удаляем");
                        if (!lastKnownLocation.delete()) {
                            logReport.accept("Не удалось удалить");
                        }
                    }
                }
            } catch (IOException e) {
                log.error("Проблема при работе с файлом-отчётом {}", e);
            }
        }
    }

    private void processZipFile(String targetLuName, int armtId, File file) throws Exception {
        String planDataToWrite = null;
        String pipeDataToWrite = null;
        String expectedNamePumpPlan  = String.format("[%d]ARMT.PumpingPlan.Export", armtId);
        String expectedNamePipePress = String.format("[%d]ARMT.MainPipelinePressure.Export", armtId);
        try (ZipFile zipFile = new ZipFile(file)) {
            var planAsJson = zipFile.getEntry(expectedNamePumpPlan + ".json");
            if (planAsJson != null) {
                planDataToWrite = readFromJsonEntry(zipFile, planAsJson);
            } else {
                var planAsXml = zipFile.getEntry(expectedNamePumpPlan + ".xml");
                if (planAsXml != null) {
                    var xmlDoc = parseUtf16XmlFromZip(zipFile, expectedNamePumpPlan + ".xml");
                    planDataToWrite = PumpingPlanTransformer.processPlanXmlGetString(xmlDoc);
                }
            }

            var pipeAsJson = zipFile.getEntry(expectedNamePipePress + ".json");
            if (pipeAsJson != null) {
                pipeDataToWrite = readFromJsonEntry(zipFile, pipeAsJson);
            } else {
                var pipeAsXml = zipFile.getEntry(expectedNamePipePress + ".xml");
                if (pipeAsXml != null) {
                    var xmlDoc = parseUtf16XmlFromZip(zipFile, expectedNamePipePress + ".xml");
                    pipeDataToWrite = PumpingPlanTransformer.processPipeXmlGetString(xmlDoc);
                }
            }

            if (planDataToWrite != null && pipeDataToWrite != null) {
                saveData(targetLuName, planDataToWrite, pipeDataToWrite);
                verifyMonthlyDataApplied(targetLuName);
            } else {
                throw new Exception(String.format("Нет валидной пары файлов %s (%s) + %s (%s)",
                        expectedNamePumpPlan,  planDataToWrite != null ? "OK" : "ERR",
                        expectedNamePipePress, pipeDataToWrite != null ? "OK" : "ERR"));
            }
        } catch (Exception e) {
            log.error("Ошибка при обработке ZIP-файла: {}",  e.getMessage(), e);
            throw e;
        }
    }

    private void applyIfChanging(String tagName, String dataToWrite) {
        String dataToCompare = null;
        var currentTagValue = evo.tagGet(tagName);
        if (currentTagValue != null) {
            dataToCompare = currentTagValue.getValue();
        }
        if (!Objects.equals(dataToCompare, dataToWrite)) {
            log.info("Записываем в {}", tagName);
            log.trace("JSON: {}", dataToWrite);
            evo.tagSet(tagName, dataToWrite);
        } else {
            log.debug("В теге {} уже актуальное значение", tagName);
        }
    }

    private void saveData(String targetLuName, String planDataToWrite, String pipeDataToWrite) throws IOException {
        //log.info("Записываем в {}", targetLuName + LU_ARMT_PUMPPLAN);
        log.trace("JSON: {}", planDataToWrite);
        //evo.tagSet(targetLuName + LU_ARMT_PUMPPLAN, planDataToWrite);
        //log.info("Записываем в {}", targetLuName + LU_ARMT_PIPEPRESS);
        log.trace("JSON {}", pipeDataToWrite);
        //evo.tagSet(targetLuName + LU_ARMT_PIPEPRESS, pipeDataToWrite);
        ObjectMapper mapper = new ObjectMapper();
        JsonNode rootNode = mapper.readTree(planDataToWrite);
        var planGraph = rootNode.get("PlanGraph");
        var pr = planGraph.get("pr");
        var month = pr.get("Month").asInt();
        var year = pr.get("Year").asInt();
        var targetFolder = getStoredPlanPath(targetLuName, year, month);
        createDirIfNotExists(targetFolder);
        Path planPath = Path.of(targetFolder + File.separator + PLAN_DATA_JSON_FILE);
        Path pipePath = Path.of(targetFolder + File.separator + PIPE_DATA_JSON_FILE);
        Files.writeString(planPath, planDataToWrite);
        Files.writeString(pipePath, pipeDataToWrite);
    }

    private @NotNull String getStoredPlanPath(String luName, int year, int month) {
        var targetFolder = monthlyFolderString +
                File.separator +
                luName +
                File.separator +
                year + month;
        return targetFolder;
    }

    private String readFromJsonEntry(ZipFile zipFile, ZipEntry entry) throws Exception {
       String content = readContent(zipFile, entry);
       if (JsonValidator.isJsonValidOrThrow(content)) {
           return content;
       }
        return null;
    }

    private String readFromJsonFile(String filePathName) throws Exception {
        String content = Files.readString(Path.of(filePathName));
        if (JsonValidator.isJsonValidOrThrow(content)) {
            return content;
        }
        return null;
    }

    private String readContent(ZipFile zipFile, ZipEntry entry) throws Exception {
        log.debug("Читаем из архива файл {}", entry.getName());
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(zipFile.getInputStream(entry), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
        }
        return sb.toString();
    }

    private void createDirIfNotExists(String dirPath) {
        File directory = new File(dirPath);
        if (!directory.exists()) {
            if (directory.mkdirs()) {
                log.info("Создали папку обработки {}", directory.getAbsoluteFile());
            } else {
                log.error("Не удалось создать папку обработки {}", directory.getAbsoluteFile());
            }
        }
    }
}
