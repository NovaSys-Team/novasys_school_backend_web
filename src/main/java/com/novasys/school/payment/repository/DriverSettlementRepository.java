package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.DriverSettlement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface DriverSettlementRepository extends JpaRepository<DriverSettlement, Long> {

    /** The one settlement a driver has for a month, if it has been built yet. */
    Optional<DriverSettlement> findByDriverIdAndSettlementMonth(Long driverId, LocalDate settlementMonth);

    /** Past settlements only: everything before the given month, newest first. */
    List<DriverSettlement> findByDriverIdAndSettlementMonthLessThanOrderBySettlementMonthDesc(
            Long driverId, LocalDate beforeMonth);

    Optional<DriverSettlement> findBySettlementCode(String settlementCode);
}
