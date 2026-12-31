package com.novasys.school.controller.web.admin;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminDashboardController {

    @GetMapping("/admin/dashboard")
    public String dashboard(Model model) {
        AdminOverview overview = AdminOverview.sample();
        model.addAttribute("activePage", "overview");
        model.addAttribute("pageTitle", "Overview");
        model.addAttribute("pageHeading", overview.greeting());
        model.addAttribute("pageEyebrow", overview.dateLabel());
        model.addAttribute("overview", overview);
        return "admin/dashboard";
    }
}
