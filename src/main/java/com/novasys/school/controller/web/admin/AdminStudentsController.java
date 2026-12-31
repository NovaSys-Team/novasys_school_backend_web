package com.novasys.school.controller.web.admin;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminStudentsController {

    @GetMapping("/admin/students")
    public String students(Model model) {
        AdminStudents students = AdminStudents.sample();
        model.addAttribute("activePage", "students-vehicles");
        model.addAttribute("pageTitle", "Students");
        model.addAttribute("pageSubtitle", students.summary());
        model.addAttribute("hideHeaderActions", true);
        model.addAttribute("headerButton", "Export list");
        model.addAttribute("roster", students);
        return "admin/students";
    }
}
