package com.ipguard.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "user_role_assignment", indexes = {
        @Index(name = "ix_user_role_assignment_user_scope", columnList = "user_id, scope_type"),
        @Index(name = "ix_user_role_assignment_role", columnList = "role_id"),
        @Index(name = "ix_user_role_assignment_portfolio", columnList = "portfolio_id"),
        @Index(name = "ix_user_role_assignment_matter", columnList = "matter_id"),
        @Index(name = "ix_user_role_assignment_grantor", columnList = "granted_by_user_id")
})
public class UserRoleAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "assignment_id", nullable = false)
    private Long assignmentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_role_assignment_user"))
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_role_assignment_role"))
    private Role role;

    // V1 has this FK at the database level, but this slice does not model Portfolio as an entity.
    @Column(name = "portfolio_id")
    private Long portfolioId;

    // Group D adds this FK; V1 intentionally leaves the column unconstrained.
    @Column(name = "matter_id")
    private Long matterId;

    @Column(name = "scope_type", nullable = false, length = 20)
    private String scopeType;

    @CreationTimestamp
    @Column(name = "granted_at", nullable = false, updatable = false, columnDefinition = "timestamp(6)")
    private Instant grantedAt;

    @Column(name = "expires_at", columnDefinition = "timestamp(6)")
    private Instant expiresAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "granted_by_user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_role_assignment_grantor"))
    private AppUser grantedByUser;

    protected UserRoleAssignment() {
    }

    public UserRoleAssignment(AppUser user, Role role, String scopeType, AppUser grantedByUser) {
        this.user = user;
        this.role = role;
        this.scopeType = scopeType;
        this.grantedByUser = grantedByUser;
    }
}
