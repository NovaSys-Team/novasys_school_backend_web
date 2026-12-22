package com.novasys.school.controller.web.admin;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AdminAuthController {

    @GetMapping("/admin/sign-in")
    public String signIn(@RequestParam(name = "error", required = false) String error,
                         @RequestParam(name = "signed-out", required = false) String signedOut,
                         Model model) {
        if (error != null) {
            model.addAttribute("statusMessage", "That email or password isn't right.");
            model.addAttribute("statusTone", "error");
        } else if (signedOut != null) {
            model.addAttribute("statusMessage", "You have signed out.");
            model.addAttribute("statusTone", "info");
        }
        return "admin/sign-in";
    }
}
