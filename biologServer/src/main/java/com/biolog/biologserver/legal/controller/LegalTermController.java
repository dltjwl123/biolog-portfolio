package com.biolog.biologserver.legal.controller;

import com.biolog.biologserver.legal.dto.LegalTermResponse;
import com.biolog.biologserver.legal.service.LegalTermService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/legal/terms")
public class LegalTermController {
    private final LegalTermService legalTermService;

    public LegalTermController(LegalTermService legalTermService) {
        this.legalTermService = legalTermService;
    }

    @GetMapping
    public List<LegalTermResponse> findActiveTerms() {
        return legalTermService.findActiveTerms();
    }
}
