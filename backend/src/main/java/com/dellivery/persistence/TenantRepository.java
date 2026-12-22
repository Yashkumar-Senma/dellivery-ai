package com.dellivery.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TenantRepository extends JpaRepository<TenantEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select tenant from TenantEntity tenant where tenant.tenantId = :tenantId and tenant.active = true")
    Optional<TenantEntity> findActiveForUpdate(@Param("tenantId") String tenantId);
}
