package tnt.evo.hydro.calculation.modelling;

import java.time.Duration;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalField;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.data.util.Pair;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.stereotype.Service;
import tnt.evo.hydro.calculation.dto.SessionToServiceDTO;
import tnt.evo.services.ConsensusService;
import tnt.evo.services.DirectOutputService;
import tnt.evo.services.MockEvoHealth;
import tnt.evo.services.alarm.AlarmService;
import tnt.evoscada.api.Evo;
import tnt.evoscada.api.WriteErrorStrategy;
import tnt.evoscada.manager.api.EvoCore;
import tnt.evoscada.manager.config.EvoManagerProperties;
import tnt.evoscada.manager.kafka.AlarmKafkaService;
import tnt.evoscada.manager.kafka.KafkaSender;
import tnt.evoscada.manager.kafka.KafkaServiceImpl;
import tnt.evoscada.manager.kafka.KafkaSubscriptionManager;
import tnt.evoscada.manager.mocks.MockedAlarmHistoryService;
import tnt.evoscada.manager.mocks.MockedDataManagerService;
import tnt.evoscada.manager.mocks.MockedTagInfoStore;
import tnt.evoscada.manager.mocks.MockedValueHistoryService;
import tnt.evoscada.manager.store.FlatLastValueServiceImpl;
import tnt.evoscada.manager.sub.DataManagerMetadataWrapper;
import tnt.evoscada.manager.sub.DataManagerService;
import tnt.evoscada.manager.sub.MetadataService;
import tnt.tnscada.core.kafkamanager.kafka.AlarmKafkaManager;
import tnt.tnscada.core.kafkamanager.kafka.KafkaManager;
import tnt.tnscada.core.kafkamanager.kafka.config.KafkaManagerProperties;
import tnt.tnscada.core.message.protobuf.TnMsg;
import tnt.tnscada.core.meta.CacheableTagInfoStore;

@Service
@Slf4j
public class ModelEvoApiManager {
    private final MetadataService metadataService;
    private final ConsensusService consensusService;
    private final Environment environment;
    private final MeterRegistry meterRegistry;
    private final DataManagerService dataManagerService;
    private final KafkaManagerProperties kafkaManagerProperties;
    private final ProducerFactory<TnMsg.Key, TnMsg.Msg> producerFactory;
    private final ConcurrentKafkaListenerContainerFactory<TnMsg.Key, TnMsg.Msg> kafkaListenerContainerFactory;
    private final ConcurrentKafkaListenerContainerFactory<TnMsg.Key, TnMsg.Msg> kafkaAlarmListenerContainerFactory;
    private final CacheableTagInfoStore tagInfoStore;
    private final EvoManagerProperties evoManagerProperties;
    private final AlarmService alarmService;

    @Value("${evo-services.output-service.default-write-error-strategy:RETRY_LAST}")
    private WriteErrorStrategy defaultWriteErrorStrategy;
    @Value("${evo-services.output-service.retry-interval:1000}")
    private int retryInterval;

    /** sessionId -> [Evo-API, Evo-Destructor ] */
    private final ConcurrentHashMap<Long, Pair<Evo, Runnable>> multitoneEvo = new ConcurrentHashMap<>();

    public ModelEvoApiManager(MetadataService metadataService, ConsensusService consensusService,
                              Environment environment, MeterRegistry meterRegistry,
                              ProducerFactory<TnMsg.Key, TnMsg.Msg> producerFactory,
                              DataManagerService dataManagerService, KafkaManagerProperties kafkaManagerProperties,
                              ConcurrentKafkaListenerContainerFactory<TnMsg.Key, TnMsg.Msg> kafkaListenerContainerFactory,
                              ConcurrentKafkaListenerContainerFactory<TnMsg.Key, TnMsg.Msg> kafkaAlarmListenerContainerFactory,
                              CacheableTagInfoStore tagInfoStore, EvoManagerProperties evoManagerProperties,
                              AlarmService alarmService
                              ) {
        this.metadataService = metadataService;
        this.consensusService = consensusService;
        this.environment = environment;
        this.meterRegistry = meterRegistry;
        this.dataManagerService = dataManagerService;

        this.producerFactory = producerFactory;
        this.kafkaListenerContainerFactory = kafkaListenerContainerFactory;
        this.kafkaAlarmListenerContainerFactory = kafkaAlarmListenerContainerFactory;
        this.tagInfoStore = tagInfoStore;
        this.evoManagerProperties = evoManagerProperties;
        this.alarmService = alarmService;

        this.kafkaManagerProperties = new KafkaManagerProperties();
        this.kafkaManagerProperties.setBootstrapServers(kafkaManagerProperties.getBootstrapServers());
        this.kafkaManagerProperties.setSchemaRegistryUrl(kafkaManagerProperties.getSchemaRegistryUrl());
        this.kafkaManagerProperties.setSender(kafkaManagerProperties.getSender());
        this.kafkaManagerProperties.setAlarm(kafkaManagerProperties.getAlarm());
        var listenerProps  = new KafkaManagerProperties.ListenerProperties();
        listenerProps.setGroupId(kafkaManagerProperties.getListener().getGroupId());
        listenerProps.setCompactEnabled(false);
        listenerProps.setSeekToEnd(false);
        this.kafkaManagerProperties.setListener(listenerProps);
    }

    public Evo getEvo(SessionToServiceDTO dto) {
        if (!multitoneEvo.containsKey(dto.getSessionId())) {
            log.info("Не нашли сущность EvoCore для модельной сессии {}", dto.getSessionId());
        }
        return multitoneEvo.computeIfAbsent(dto.getSessionId(), sId -> initEvoForModelSession(dto)).getFirst();
    }

    private Pair<Evo, Runnable> initEvoForModelSession(SessionToServiceDTO dto) {
        var modelSessionId = dto.getSessionId();
        log.info("Создаём новую сущность EvoCore для модельной сессии {}", modelSessionId);
        String sessionTopicValue = dto.getValueTopic();
        String sessionTopicAlarm = dto.getAlarmTopic();
        var producer = producerFactory.copyWithConfigurationOverride(Map.of()).createProducer();
        var kafkaTnMsgSender = new ModellingKafkaTnMsgSender(
                sessionTopicValue, producer, false);
        var kafkaManager = new KafkaManager(kafkaListenerContainerFactory, kafkaTnMsgSender, kafkaManagerProperties);
        KafkaServiceImpl kafkaServiceForValue = new KafkaServiceImpl(kafkaManager);
        var lastValueService = new FlatLastValueServiceImpl();
        var valueSubscriptionManager = new KafkaSubscriptionManager<>(
                k -> k,
                tags -> Set.of(sessionTopicValue),
                true,
                kafkaServiceForValue,
                lastValueService,
                tagInfoStore,
                0,
                List.of(sessionTopicValue),
                false
        );

        AlarmKafkaService alarmKafkaService = getAlarmKafkaService();
        var lastAlarmService = new FlatLastValueServiceImpl();
        var alarmSubscriptionManager = new KafkaSubscriptionManager<>(
                k -> k,
                ignored -> {
                    return Set.of(sessionTopicAlarm);
                },
                false,
                alarmKafkaService,
                lastAlarmService,
                tagInfoStore,
                0,
                List.of(),
                false
        );

        DirectOutputService dosForValue = getDirectOutputServiceForValue(kafkaServiceForValue);

        var alarmModelService = new ModelAlarmService(modelSessionId, dto.getLus(), dto.getStartTime().toInstant().toEpochMilli(), alarmService, tagInfoStore);
        var evoCore = new EvoCore(
                //версия с переопределением топика
                valueSubscriptionManager,
                //версия с переопределением топика
                alarmSubscriptionManager,
                //версия с переопределением топика
                dosForValue,
                lastValueService,
                //Скорее всего не потребуется для ближайших задач
                new DataManagerMetadataWrapper(new MockedDataManagerService(new MockedTagInfoStore()), metadataService),
                //Лазить в иторию из истории - отчасти необязательная фича для Алгоритмов, или для плеера в плеере, что тоже пока не требуется
                new MockedValueHistoryService(1000),
                new MockedAlarmHistoryService(),
                alarmModelService,
                environment,
                consensusService,
                //версия с переопределением топика
                dosForValue,
                new MockEvoHealth()
        );
        EvoCoreDelegated evoCoreDelegated = new EvoCoreDelegated(evoCore, dto);
        return Pair.of(evoCoreDelegated, () -> {
            log.info("Освобождаем ресурсы сессии [{}]", modelSessionId);
            var totalSteps = 7;
            var step = 0;
            log.info("[{}] {}/{}  directOutputService", modelSessionId, ++step, totalSteps);
            dosForValue.stop();
            log.info("[{}] {}/{}  valueSubscriptionManager", modelSessionId, ++step, totalSteps);
            valueSubscriptionManager.destroy();
            log.info("[{}] {}/{}  alarmSubscriptionManager", modelSessionId, ++step, totalSteps);
            alarmSubscriptionManager.destroy();
            log.info("[{}] {}/{}  kafkaService", modelSessionId, ++step, totalSteps);
            kafkaServiceForValue.stopListener(sessionTopicValue);
            kafkaServiceForValue.stopLastValueListener(sessionTopicValue);
            log.info("[{}] {}/{}  kafkaTnMsgSender", modelSessionId, ++step, totalSteps);
            kafkaTnMsgSender.destroy();
            log.info("[{}] {}/{}  producer", modelSessionId, ++step, totalSteps);
            evoCoreDelegated.close();
            log.info("[{}] {}/{} Отпустили подписки core", modelSessionId, ++step, totalSteps);
            producer.close(Duration.ofSeconds(0));
            log.info("Освободили ресурсы сессии [{}]", modelSessionId);

        });
    }

    @NotNull
    private AlarmKafkaService getAlarmKafkaService() {
        var alarmKafkaManager = new AlarmKafkaManager(kafkaAlarmListenerContainerFactory, kafkaManagerProperties);
        var alarmKafkaService = new AlarmKafkaService(alarmKafkaManager);
        return alarmKafkaService;
    }

    @NotNull
    private DirectOutputService getDirectOutputServiceForValue(KafkaServiceImpl kafkaServiceForValue) {
        var kafkaSender = new KafkaSender(kafkaServiceForValue);
        var dos = new DirectOutputService(meterRegistry, List.of(kafkaSender), this.defaultWriteErrorStrategy, this.retryInterval);
        return dos;
    }


    public Set<Long> getExistingSessionIds() {
        return multitoneEvo.keySet();
    }

    public boolean freeSession(SessionToServiceDTO sessionDto) {
        var sessionId = sessionDto.getSessionId();
        var evoCoreData = multitoneEvo.get(sessionId);
        if (evoCoreData != null) {
            try {
                evoCoreData.getSecond().run();
            } catch (Exception e) {
                log.error("Не удалось освободить ресурсы от сессии " + sessionId);
                throw new RuntimeException(e);
            }
            multitoneEvo.remove(sessionId);
            log.info("Удалили сущность EvoCore для сессии {}", sessionId);
        } else {
            log.info("Не пришлось удалять EvoCore для сессии {}, уже не существовало", sessionId);
        }
        return true;
    }
}
