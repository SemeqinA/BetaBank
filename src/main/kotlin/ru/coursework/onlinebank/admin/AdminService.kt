package ru.coursework.onlinebank.admin

import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import org.springframework.stereotype.Service

@Service
class AdminService(private val jdbc: JdbcTemplate, private val encoder: PasswordEncoder) {
    private val userMapper = { rs: java.sql.ResultSet, _: Int ->
        AdminUserView(rs.getLong("id"), rs.getString("login"), rs.getString("full_name"),
            rs.getString("role"), rs.getBoolean("enabled"))
    }
    private val accountMapper = { rs: java.sql.ResultSet, _: Int ->
        AdminAccountView(rs.getLong("id"), rs.getLong("owner_id"), rs.getString("owner_login"),
            rs.getString("account_number"), rs.getBigDecimal("balance"), rs.getString("status"))
    }

    fun users(): List<AdminUserView> = jdbc.query(
        "SELECT id, login, full_name, role, enabled FROM bank_user ORDER BY id", userMapper
    )

    @Transactional
    fun createUser(request: CreateUserRequest): AdminUserView {
        val id = jdbc.queryForObject(
            """
            INSERT INTO bank_user (login, password_hash, full_name, role)
            VALUES (?, ?, ?, 'CLIENT') RETURNING id
            """.trimIndent(),
            Long::class.java, request.login, encoder.encode(request.password), request.fullName
        )!!
        return jdbc.query("SELECT id, login, full_name, role, enabled FROM bank_user WHERE id = ?", userMapper, id).single()
    }

    @Transactional
    fun setEnabled(id: Long, request: EnabledRequest,
                   login: String): AdminUserView {
        val user = jdbc.query("SELECT id, login, full_name, role, enabled FROM bank_user WHERE id = ?", userMapper, id)
            .firstOrNull() ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")
        if (user.login == login && !request.enabled) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot disable current user")
        }
        jdbc.update("UPDATE bank_user SET enabled = ? WHERE id = ?", request.enabled, id)
        return user.copy(enabled = request.enabled)
    }

    fun accounts(): List<AdminAccountView> = jdbc.query(
        """
        SELECT a.id, a.owner_id, u.login AS owner_login, a.account_number, a.balance, a.status
        FROM account a JOIN bank_user u ON u.id = a.owner_id ORDER BY a.id
        """.trimIndent(), accountMapper
    )

    @Transactional
    fun createAccount(request: CreateAccountRequest): AdminAccountView {
        val role = jdbc.query("SELECT role FROM bank_user WHERE id = ? AND enabled = TRUE",
            { rs, _ -> rs.getString("role") }, request.ownerId).firstOrNull()
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")
        if (role != "CLIENT") throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Owner must be a client")
        val id = jdbc.queryForObject(
            """
            INSERT INTO account (owner_id, account_number, balance)
            VALUES (?, ?, ?) RETURNING id
            """.trimIndent(),
            Long::class.java, request.ownerId, request.accountNumber, request.openingBalance
        )!!
        return jdbc.query(
            """
            SELECT a.id, a.owner_id, u.login AS owner_login, a.account_number, a.balance, a.status
            FROM account a JOIN bank_user u ON u.id = a.owner_id WHERE a.id = ?
            """.trimIndent(), accountMapper, id
        ).single()
    }

    @Transactional
    fun setAccountStatus(id: Long, request: StatusRequest): AdminAccountView {
        val account = jdbc.query(
            """
            SELECT a.id, a.owner_id, u.login AS owner_login, a.account_number, a.balance, a.status
            FROM account a JOIN bank_user u ON u.id = a.owner_id WHERE a.id = ? FOR UPDATE OF a
            """.trimIndent(), accountMapper, id
        ).firstOrNull() ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found")
        if (request.status == AccountStatus.CLOSED && account.balance.signum() != 0) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Account balance must be zero")
        }
        jdbc.update("UPDATE account SET status = ? WHERE id = ?", request.status.name, id)
        return account.copy(status = request.status.name)
    }
}
