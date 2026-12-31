package com.novasys.school.controller.web.admin;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminReportsController {

    @GetMapping("/admin/reports")
    public String reports(Model model) {
        model.addAttribute("activePage", "reports");
        model.addAttribute("pageTitle", "Reports");
        model.addAttribute("pageSubtitle", "Pick a report, set the dates and download");
        model.addAttribute("hideHeaderActions", true);
        model.addAttribute("reports", AdminReports.sample());
        return "admin/reports";
    }
}
