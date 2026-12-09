package com.example.musictournament.detective.simulation;

import com.example.musictournament.detective.simulation.PlaytestSimulationService.SimulationSummaryDto;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/detective/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
public class PlaytestController {

    private final PlaytestSimulationService simulationService;

    public PlaytestController(PlaytestSimulationService simulationService) {
        this.simulationService = simulationService;
    }

    @GetMapping("/cases/{id}/simulations")
    public SimulationSummaryDto getSimulations(
            @PathVariable Long id,
            @RequestParam(required = false) Long versionId
    ) {
        return simulationService.getSimulationSummary(id, versionId);
    }

    @PostMapping("/cases/{id}/simulate")
    @PreAuthorize("hasRole('ADMIN')")
    public SimulationSummaryDto runSimulation(
            @PathVariable Long id,
            @RequestParam(required = false) Long versionId
    ) {
        return simulationService.runAllPersonas(id, versionId);
    }
}
