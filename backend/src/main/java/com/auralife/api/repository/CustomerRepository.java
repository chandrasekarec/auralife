package com.auralife.api.repository;

import com.auralife.api.entity.Customer;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    Optional<Customer> findByUserId(UUID userId);

    Optional<Customer> findByPhoneE164(String phoneE164);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select customer from Customer customer where customer.user.id = :userId")
    Optional<Customer> findByUserIdForUpdate(@Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select customer from Customer customer where customer.phoneE164 = :phoneE164 and customer.user is null")
    Optional<Customer> findByPhoneE164ForUpdate(@Param("phoneE164") String phoneE164);
}
