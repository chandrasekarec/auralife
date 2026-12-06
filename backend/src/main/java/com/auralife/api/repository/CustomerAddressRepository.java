package com.auralife.api.repository;

import com.auralife.api.entity.CustomerAddress;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddress, UUID> {
}
