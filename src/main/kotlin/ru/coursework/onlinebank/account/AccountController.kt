package ru.coursework.onlinebank.account

import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/accounts")
class AccountController(private val accountService: AccountService) {
    @GetMapping
    fun list(authentication: Authentication): List<AccountView> =
        accountService.findOwnAccounts(authentication.name)

    @GetMapping("/{id}")
    fun one(@PathVariable id: Long, authentication: Authentication): AccountView =
        accountService.findOwnAccount(authentication.name, id)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found")
}
