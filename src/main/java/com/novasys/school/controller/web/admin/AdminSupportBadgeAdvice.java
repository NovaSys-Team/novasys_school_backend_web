package com.novasys.school.controller.web.admin;

import com.novasys.school.support.service.AdminSupportService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Puts the open-ticket count on the model of every admin page.
 *
 * <p>The sidebar is one shared fragment rendered by all of them, so the Support
 * badge needs its number everywhere, not only on the support page itself. This is
 * the only way to feed a shared fragment without editing every admin controller.
 *
 * <p>"Open" means not RESOLVED, APPROVED or REJECTED. The badge is hidden when
 * the count is zero.
 *
 * <p>The service is taken as an {@link ObjectProvider} on purpose. A sliced
 * {@code @WebMvcTest} of one admin page loads every {@code @ControllerAdvice} but
 * none of the services, so asking for the service directly would stop those tests
 * starting at all. When it is missing the count is simply zero and the badge is
 * hidden; in the real application the service is always there.
 */
@ControllerAdvice(basePackages = "com.novasys.school.controller.web.admin")
public class AdminSupportBadgeAdvice {

    private final ObjectProvider<AdminSupportService> service;

    public AdminSupportBadgeAdvice(ObjectProvider<AdminSupportService> service) {
        this.service = service;
    }

    @ModelAttribute("openSupportTickets")
    public long openSupportTickets() {
        AdminSupportService adminSupportService = service.getIfAvailable();
        return adminSupportService == null ? 0L : adminSupportService.countOpen();
    }
}
