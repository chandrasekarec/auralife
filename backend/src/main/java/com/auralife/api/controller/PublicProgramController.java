package com.auralife.api.controller;

import com.auralife.api.dto.PublicProgramResponse;
import com.auralife.api.service.ProgramService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/programs")
public class PublicProgramController {
    private final ProgramService programService;

    public PublicProgramController(ProgramService programService) {
        this.programService = programService;
    }

    @GetMapping
    public List<PublicProgramResponse> list(@RequestParam(defaultValue = "en") String locale) {
        return programService.listPublished(locale);
    }

    @GetMapping("/{slug}")
    public PublicProgramResponse get(
        @PathVariable String slug,
        @RequestParam(defaultValue = "en") String locale
    ) {
        return programService.getPublished(slug, locale);
    }
}
