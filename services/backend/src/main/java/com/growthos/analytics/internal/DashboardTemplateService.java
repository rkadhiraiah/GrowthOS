package com.growthos.analytics.internal;

import com.growthos.shared.web.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DashboardTemplateService {

    private final DashboardTemplateRepository repository;

    DashboardTemplateService(DashboardTemplateRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<AnalyticsDtos.TemplateResponse> listAll() {
        return repository.findAllByOrderByNameAsc().stream()
                .map(t -> new AnalyticsDtos.TemplateResponse(
                        t.getId(), t.getTemplateKey(), t.getName(), t.getDescription(),
                        t.getBusinessType(), t.getLayoutJson()
                )).toList();
    }

    @Transactional(readOnly = true)
    DashboardTemplateEntity requireByKey(String templateKey) {
        return repository.findByTemplateKey(templateKey.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("Dashboard template not found: " + templateKey));
    }
}
