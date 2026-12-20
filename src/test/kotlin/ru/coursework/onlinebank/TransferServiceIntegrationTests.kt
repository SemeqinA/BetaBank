package ru.coursework.onlinebank

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import org.junit.jupiter.api.Assertions.assertThrows
import ru.coursework.onlinebank.transfer.*
import java.math.BigDecimal
import java.util.UUID

@SpringBootTest
@ActiveProfiles("dev")
@Transactional
class TransferServiceIntegrationTests(
    @Autowired private val service: TransferService,
    @Autowired private val jdbc: JdbcTemplate
) {
    private fun accountId(number: String): Long = jdbc.queryForObject(
        "SELECT id FROM account WHERE account_number = ?", Long::class.java, number
    )!!

    private fun balance(id: Long): BigDecimal = jdbc.queryForObject(
        "SELECT balance FROM account WHERE id = ?", BigDecimal::class.java, id
    )!!

    @Test
    fun `completed transfer changes both balances only once`() {
        val source = accountId("40817810000000000001")
        val target = accountId("40817810000000000002")
        val sourceBefore = balance(source)
        val targetBefore = balance(target)
        val key = UUID.randomUUID().toString()

        val first = service.create("client1", source, target, BigDecimal("12.50"), key)
        val repeated = service.create("client1", source, target, BigDecimal("12.50"), key)

        assertEquals("COMPLETED", first.status)
        assertEquals(first.id, repeated.id)
        assertEquals(0, balance(source).compareTo(sourceBefore - BigDecimal("12.50")))
        assertEquals(0, balance(target).compareTo(targetBefore + BigDecimal("12.50")))
    }

    @Test
    fun `insufficient funds leaves balances unchanged`() {
        val source = accountId("40817810000000000001")
        val target = accountId("40817810000000000002")
        val sourceBefore = balance(source)
        val targetBefore = balance(target)

        val result = service.create(
            "client1", source, target, sourceBefore + BigDecimal.ONE, UUID.randomUUID().toString()
        )

        assertEquals("REJECTED", result.status)
        assertEquals(0, balance(source).compareTo(sourceBefore))
        assertEquals(0, balance(target).compareTo(targetBefore))
    }

    @Test
    fun `client cannot debit another clients account`() {
        val foreignSource = accountId("40817810000000000003")
        val target = accountId("40817810000000000001")
        val before = balance(foreignSource)

        val error = assertThrows(ResponseStatusException::class.java) {
            service.create("client1", foreignSource, target, BigDecimal.ONE, UUID.randomUUID().toString())
        }

        assertEquals(404, error.statusCode.value())
        assertEquals(0, balance(foreignSource).compareTo(before))
    }

    @Test
    fun `recipient sees completed incoming transfer`() {
        val source = accountId("40817810000000000001")
        val recipient = accountId("40817810000000000003")
        val result = service.create(
            "client1", source, recipient, BigDecimal.ONE, UUID.randomUUID().toString()
        )

        val incoming = service.history("client2").first { it.id == result.id }
        assertEquals("INCOMING", incoming.direction)
        assertEquals("COMPLETED", incoming.status)
    }

    @Test
    fun `filters respect ownership and keep the opening amount separate`() {
        val source = accountId("40817810000000000001")
        val target = accountId("40817810000000000003")
        fun opening() = jdbc.queryForObject("SELECT amount FROM account_opening WHERE account_id=?", BigDecimal::class.java, source)
        val initial = checkNotNull(opening())
        val result = service.create("client1", source, target, BigDecimal.ONE, UUID.randomUUID().toString(), Category.HOME)
        val day = result.createdAt.atZone(java.time.ZoneId.of("Europe/Moscow")).toLocalDate()
        val filter = HistoryFilter(TransferStatus.COMPLETED, Direction.OUTGOING, Category.HOME, day, day)
        assertEquals(true, service.history("client1", filter).any { it.id == result.id })
        for (excluded in listOf(filter.copy(status = TransferStatus.REJECTED), filter.copy(category = Category.FOOD),
            filter.copy(direction = Direction.INCOMING), filter.copy(from = null, to = day.minusDays(1)))) {
            assertEquals(false, service.history("client1", excluded).any { it.id == result.id })
        }
        assertEquals(null, service.one("client2", result.id).category)
        assertEquals(false, service.history("client2", HistoryFilter(category = Category.HOME)).any { it.id == result.id })
        assertEquals(initial, opening())
    }
}
