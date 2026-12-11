package tnt.evo.hydro.calculation.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import tnt.evo.hydro.calculation.AlgoManager;
import tnt.evo.hydro.calculation.dto.SessionToServiceDTO;
import tnt.evo.hydro.calculation.utils.RequireServerReady;

@Slf4j
@RestController
@Tag(name = "SessionsController", description = "Данные о модельных сессиях для интеграции с Сервисом Истории и Моделирования")
@CrossOrigin(origins = "#{'${server.allowed-origins}'}")
@RequireServerReady
@RequestMapping("/v1/sessions")
@RequiredArgsConstructor
public class SessionsController {
    private final AlgoManager algoManager;

    @Operation(summary = "Вывод перечня всех сессий")
    @GetMapping("/list")
    public Map<Long, String> getSessionsList() {
        return algoManager.getExistingSessionIds();
    }

    @Operation(summary = "Вывод информации о сессии по её ID")
    @GetMapping("/{id}")
    public SessionToServiceDTO getSessionInfo(@PathVariable Long id) {
        return algoManager.getSessionInfo(id);
    }

    @Operation(summary = "Создание сессии")
    @PostMapping("/start")
    public void createSession(@RequestBody SessionToServiceDTO dto) {
        algoManager.createSession(dto);
    }

    @Operation(summary = "Закрытие сессии по её ID")
    @PostMapping("/close/{id}")
    public boolean freeSession(@PathVariable Long id) {
        return algoManager.freeSession(id);
    }

}
