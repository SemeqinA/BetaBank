package ru.coursework.onlinebank.admin

import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.Authentication
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal

data class CreateUserRequest(
    @field:Pattern(regexp = "[A-Za-z0-9._-]{3,100}") val login: String,
    @field:Size(min = 12, max = 100) val password: String,
    @field:NotBlank @field:Size(max = 200) val fullName: String
)

data class AdminUserView(val id: Long, val login: String, val fullName: String, val role: String, val enabled: Boolean)

data class CreateAccountRequest(
    val ownerId: Long,
    @field:Pattern(regexp = "[0-9]{20}") val accountNumber: String,
    @field:DecimalMin("0.00") @field:Digits(integer = 17, fraction = 2)
    val openingBalance: BigDecimal
)

data class AdminAccountView(
    val id: Long, val ownerId: Long, val ownerLogin: String,
    val accountNumber: String, val balance: BigDecimal, val status: String
)

data class EnabledRequest(val enabled: Boolean)
data class StatusRequest(val status: AccountStatus)
enum class AccountStatus { ACTIVE, BLOCKED, CLOSED }

@RestController
@RequestMapping("/api/admin")
class AdminController(private val jdbc: JdbcTemplate, private val encoder: PasswordEncoder) {
    private val userMapper = { rs: java.sql.ResultSet, _: Int ->
        AdminUserView(rs.getLong("id"), rs.getString("login"), rs.getString("full_name"),
            rs.getString("role"), rs.getBoolean("enabled"))
    }
    private val accountMapper = { rs: java.sql.ResultSet, _: Int ->
        AdminAccountView(rs.getLong("id"), rs.getLong("owner_id"), rs.getString("owner_login"),
            rs.getString("account_number"), rs.getBigDecimal("balance"), rs.getString("status"))
    }

    @GetMapping("/users")
    fun users(): List<AdminUserView> = jdbc.query(
        "SELECT id, login, full_name, role, enabled FROM bank_user ORDER BY id", userMapper
    )

    @PostMapping("/users")
    @Transactional
    fun createUser(@Valid @RequestBody request: CreateUserRequest): AdminUserView {
        val id = jdbc.queryForObject(
            """
            INSERT INTO bank_user (login, password_hash, full_name, role)
            VALUES (?, ?, ?, 'CLIENT') RETURNING id
            """.trimIndent(),
            Long::class.java, request.login, encoder.encode(request.password), request.fullName
        )!!
        return jdbc.query("SELECT id, login, full_name, role, enabled FROM bank_user WHERE id = ?", userMapper, id).single()
    }

    @PatchMapping("/users/{id}/enabled")
    @Transactional
    fun setEnabled(@PathVariable id: Long, @RequestBody request: EnabledRequest,
                   authentication: Authentication): AdminUserView {
        val user = jdbc.query("SELECT id, login, full_name, role, enabled FROM bank_user WHERE id = ?", userMapper, id)
            .firstOrNull() ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")
        if (user.login == authentication.name && !request.enabled) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot disable current user")
        }
        jdbc.update("UPDATE bank_user SET enabled = ? WHERE id = ?", request.enabled, id)
        return user.copy(enabled = request.enabled)
    }

    @GetMapping("/accounts")
    fun accounts(): List<AdminAccountView> = jdbc.query(
        """
        SELECT a.id, a.owner_id, u.login AS owner_login, a.account_number, a.balance, a.status
        FROM account a JOIN bank_user u ON u.id = a.owner_id ORDER BY a.id
        """.trimIndent(), accountMapper
    )

    @PostMapping("/accounts")
    @Transactional
    fun createAccount(@Valid @RequestBody request: CreateAccountRequest): AdminAccountView {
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

    @PatchMapping("/accounts/{id}/status")
    @Transactional
    fun setAccountStatus(@PathVariable id: Long, @RequestBody request: StatusRequest): AdminAccountView {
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
