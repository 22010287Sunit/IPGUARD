package com.ipguard.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "role", uniqueConstraints =
        @UniqueConstraint(name = "uq_role_role_key", columnNames = "role_key"))
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "role_id", nullable = false)
    private Long roleId;

    @Column(name = "role_key", nullable = false, length = 40)
    private String roleKey;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    protected Role() {
    }

    public Long getRoleId() {
        return roleId;
    }

    public String getRoleKey() {
        return roleKey;
    }
}
