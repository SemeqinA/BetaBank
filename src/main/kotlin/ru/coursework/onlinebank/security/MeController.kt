package ru.coursework.onlinebank.security

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

data class CurrentUserView(val id: Long, val login: String, val fullName: String, val role: String)

@RestController
class MeController(private val jdbc: JdbcTemplate) {
    @GetMapping("/api/me")
    fun me(authentication: Authentication): CurrentUserView = jdbc.queryForObject(
        "SELECT id, login, full_name, role FROM bank_user WHERE login = ?",
        { rs, _ -> CurrentUserView(
            rs.getLong("id"), rs.getString("login"), rs.getString("full_name"), rs.getString("role")
        ) },
        authentication.name
    )
}
