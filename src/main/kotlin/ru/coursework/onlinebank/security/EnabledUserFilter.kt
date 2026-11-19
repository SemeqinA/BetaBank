package ru.coursework.onlinebank.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter

class EnabledUserFilter(private val jdbc: JdbcTemplate) : OncePerRequestFilter() {
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication != null && authentication.isAuthenticated && authentication.name != "anonymousUser") {
            val enabled = jdbc.query(
                "SELECT enabled FROM bank_user WHERE login = ?",
                { rs, _ -> rs.getBoolean("enabled") }, authentication.name
            ).firstOrNull() == true
            if (!enabled) {
                request.getSession(false)?.invalidate()
                SecurityContextHolder.clearContext()
                if (request.servletPath.startsWith("/api/")) {
                    response.status = 401
                    response.contentType = "application/json"
                    response.writer.write("""{"status":401,"error":"Unauthorized","message":"Account disabled"}""")
                } else {
                    response.sendRedirect("/login?disabled")
                }
                return
            }
        }
        chain.doFilter(request, response)
    }
}
