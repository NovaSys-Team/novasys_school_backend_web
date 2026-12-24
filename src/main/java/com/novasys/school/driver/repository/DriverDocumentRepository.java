package com.novasys.school.driver.repository;

import com.novasys.school.driver.entity.DocumentStatus;
import com.novasys.school.driver.entity.DocumentType;
import com.novasys.school.driver.entity.DriverDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DriverDocumentRepository extends JpaRepository<DriverDocument, Long> {

    List<DriverDocument> findByDriverId(Long driverId);

    Optional<DriverDocument> findByDriverIdAndDocumentType(Long driverId, DocumentType type);

    long countByDriverId(Long driverId);

    long countByDriverIdAndDocumentStatus(Long driverId, DocumentStatus status);
}
