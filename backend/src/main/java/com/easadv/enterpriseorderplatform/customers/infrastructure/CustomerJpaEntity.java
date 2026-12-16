package com.easadv.enterpriseorderplatform.customers.infrastructure;
import com.easadv.enterpriseorderplatform.customers.domain.*;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="customer_profile",schema="customers")
public class CustomerJpaEntity {
 @Id private UUID id;
 @Enumerated(EnumType.STRING) @Column(name="customer_type",nullable=false,length=20) private CustomerType type;
 @Column(name="full_name",length=200) private String fullName;
 @Column(name="legal_name",length=200) private String legalName;
 @Column(name="trade_name",length=200) private String tradeName;
 @Column(name="tax_identifier",nullable=false,unique=true,length=14) private String taxIdentifier;
 @Column(nullable=false,length=254) private String email;
 @Column(nullable=false,length=30) private String phone;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=10) private CustomerStatus status;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 @Column(name="updated_at",nullable=false) private Instant updatedAt;
 protected CustomerJpaEntity() {}
 public static CustomerJpaEntity from(Customer c) {
  var e=new CustomerJpaEntity();e.id=c.id();e.type=c.type();e.fullName=c.fullName();
  e.legalName=c.legalName();e.tradeName=c.tradeName();e.taxIdentifier=c.taxIdentifier();
  e.email=c.email();e.phone=c.phone();e.status=c.status();e.createdAt=c.createdAt();e.updatedAt=c.updatedAt();return e;
 }
 public Customer toDomain() {
  return new Customer(id,type,fullName,legalName,tradeName,taxIdentifier,email,phone,status,createdAt,updatedAt);
 }
}
