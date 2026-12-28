package com.novasys.school.support.repository;

import com.novasys.school.support.entity.SupportTicket;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {

    /** Every ticket one person raised, newest first. */
    List<SupportTicket> findByRaisedByIdOrderByCreatedAtDescIdDesc(Long raisedById);

    /**
     * One ticket, but only when this person raised it.
     *
     * <p>This is the ownership check for both mobile APIs. The id comes from the
     * caller's verified token, so somebody else's ticket simply finds nothing and
     * the caller is told it does not exist. A 403 would confirm the id is real.
     */
    Optional<SupportTicket> findByIdAndRaisedById(Long id, Long raisedById);

    boolean existsByTicketNo(String ticketNo);

    /**
     * Every ticket for the admin console, newest first, with both optional
     * filters applied. A null filter means "any".
     */
    @Query("""
           select t from SupportTicket t
           where (:status is null or t.status = :status)
             and (:role is null or t.raisedByRole = :role)
           order by t.createdAt desc, t.id desc
           """)
    List<SupportTicket> findForAdmin(@Param("status") TicketStatus status,
                                     @Param("role") TicketRaiser role);

    /** How many tickets still need admin work: anything not yet in a closed state. */
    long countByStatusIn(List<TicketStatus> statuses);
}
