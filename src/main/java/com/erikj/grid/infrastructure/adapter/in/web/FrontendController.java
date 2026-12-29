package com.erikj.grid.infrastructure.adapter.in.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class FrontendController {

    @GetMapping("/")
    public String home() {
        return "forward:/index.html";
    }

    @GetMapping("/admin")
    public String administration() {
        return "forward:/admin.html";
    }

    @GetMapping("/grid/{gridId}")
    public String grid() {
        return "forward:/grid.html";
    }
}
