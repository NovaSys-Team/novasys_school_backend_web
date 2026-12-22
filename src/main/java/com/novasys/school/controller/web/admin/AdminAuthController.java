package com.novasys.school.controller.web.admin;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminAuthController {

    @GetMapping("/admin/sign-in")
    public String signIn() {
        return "admin/sign-in";
    }
}
