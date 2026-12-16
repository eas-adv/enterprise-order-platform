package com.easadv.enterpriseorderplatform.customers.infrastructure;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface CustomerJpaRepository extends JpaRepository<CustomerJpaEntity,UUID> {}
