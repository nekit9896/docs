package tnt.evo.hydro.calculation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tnt.evo.hydro.calculation.alg.*;
import tnt.evo.hydro.calculation.dto.AlgoStatus;
import tnt.evo.hydro.calculation.dto.SessionToServiceDTO;
import tnt.evo.hydro.calculation.modelling.ModelEvoApiManager;
import tnt.evo.hydro.calculation.prop.MtProps;
import tnt.evo.hydro.calculation.utils.PressureFormatter;
import tnt.evo.hydro.calculation.service.PlanScanner;
import tnt.evoscada.api.Evo;
import tnt.evoscada.manager.app.EvoService;
import tnt.tnscada.core.meta.config.MetaDataProperties;

@Service
@Slf4j
@RequiredArgsConstructor
public class AlgoManager implements EvoService {
    private final Evo evo;
    private final ModelEvoApiManager evoApiManager;
    private final MetaDataProperties metaDataProperties;
    private final MtProps mtProps;
    private final PlanScanner planScanner;
    private final PressureFormatter pressureFormatter;

    private ConcurrentHashMap<Long, Collection<BaseAlgorithm>> multitoneAlgos = new ConcurrentHashMap<>();
    private ConcurrentHashMap<Long, SessionToServiceDTO> sessions = new ConcurrentHashMap<>();

    @Override
    public void start() {
        planScanner.initScanner();
       if (initBunchOfAlgorithms(evo) != null) {
           log.info("Startup OK");
       } else {
           log.error("Startup error, terminating");
           System.exit(-1);
       }
    }

    private Collection<BaseAlgorithm> initBunchOfAlgorithms(Evo evo) {
        var algos = new ArrayList<BaseAlgorithm>();
        var statuses = new ArrayList<AlgoStatus>();
        try {
            algos.add(new ChecklistAlg(evo, metaDataProperties));
            algos.add(new LuTracingAlg(evo));
            algos.add(new PumpingPlanAlg(evo));
            algos.add(new LuDataThinningAlg(evo, mtProps));
            algos.add(new KipHeightAlg(evo));
            algos.add(new LuMaxAllowablePAlg(evo, mtProps, pressureFormatter));
            algos.add(new LuCarrierHeadDefAlg(evo, mtProps));
            algos.add(new KipHeadAlg(evo));
            algos.add(new LuAlmKipAllLinkAlg(evo, mtProps));
            algos.add(new LuAlmKipCountLinkAlg(evo, mtProps));
            algos.add(new LuCounterKipAlg(evo));
            algos.add(new LuIndicatorControlAlg(evo, mtProps));
            algos.add(new LuIndicatorLinkAlg(evo, mtProps));
            algos.add(new LuDiffQAlg(evo, mtProps));
            algos.add(new KipHeadDeltaPressAlg(evo));
            algos.add(new KipAlarmsAlg(evo));
            algos.add(new KipPressRangeAlg(evo));
            algos.add(new GrzdvStateAlg(evo, mtProps));
            algos.add(new SgluPartGrzdvActivityAlg(evo, mtProps));
            algos.add(new KipStationAlg(evo));
            algos.add(new LuStationAlg(evo));
            algos.add(new LuGravitySegsAlg(evo));
            algos.add(new KipAlmDevRangeMaxMinAlg(evo));
            algos.add(new LuAutoControlTimeLeftAlg(evo));
            algos.add(new LuAutoControlCanceResetlAlg(evo, mtProps));
            algos.add(new SgluVisibleAlg(evo, mtProps));
            algos.add(new KipVisibleAlg(evo));
            algos.add(new KipPressRateAlg(evo));
            algos.add(new LuPressRateAlmAlg(evo));
            algos.add(new LuRoDistribAlg(evo, mtProps));
            algos.add(new UrAlmDevRangeMaxMinAlg(evo, mtProps));
            algos.add(new UrQVmomDeltaAlg(evo));
            algos.add(new LuAutoControlOnAlg(evo, mtProps));
            algos.add(new LuAutoControlOffAlg(evo, mtProps));
            algos.add(new LuAlmPressDevAlg(evo, mtProps, pressureFormatter));
            algos.add(new LuAlmDevHeadCarrierAlg(evo));
            algos.add(new LuControlUnsetAlg(evo, mtProps));
            algos.add(new LuControlSetAlg(evo, mtProps));
            algos.add(new LuUnifiedAlg(evo));
            algos.add(new LuNewControlTimeAlg(evo));
            algos.add(new DisableAndRemontStatusAlg(evo));
            algos.forEach(a -> {
                statuses.add(a.run());
            });
            return algos;
        } catch (Exception e) {
            destroyAlgos(algos);
            return null;
        } finally {
            var sb = new StringBuilder("Сводная информация по запуску алгоритмов: ");
            statuses.forEach(status -> sb.append("\n").append(status));
            log.info(sb.toString());
        }
    }

    private static void destroyAlgos(Collection<BaseAlgorithm> algos) {
        if (algos != null) {
            var evos = algos.stream().map(BaseAlgorithm::getEvo).collect(Collectors.toSet());
            algos.forEach(a -> a.destroy());
            // когда будет реализовано
            // evos.forEach(e -> e.destroy());
        }
    }

    @Override
    public void stop() {
        log.info("Stopping service");
    }

    public Map<Long, String> getExistingSessionIds() {
        return sessions.entrySet().stream()
                .collect(Collectors.toMap( e -> e.getKey(), e -> e.getValue().getMode()));
    }

    @Transactional
    public void createSession(SessionToServiceDTO dto) {
        log.info("Запрос на сессиию {}", dto.getSessionId());
        if (sessions.containsKey(dto.getSessionId()) ) {
            log.warn("Попытка создать сессию, которая уже существует с id={}", dto.getSessionId());
            if (!sessions.get(dto.getSessionId()).equals(dto)) {
                throw new RuntimeException("Уже есть сессия с id " + dto.getSessionId() + ", но с другими параметрами: " + sessions.get(dto.getSessionId()).toString());
            }
        }
        var id = dto.getSessionId();
        if (!multitoneAlgos.contains(id)) {
            log.info("Алгоритмов под сессию {} пока не существует", id);
            var evo = evoApiManager.getEvo(dto);
            log.info("Получили Evo для сессии {}", id);
            var newAlgos = initBunchOfAlgorithms(evo);
            log.info("Создали алгоритмы для сессии {}", id);
            if (newAlgos != null) {
                multitoneAlgos.put(id, newAlgos);
                sessions.put(id, dto);
            } else {
                throw new RuntimeException("Не удалось инициировать алгоритмы для сессии " + id);
            }
            try {
                Thread.sleep(3000); //время на самоинициацию циклических алгоритмов
            } catch (InterruptedException e) {
                log.warn("Не удалось выждать время");
            }
        }
    }

    @Transactional
    public boolean freeSession(Long id) {
        destroyAlgos(multitoneAlgos.remove(id));
        var sessionDto = sessions.get(id);
        evoApiManager.freeSession(sessionDto);
        sessions.remove(id);
        return true;
    }

    public SessionToServiceDTO getSessionInfo(Long id) {
        return sessions.get(id);
    }
}
