package com.easadv.enterpriseorderplatform.identity.infrastructure;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface CustomerIdentityLinkJpaRepository extends JpaRepository<CustomerIdentityLinkJpaEntity,CustomerIdentityLinkJpaEntity.IdentityKey> {
 Optional<CustomerIdentityLinkJpaEntity> findByIssuerAndSubject(String issuer,String subject);
}
