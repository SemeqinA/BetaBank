package ru.coursework.onlinebank.dev

import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder

@Configuration
@Profile("dev")
class DevDataSeeder {
    @Bean
    fun seedDevData(jdbc: JdbcTemplate, encoder: PasswordEncoder) = ApplicationRunner {
        val users = listOf(
            Triple("client1", "Алексей Иванов", "CLIENT"),
            Triple("client2", "Мария Петрова", "CLIENT"),
            Triple("admin", "Администратор", "ADMIN")
        )
        for ((login, fullName, role) in users) {
            jdbc.update(
                """
                INSERT INTO bank_user (login, password_hash, full_name, role)
                VALUES (?, ?, ?, ?) ON CONFLICT (login) DO NOTHING
                """.trimIndent(),
                login, encoder.encode("DemoPass123!"), fullName, role
            )
        }
        val accounts = listOf(
            Triple("client1", "40817810000000000001", "15000.00"),
            Triple("client1", "40817810000000000002", "5000.00"),
            Triple("client2", "40817810000000000003", "9000.00")
        )
        for ((login, number, balance) in accounts) {
            jdbc.update(
                """
                INSERT INTO account (owner_id, account_number, balance)
                SELECT id, ?, CAST(? AS NUMERIC) FROM bank_user WHERE login = ?
                ON CONFLICT (account_number) DO NOTHING
                """.trimIndent(),
                number, balance, login
            )
        }
    }
}
