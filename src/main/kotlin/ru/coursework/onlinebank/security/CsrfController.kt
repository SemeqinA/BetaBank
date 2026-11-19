package ru.coursework.onlinebank.security

import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

data class CsrfView(val headerName: String, val token: String)

@RestController
class CsrfController {
    @GetMapping("/api/csrf")
    fun token(request: HttpServletRequest): CsrfView {
        val token = request.getAttribute(CsrfToken::class.java.name) as CsrfToken
        return CsrfView(token.headerName, token.token)
    }
}
