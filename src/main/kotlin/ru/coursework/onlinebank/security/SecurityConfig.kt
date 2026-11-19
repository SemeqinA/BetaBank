package ru.coursework.onlinebank.security

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.intercept.AuthorizationFilter
import org.springframework.jdbc.core.JdbcTemplate

@Configuration
class SecurityConfig {
    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun userDetailsService(jdbc: JdbcTemplate): UserDetailsService = UserDetailsService { login ->
        val users = jdbc.query(
            "SELECT login, password_hash, role, enabled FROM bank_user WHERE login = ?",
            { rs, _ ->
                User.withUsername(rs.getString("login"))
                    .password(rs.getString("password_hash"))
                    .roles(rs.getString("role"))
                    .disabled(!rs.getBoolean("enabled"))
                    .build()
            },
            login
        )
        users.firstOrNull() ?: throw UsernameNotFoundException("User not found")
    }

    @Bean
    fun securityFilterChain(http: HttpSecurity, jdbc: JdbcTemplate): SecurityFilterChain {
        http.authorizeHttpRequests { rules ->
            rules.requestMatchers("/login", "/error").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/accounts/**", "/api/transfers/**").hasRole("CLIENT")
                .requestMatchers("/app/styles.css").hasAnyRole("CLIENT", "ADMIN")
                .requestMatchers("/app/**").hasRole("CLIENT")
                .anyRequest().authenticated()
        }
        http.formLogin { form -> form.loginPage("/login").defaultSuccessUrl("/", true).permitAll() }
        http.logout { }
        http.addFilterBefore(EnabledUserFilter(jdbc), AuthorizationFilter::class.java)
        http.exceptionHandling { exceptions ->
            exceptions.authenticationEntryPoint { request, response, _ ->
                if (request.servletPath.startsWith("/api/")) {
                    response.status = 401
                    response.contentType = "application/json"
                    response.writer.write("""{"status":401,"error":"Unauthorized","message":"Authentication required"}""")
                } else {
                    response.sendRedirect("/login")
                }
            }
            exceptions.accessDeniedHandler { request, response, _ ->
                if (request.servletPath.startsWith("/api/")) {
                    response.status = 403
                    response.contentType = "application/json"
                    response.writer.write("""{"status":403,"error":"Forbidden","message":"Access denied"}""")
                } else {
                    response.sendError(403)
                }
            }
        }
        return http.build()
    }
}
