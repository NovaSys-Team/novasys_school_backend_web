package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.DriverSettlementLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DriverSettlementLineRepository extends JpaRepository<DriverSettlementLine, Long> {

    /** What one settlement was made up of. */
    List<DriverSettlementLine> findBySettlementId(Long settlementId);

    /** Clears a DRAFT settlement's lines before they are written again. */
    void deleteBySettlementId(Long settlementId);

    /** Stops the same invoice line being counted in a settlement twice. */
    boolean existsBySettlementIdAndInvoiceLineId(Long settlementId, Long invoiceLineId);
}
