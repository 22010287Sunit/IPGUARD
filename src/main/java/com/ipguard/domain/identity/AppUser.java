package com.ipguard.domain.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "app_user", uniqueConstraints = {
        @UniqueConstraint(name = "uq_app_user_email", columnNames = "email"),
        @UniqueConstraint(name = "uq_app_user_identity", columnNames = {"identity_issuer", "identity_subject"})
}, indexes = {
        @Index(name = "ix_app_user_account_status", columnList = "account_status")
})
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "email", nullable = false, length = 320)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 200)
    private String displayName;

    @Column(name = "account_status", nullable = false, length = 20)
    private String accountStatus;

    @Column(name = "identity_issuer", length = 255)
    private String identityIssuer;

    @Column(name = "identity_subject", length = 255)
    private String identitySubject;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "timestamp(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "timestamp(6)")
    private Instant updatedAt;

    @Column(name = "last_login_at", columnDefinition = "timestamp(6)")
    private Instant lastLoginAt;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_at", columnDefinition = "timestamp(6)")
    private Instant lockedAt;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    protected AppUser() {
    }

    public AppUser(String email, String passwordHash, String displayName, String accountStatus) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.accountStatus = accountStatus;
    }

    public Long getUserId() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getAccountStatus() {
        return accountStatus;
    }

    public Instant getCreatedAt() { return createdAt; }

    public Instant getLastLoginAt() { return lastLoginAt; }

    public int getFailedLoginAttempts() { return failedLoginAttempts; }

    public Instant getLockedAt() { return lockedAt; }

    public boolean isMustChangePassword() { return mustChangePassword; }

    public void setAccountStatus(String accountStatus) { this.accountStatus = accountStatus; }

    public void setMustChangePassword(boolean mustChangePassword) { this.mustChangePassword = mustChangePassword; }
}
