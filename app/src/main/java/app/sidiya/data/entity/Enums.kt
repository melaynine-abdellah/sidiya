package app.sidiya.data.entity

enum class Direction { OUT, IN, UNKNOWN }
enum class TxStatus { PENDING, CLASSIFIED, IGNORED }
enum class ClassifiedBy { USER_SHEET, USER_QUICK_ACTION, USER_REVIEW, AUTO, MANUAL }
enum class Confidence { HIGH, LOW, NONE }
enum class RawStatus { PARSED, NOT_TRANSACTION, DUPLICATE, FAILED }
enum class CategoryKind { EXPENSE, INCOME, TRANSFER }

/** Why nothing was captured for a while. [SWIPED]: the user closed the app from recents and the phone kept it closed. */
enum class GapReason { SWIPED, SYSTEM, UNKNOWN }
