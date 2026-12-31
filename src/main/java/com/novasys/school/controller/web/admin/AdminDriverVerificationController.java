package com.novasys.school.controller.web.admin;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminDriverVerificationController {

    @GetMapping("/admin/drivers/verification")
    public String driverVerification(Model model) {
        model.addAttribute("activePage", "driver-verification");
        model.addAttribute("pageTitle", "Driver verification");
        model.addAttribute("pageSubtitle", "Check identity, licence and vehicle before a driver can take students.");
        model.addAttribute("hideHeaderActions", true);
        model.addAttribute("verification", AdminDriverVerification.sample());
        return "admin/driver-verification";
    }
}
