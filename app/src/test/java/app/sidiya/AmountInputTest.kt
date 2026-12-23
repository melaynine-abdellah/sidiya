package app.sidiya

import app.sidiya.ui.transaction.AmountInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountInputTest {
    @Test fun `plain number`() = assertEquals(250_000L, AmountInput.toMinor("2500"))
    @Test fun `grouping and cents`() = assertEquals(250_050L, AmountInput.toMinor("2,500.5"))
    @Test fun `empty is null`() = assertNull(AmountInput.toMinor(""))
    @Test fun `letters never get in`() = assertEquals("25", AmountInput.clean("25a"))
    @Test fun `a comma starts the cents`() = assertEquals(250_050L, AmountInput.toMinor("2500,50"))
    @Test fun `a comma before three digits groups`() = assertEquals(250_000L, AmountInput.toMinor("2,500"))
    @Test fun `spaces group`() = assertEquals(1_250_000L, AmountInput.toMinor("12 500"))
    @Test fun `arabic digits and separators`() = assertEquals(250_050L, AmountInput.toMinor("٢٬٥٠٠٫٥"))
    @Test fun `unclear grouping is refused`() = assertNull(AmountInput.toMinor("25,5000"))
    @Test fun `only cents`() = assertEquals(50L, AmountInput.toMinor(".5"))
    @Test fun `round trip`() = assertEquals("2500.05", AmountInput.fromMinor(250_005))
}
