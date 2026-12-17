package com.auralife.api.controller;

import com.auralife.api.service.AdminExecutiveDashboardService;
import com.auralife.api.time.IndiaTime;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/executive-dashboard")
public class AdminExecutiveDashboardController {
    private final AdminExecutiveDashboardService service;
    public AdminExecutiveDashboardController(AdminExecutiveDashboardService service) { this.service=service; }
    @GetMapping
    public Map<String,Object> dashboard(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to) {
        LocalDate end=to==null?LocalDate.now(IndiaTime.ZONE):to;
        return service.dashboard(from==null?end.minusDays(29):from,end);
    }
}
