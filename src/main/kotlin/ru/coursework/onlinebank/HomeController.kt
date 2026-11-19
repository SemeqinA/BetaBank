package ru.coursework.onlinebank

import org.springframework.stereotype.Controller
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping

@Controller
class HomeController {
    @GetMapping("/")
    fun home(authentication: Authentication): String =
        if (authentication.authorities.any { it.authority == "ROLE_ADMIN" }) {
            "redirect:/admin/index.html"
        } else {
            "redirect:/app/index.html"
        }
}
