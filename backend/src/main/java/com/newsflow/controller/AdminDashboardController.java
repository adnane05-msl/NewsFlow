package com.newsflow.controller;

import com.newsflow.dto.CategoryStatsDto;
import com.newsflow.dto.DashboardStatsDto;
import com.newsflow.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Administration - Dashboard", description = "Statistiques générales et agrégations MongoDB")
public class AdminDashboardController {

    private final DashboardService dashboardService;

    public AdminDashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Récupérer les indicateurs généraux du tableau de bord")
    public DashboardStatsDto dashboard() {
        return dashboardService.getDashboardStats();
    }

    @GetMapping("/stats/categories")
    @Operation(summary = "Statistiques par rubrique via pipeline d'agrégation MongoDB")
    public List<CategoryStatsDto> categoryStats() {
        return dashboardService.getCategoryStats();
    }
}
