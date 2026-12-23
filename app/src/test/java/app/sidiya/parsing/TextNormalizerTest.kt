package app.sidiya.parsing

import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormalizerTest {
    @Test
    fun `arabic-indic and persian digits become latin`() {
        assertEquals("2500 1234", TextNormalizer.forNumbers("٢٥٠٠ ۱۲۳۴"))
    }

    @Test
    fun `arabic separators, special spaces and direction marks`() {
        assertEquals("5,000.50 a", TextNormalizer.forNumbers("٥٬٠٠٠٫٥٠ ‏a"))
    }

    @Test
    fun `keyword form unifies arabic letters and strips accents`() {
        assertEquals("اوقيه الي", TextNormalizer.forKeywords("أُوقيـــة إلى"))
        assertEquals("recu paye", TextNormalizer.forKeywords("Reçu PAYÉ"))
    }
}
