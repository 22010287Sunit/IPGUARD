package com.ipguard.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "permission", uniqueConstraints =
        @UniqueConstraint(name = "uq_permission_permission_key", columnNames = "permission_key"))
public class Permission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "permission_id", nullable = false)
    private Long permissionId;

    @Column(name = "permission_key", nullable = false, length = 40)
    private String permissionKey;

    @Column(name = "description", nullable = false, length = 300)
    private String description;

    protected Permission() {
    }

    public Long getPermissionId() {
        return permissionId;
    }

    public String getPermissionKey() {
        return permissionKey;
    }
}
