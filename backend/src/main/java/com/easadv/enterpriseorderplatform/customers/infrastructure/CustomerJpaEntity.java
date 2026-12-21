package com.easadv.enterpriseorderplatform.customers.infrastructure;

import com.easadv.enterpriseorderplatform.customers.domain.Customer;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerType;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_profile", schema = "customers")
public class CustomerJpaEntity {
    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "customer_type", nullable = false, length = 20)
    private CustomerType type;

    @Column(name = "full_name", length = 200)
    private String fullName;

    @Column(name = "legal_name", length = 200)
    private String legalName;

    @Column(name = "trade_name", length = 200)
    private String tradeName;

    @Column(name = "tax_identifier", nullable = false, unique = true, length = 14)
    private String taxIdentifier;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CustomerStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CustomerJpaEntity() {
    }

    public static CustomerJpaEntity from(Customer customer) {
        var entity = new CustomerJpaEntity();
        entity.id = customer.id();
        entity.type = customer.type();
        entity.fullName = customer.fullName();
        entity.legalName = customer.legalName();
        entity.tradeName = customer.tradeName();
        entity.taxIdentifier = customer.taxIdentifier();
        entity.email = customer.email();
        entity.phone = customer.phone();
        entity.status = customer.status();
        entity.createdAt = customer.createdAt();
        entity.updatedAt = customer.updatedAt();
        return entity;
    }

    public Customer toDomain() {
        return new Customer(id, type, fullName, legalName, tradeName, taxIdentifier,
                email, phone, status, createdAt, updatedAt);
    }
}
