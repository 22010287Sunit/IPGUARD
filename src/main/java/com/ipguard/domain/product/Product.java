package com.ipguard.domain.product;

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
@Table(name = "product", uniqueConstraints =
        @UniqueConstraint(name = "uq_product_product_code", columnNames = "product_code"),
        indexes = @Index(name = "ix_product_name", columnList = "name"))
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "product_code", nullable = false, length = 100)
    private String productCode;

    @Column(name = "name", nullable = false, length = 250)
    private String name;

    @Column(name = "ingredient", length = 250)
    private String ingredient;

    @Column(name = "strength", length = 100)
    private String strength;

    @Column(name = "dosage_form", length = 100)
    private String dosageForm;

    @Column(name = "route", length = 100)
    private String route;

    @Column(name = "development_code", length = 100)
    private String developmentCode;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_by_user_id", nullable = false)
    private Long createdByUserId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "timestamp(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "timestamp(6)")
    private Instant updatedAt;

    protected Product() { }

    public Product(String productCode, String name, String ingredient, String strength,
                   String dosageForm, String route, String developmentCode, Long createdByUserId) {
        this.productCode = productCode;
        this.name = name;
        this.ingredient = ingredient;
        this.strength = strength;
        this.dosageForm = dosageForm;
        this.route = route;
        this.developmentCode = developmentCode;
        this.status = "ACTIVE";
        this.createdByUserId = createdByUserId;
    }

    public void update(String productCode, String name, String ingredient, String strength,
                       String dosageForm, String route, String developmentCode) {
        this.productCode = productCode;
        this.name = name;
        this.ingredient = ingredient;
        this.strength = strength;
        this.dosageForm = dosageForm;
        this.route = route;
        this.developmentCode = developmentCode;
    }

    public void archive() { this.status = "ARCHIVED"; }
    public Long getProductId() { return productId; }
    public String getProductCode() { return productCode; }
    public String getName() { return name; }
    public String getIngredient() { return ingredient; }
    public String getStrength() { return strength; }
    public String getDosageForm() { return dosageForm; }
    public String getRoute() { return route; }
    public String getDevelopmentCode() { return developmentCode; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
