package ru.coursework.onlinebank.admin

import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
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
class AdminController(private val service: AdminService) {
    @GetMapping("/users")
    fun users(): List<AdminUserView> =
        service.users()

    @PostMapping("/users")
    fun createUser(@Valid @RequestBody request: CreateUserRequest): AdminUserView =
        service.createUser(request)

    @PatchMapping("/users/{id}/enabled")
    fun setEnabled(@PathVariable id: Long, @RequestBody request: EnabledRequest,
                   authentication: Authentication): AdminUserView =
        service.setEnabled(id, request, authentication.name)

    @GetMapping("/accounts")
    fun accounts(): List<AdminAccountView> =
        service.accounts()

    @PostMapping("/accounts")
    fun createAccount(@Valid @RequestBody request: CreateAccountRequest): AdminAccountView =
        service.createAccount(request)

    @PatchMapping("/accounts/{id}/status")
    fun setAccountStatus(@PathVariable id: Long, @RequestBody request: StatusRequest): AdminAccountView =
        service.setAccountStatus(id, request)
}
