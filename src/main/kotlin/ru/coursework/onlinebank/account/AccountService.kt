package ru.coursework.onlinebank.account

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import java.math.BigDecimal

data class AccountView(
    val id: Long,
    val accountNumber: String,
    val currency: String,
    val balance: BigDecimal,
    val status: String,
    val openingBalance: BigDecimal
)

@Service
class AccountService(private val jdbc: JdbcTemplate) {
    fun findOwnAccounts(login: String): List<AccountView> = jdbc.query(
        """
        SELECT a.id, a.account_number, a.currency, a.balance, a.status, o.amount
        FROM account a JOIN bank_user u ON u.id = a.owner_id
        JOIN account_opening o ON o.account_id = a.id
        WHERE u.login = ? ORDER BY a.id
        """.trimIndent(),
        { rs, _ ->
            AccountView(
                rs.getLong("id"), rs.getString("account_number"),
                rs.getString("currency"), rs.getBigDecimal("balance"), rs.getString("status"), rs.getBigDecimal("amount")
            )
        },
        login
    )

    fun findOwnAccount(login: String, accountId: Long): AccountView? = jdbc.query(
        """
        SELECT a.id, a.account_number, a.currency, a.balance, a.status, o.amount
        FROM account a JOIN bank_user u ON u.id = a.owner_id
        JOIN account_opening o ON o.account_id = a.id
        WHERE u.login = ? AND a.id = ?
        """.trimIndent(),
        { rs, _ ->
            AccountView(
                rs.getLong("id"), rs.getString("account_number"),
                rs.getString("currency"), rs.getBigDecimal("balance"), rs.getString("status"), rs.getBigDecimal("amount")
            )
        },
        login, accountId
    ).firstOrNull()
}
