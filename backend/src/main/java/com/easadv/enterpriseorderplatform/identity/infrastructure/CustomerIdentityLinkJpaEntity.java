package com.easadv.enterpriseorderplatform.identity.infrastructure;
import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
@Entity @Table(name="customer_identity_link",schema="identity")
@IdClass(CustomerIdentityLinkJpaEntity.IdentityKey.class)
public public class CustomerIdentityLinkJpaEntity {
 @Id @Column(nullable=false,length=512) private String issuer;
 @Id @Column(nullable=false,length=255) private String subject;
 @Column(name="customer_id",nullable=false,unique=true) private UUID customerId;
 @Column(name="created_at",nullable=false) private Instant createdAt;
 protected CustomerIdentityLinkJpaEntity() {}
 CustomerIdentityLinkJpaEntity(String issuer,String subject,UUID customerId,Instant createdAt) {
  this.issuer=issuer;this.subject=subject;this.customerId=customerId;this.createdAt=createdAt;
 }
 UUID customerId() { return customerId; }
 public static final class IdentityKey implements Serializable {
  private String issuer; private String subject;
  public IdentityKey() {}
  public IdentityKey(String issuer,String subject) { this.issuer=issuer;this.subject=subject; }
  @Override public boolean equals(Object o) {
   if(this==o)return true; if(!(o instanceof IdentityKey k))return false;
   return Objects.equals(issuer,k.issuer)&&Objects.equals(subject,k.subject);
  }
  @Override public int hashCode() { return Objects.hash(issuer,subject); }
 }
}
