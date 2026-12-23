package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.DriverBankAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DriverBankAccountRepository extends JpaRepository<DriverBankAccount, Long> {

    /** The account a driver is currently paid into. */
    Optional<DriverBankAccount> findByDriverIdAndIsActiveTrue(Long driverId);
}
