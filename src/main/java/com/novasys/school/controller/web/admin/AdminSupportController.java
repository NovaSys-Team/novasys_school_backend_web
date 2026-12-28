package com.novasys.school.controller.web.admin;

import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;
import com.novasys.school.support.exception.SupportException;
import com.novasys.school.support.service.AdminSupportService;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.security.Principal;

/**
 * The admin console's support pages, built the same way as
 * {@link AdminPaymentsController}: server-rendered Thymeleaf inside the shared
 * admin layout, sitting behind {@code AdminSecurityConfig}, which already limits
 * {@code /admin/**} to signed-in ADMIN accounts and keeps CSRF on for the forms.
 */
@Controller
public class AdminSupportController {

    private final AdminSupportService service;

    public AdminSupportController(AdminSupportService service) {
        this.service = service;
    }

    /** Every ticket, with the two optional filters the page offers. */
    @GetMapping("/admin/support")
    public String support(@RequestParam(required = false) TicketStatus status,
                          @RequestParam(required = false) TicketRaiser role,
                          Model model) {
        model.addAttribute("activePage", "support");
        model.addAttribute("pageTitle", "Support");
        model.addAttribute("pageSubtitle", "Complaints and service requests from parents and drivers");
        model.addAttribute("hideHeaderActions", true);
        model.addAttribute("support", service.list(status, role));
        return "admin/support";
    }

    /** One ticket and its whole timeline, with the reply box and the status form. */
    @GetMapping("/admin/support/{id}")
    public String ticket(@PathVariable Long id,
                         @RequestParam(required = false) String error,
                         Model model) {
        model.addAttribute("activePage", "support");
        model.addAttribute("pageTitle", "Support");
        model.addAttribute("hideHeaderActions", true);
        model.addAttribute("ticket", service.get(id));
        model.addAttribute("error", error);
        return "admin/support-ticket";
    }

    /** Adds an admin reply. The status is not touched. */
    @PostMapping("/admin/support/{id}/reply")
    public String reply(@PathVariable Long id, @RequestParam String text, Principal principal) {
        if (text == null || text.trim().isEmpty()) {
            return "redirect:/admin/support/" + id + "?error=Write+a+reply+first";
        }
        service.reply(id, principal == null ? null : principal.getName(), text);
        return "redirect:/admin/support/" + id;
    }

    /** Moves the ticket to a new status and records it on the timeline. */
    @PostMapping("/admin/support/{id}/status")
    public String changeStatus(@PathVariable Long id,
                               @RequestParam TicketStatus status,
                               @RequestParam(required = false) String note,
                               Principal principal) {
        service.changeStatus(id, status, principal == null ? null : principal.getName(), note);
        return "redirect:/admin/support/" + id;
    }

    @ExceptionHandler(SupportException.class)
    public ResponseEntity<String> supportError(SupportException error) {
        return ResponseEntity.status(error.getStatus()).body(error.getMessage());
    }
}
