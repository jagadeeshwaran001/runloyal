package com.runloyal.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "service_staff")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceStaffEntity {

    @EmbeddedId
    private ServiceStaffId id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    public ServiceStaffEntity(UUID tenantId, UUID serviceId, UUID staffId) {
        this.tenantId = tenantId;
        this.id = new ServiceStaffId(serviceId, staffId);
    }

    @Embeddable
    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    @AllArgsConstructor
    public static class ServiceStaffId implements Serializable {
        @Column(name = "service_id", nullable = false)
        private UUID serviceId;

        @Column(name = "staff_id", nullable = false)
        private UUID staffId;
    }
}
