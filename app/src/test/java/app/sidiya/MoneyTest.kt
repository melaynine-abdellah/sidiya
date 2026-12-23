package app.sidiya

import app.sidiya.ui.format.Money
import app.sidiya.ui.format.MoneyStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    @Test
    fun `whole amounts drop the cents`() = assertEquals("2,500", Money.format(250_000))

    @Test
    fun `cents are shown when present`() = assertEquals("2,500.50", Money.format(250_050))

    @Test
    fun `negative amounts keep their sign`() = assertEquals("-1,200", Money.format(-120_000))

    @Test
    fun `old ouguiya, spaces and arabic digits`() {
        assertEquals("25,000", Money.format(250_000, MoneyStyle(oldOuguiya = true)))
        assertEquals("2\u00A0500", Money.format(250_000, MoneyStyle(separator = ' ')))
        assertEquals("٢٬٥٠٠٫٥٠", Money.format(250_050, MoneyStyle(arabicDigits = true)))
    }
}
