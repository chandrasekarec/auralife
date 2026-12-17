package com.auralife.api.controller;

import com.auralife.api.dto.PublicHolidayResponse;
import com.auralife.api.service.HolidayManagementService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/holidays")
public class PublicHolidayController {
    private final HolidayManagementService holidays;

    public PublicHolidayController(HolidayManagementService holidays) {
        this.holidays = holidays;
    }

    @GetMapping
    public List<PublicHolidayResponse> list(
        @RequestParam LocalDate from,
        @RequestParam LocalDate to
    ) {
        return holidays.publicHolidays(from, to);
    }
}
