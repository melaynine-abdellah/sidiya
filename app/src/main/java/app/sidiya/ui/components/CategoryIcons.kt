package app.sidiya.ui.components

import app.sidiya.R

/** The drawn icons a category can have. The emoji stands for it where only text fits, on notification buttons. */
data class CategoryIcon(val key: String, val drawable: Int, val emoji: String)

object CategoryIcons {
    val all = listOf(
        CategoryIcon("groceries", R.drawable.ic_cat_groceries, "🛒"),
        CategoryIcon("food", R.drawable.ic_cat_eating, "🍽️"),
        CategoryIcon("coffee", R.drawable.ic_cat_coffee, "☕"),
        CategoryIcon("phone", R.drawable.ic_cat_phone, "📱"),
        CategoryIcon("transport", R.drawable.ic_cat_transport, "🚕"),
        CategoryIcon("travel", R.drawable.ic_cat_travel, "✈️"),
        CategoryIcon("utilities", R.drawable.ic_cat_utilities, "💡"),
        CategoryIcon("home", R.drawable.ic_home, "🏠"),
        CategoryIcon("repair", R.drawable.ic_cat_repair, "🔧"),
        CategoryIcon("family", R.drawable.ic_cat_family, "👨‍👩‍👧"),
        CategoryIcon("education", R.drawable.ic_cat_education, "🎓"),
        CategoryIcon("health", R.drawable.ic_cat_health, "🏥"),
        CategoryIcon("clothes", R.drawable.ic_cat_clothes, "👕"),
        CategoryIcon("shop", R.drawable.ic_cat_shop, "🛍️"),
        CategoryIcon("gift", R.drawable.ic_cat_gift, "🎁"),
        CategoryIcon("charity", R.drawable.ic_cat_charity, "❤️"),
        CategoryIcon("cash", R.drawable.ic_cat_cash, "💵"),
        CategoryIcon("salary", R.drawable.ic_cat_salary, "💼"),
        CategoryIcon("received", R.drawable.ic_cat_received, "👥"),
        CategoryIcon("loan_given", R.drawable.ic_cat_loan, "🤝"),
        CategoryIcon("loan_repaid", R.drawable.ic_cat_repaid, "↩️"),
        CategoryIcon("transfer", R.drawable.ic_cat_transfer, "🔁"),
        CategoryIcon("star", R.drawable.ic_cat_star, "⭐"),
        CategoryIcon("other", R.drawable.ic_cat_other, "❓"),
    )
    private val byKey = all.associateBy { it.key }

    fun of(key: String?): Int = (byKey[key] ?: byKey.getValue("other")).drawable
    fun emoji(key: String): String = (byKey[key] ?: byKey.getValue("other")).emoji
}
