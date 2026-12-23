package app.sidiya.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import app.sidiya.data.entity.CategoryKind

/** Spec §4.3: seeded on first launch. */
object DefaultCategories {
    data class Seed(
        val nameAr: String,
        val nameEn: String,
        val icon: String,
        val emoji: String,
        val kind: CategoryKind,
        val countsInTotals: Boolean,
        val isSystem: Boolean = false,
    )

    val all = listOf(
        Seed("بقالة وسوق", "Groceries", "groceries", "🛒", CategoryKind.EXPENSE, true),
        Seed("أكل خارجي", "Eating out", "food", "🍽️", CategoryKind.EXPENSE, true),
        Seed("رصيد وإنترنت", "Phone & data", "phone", "📱", CategoryKind.EXPENSE, true),
        Seed("نقل ووقود", "Transport & fuel", "transport", "🚕", CategoryKind.EXPENSE, true),
        Seed("كهرباء وماء", "Electricity & water", "utilities", "💡", CategoryKind.EXPENSE, true),
        Seed("العائلة", "Family", "family", "👨‍👩‍👧", CategoryKind.EXPENSE, true),
        Seed("مناسبات وواجبات", "Occasions & gifts", "gift", "🎁", CategoryKind.EXPENSE, true),
        Seed("صحة", "Health", "health", "🏥", CategoryKind.EXPENSE, true),
        Seed("سحب نقدي", "Cash withdrawal", "cash", "💵", CategoryKind.EXPENSE, true),
        Seed("دين أو سلفة", "Loan given", "loan_given", "🤝", CategoryKind.EXPENSE, false),
        Seed("أخرى", "Other", "other", "❓", CategoryKind.EXPENSE, true, isSystem = true),
        Seed("راتب ودخل عمل", "Salary & work", "salary", "💼", CategoryKind.INCOME, true),
        Seed("استلام من شخص", "Received from someone", "received", "👥", CategoryKind.INCOME, true),
        Seed("استرجاع دين", "Loan repaid", "loan_repaid", "↩️", CategoryKind.INCOME, false),
        Seed("تحويل بين حساباتي", "Between my accounts", "transfer", "🔁", CategoryKind.TRANSFER, false, isSystem = true),
    )

    fun insertAll(db: SupportSQLiteDatabase) {
        all.forEachIndexed { i, c ->
            db.execSQL(
                "INSERT INTO category (nameAr, nameEn, emoji, kind, countsInTotals, sortOrder, archived, isSystem, icon) " +
                    "VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)",
                arrayOf<Any>(c.nameAr, c.nameEn, c.emoji, c.kind.name, if (c.countsInTotals) 1 else 0, i + 1, if (c.isSystem) 1 else 0, c.icon),
            )
        }
    }
}
