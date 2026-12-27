package com.novasys.school.support.repository;

import com.novasys.school.support.entity.SupportMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SupportMessageRepository extends JpaRepository<SupportMessage, Long> {

    /** One ticket's whole timeline, oldest line first, which is how both apps show it. */
    List<SupportMessage> findByTicketIdOrderBySentAtAscIdAsc(Long ticketId);
}
