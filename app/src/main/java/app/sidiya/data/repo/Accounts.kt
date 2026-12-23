package app.sidiya.data.repo

import app.sidiya.ui.theme.CardMaterial

/** An account is a payment app (keyed by package name) or cash. */
object Accounts {
    const val CASH = "cash"

    /** Each app keeps the color of its waves: Bankily ember, Masrvi copper, Sedad and cash smoke, the rest in turn. */
    fun material(key: String, label: String, index: Int): CardMaterial {
        val l = label.lowercase()
        return when {
            "bankily" in l -> CardMaterial.Ember
            "masrvi" in l -> CardMaterial.Copper
            "sedad" in l || key == CASH -> CardMaterial.Smoke
            else -> listOf(CardMaterial.Ember, CardMaterial.Copper, CardMaterial.Smoke)[index % 3]
        }
    }
}
