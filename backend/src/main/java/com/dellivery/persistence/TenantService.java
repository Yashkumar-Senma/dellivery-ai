package com.dellivery.persistence;

import jakarta.validation.Validator;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantService {

    private static final Pattern TENANT_KEY = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{1,63}");
    private final TenantRepository tenantRepository;
    private final Validator validator;

    public TenantService(TenantRepository tenantRepository, Validator validator) {
        this.tenantRepository = tenantRepository;
        this.validator = validator;
    }

    @Transactional
    public TenantEntity register(String tenantId, String displayName) {
        if (tenantId == null || !TENANT_KEY.matcher(tenantId).matches()
                || displayName == null || displayName.isBlank() || displayName.length() > 160) {
            throw new IllegalArgumentException("Invalid tenant registration");
        }
        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseGet(() -> new TenantEntity(tenantId, displayName.trim()));
        if (tenantRepository.existsById(tenantId)) {
            tenant.setDisplayName(displayName.trim());
            tenant.setActive(true);
        }
        if (!validator.validate(tenant).isEmpty()) {
            throw new IllegalArgumentException("Invalid tenant registration");
        }
        return tenantRepository.save(tenant);
    }
}
