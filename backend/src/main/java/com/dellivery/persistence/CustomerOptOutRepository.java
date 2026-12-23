package com.dellivery.persistence;

import java.util.UUID;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface CustomerOptOutRepository
        extends Repository<CustomerOptOutEntity, UUID> {

    CustomerOptOutEntity save(CustomerOptOutEntity entity);

    boolean existsByTenantIdAndCustomerKey(
            String tenantId,
            String customerKey);

    Optional<CustomerOptOutEntity> findByTenantIdAndCustomerKey(
            String tenantId,
            String customerKey);

    long countByTenantId(String tenantId);
}