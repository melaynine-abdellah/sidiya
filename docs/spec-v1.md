# محفظة تسجّل نفسها — المواصفات التقنية للنسخة الأولى

> **الحالة:** مسودة 1 · **التاريخ:** 2026-12-09 · **المنصة:** أندرويد (كوتلن)
> **اسم العمل:** «اجمع واسأل»: التطبيق يلتقط إشعارات الدفع ويسأل المستخدم عن نوع كل عملية.

---

## 1. الهدف والنطاق

### 1.1 المشكلة
المال موزّع على سبعة تطبيقات دفع (بنكيلي، مصرفي، السداد، بيم، كليك، موف موني، تطبيق ماتل). التسجيل اليدوي لا يستمر، فلا يُعرف أين يذهب المال.

### 1.2 هدف النسخة الأولى
1. التقاط كل إشعار عملية من التطبيقات المختارة تلقائياً، دون إدخال يدوي.
2. استخراج الحد الأدنى: **المبلغ** و**الاتجاه** (داخل/خارج)، و**الطرف الآخر** قدر الإمكان.
3. سؤال المستخدم عن **التصنيف فقط**: فوراً بعد العملية، ثم في مراجعة مسائية لما بقي.
4. عرض قائمة العمليات ومجموع الشهر.
5. بناء مجموعة بيانات مصنّفة يدوياً تصلح أساساً للتصنيف التلقائي لاحقاً.

### 1.3 المستخدم
المطوّر نفسه أولاً. هاتف شاومي/ريدمي (HyperOS / MIUI). التوزيع يدوي (APK) وليس عبر غوغل بلاي.

### 1.4 داخل النطاق / خارجه

| داخل النسخة الأولى | مؤجَّل |
|---|---|
| التقاط الإشعارات من تطبيقات يختارها المستخدم | قراءة لقطات الإيصالات (OCR) |
| استخراج المبلغ والاتجاه والطرف بقواعد بسيطة | التصنيف التلقائي بالتعلّم الآلي |
| سؤال فوري بإشعار ذي أزرار + مراجعة مسائية | الميزانيات والتنبيه قبل التجاوز |
| اقتراح التصنيف من تاريخ الطرف نفسه | المقارنة بالشهر الماضي (تحتاج شهراً من البيانات) |
| قائمة عمليات + مجموع الشهر + توزيع حسب التصنيف وأكبر الأطراف | ربط الأرقام بجهات الاتصال |
| إدارة التصنيفات | الاكتشاف التلقائي للتحويل بين الحسابات |
| مؤشر صحة الالتقاط + إعداد شاومي | تشفير قاعدة البيانات (SQLCipher) وقفل التطبيق |
| تصدير/استيراد نسخة احتياطية مشفّرة | الملاحظات على العمليات |
| رسائل SMS عبر إشعار تطبيق الرسائل (اختياري، §5.6) | — |

### 1.5 مقاييس النجاح
- **نسبة الالتقاط ≥ 90%:** بعد شهر، تُقارَن العمليات الملتقطة بكشوف التطبيقات الفعلية.
- **زمن التصنيف < 3 ثوانٍ** للعملية الواحدة، في الغالب بلمسة واحدة.
- **صفر عمليات غير مصنّفة** في نهاية كل شهر.
- **صفر فترات التقاط متوقف** غير مكتشفة: كل توقف يظهر في مؤشر الصحة.

---

## 2. المصطلحات

| المصطلح | المعنى |
|---|---|
| **تطبيق مصدر** | تطبيق دفع اختاره المستخدم لمراقبة إشعاراته |
| **إشعار خام** | النص الكامل لإشعار من تطبيق مصدر كما وصل، قبل أي معالجة |
| **عملية** | حدث مالي واحد مستخرج من إشعار خام: مبلغ + اتجاه + طرف |
| **الطرف** | الشخص أو التاجر في الجهة الأخرى من العملية |
| **مفتاح الطرف** | صيغة موحّدة للطرف تُستعمل للتجميع والاقتراح (رقم هاتف أو اسم منظَّف) |
| **بانتظار التصنيف** | عملية لم يحدد المستخدم تصنيفها بعد |
| **تحويل بين حساباتي** | نقل مال بين تطبيقات المستخدم نفسه، لا يُحسب مصروفاً ولا دخلاً |

---

## 3. البنية المعمارية

### 3.1 التقنيات

| الطبقة | الاختيار | السبب |
|---|---|---|
| اللغة | Kotlin | أصلي، ويناسب خدمة الإشعارات والعمل في الخلفية |
| الواجهة | Jetpack Compose + Material 3 | دعم كامل للاتجاه من اليمين لليسار (RTL) |
| التخزين | Room (SQLite) | علاقات واستعلامات تجميع للملخصات |
| الإعدادات | DataStore (Preferences) | قيم بسيطة: وقت المراجعة، حالة الصحة |
| التزامن | Coroutines + Flow | تحديث الواجهة تلقائياً عند وصول عملية |
| المهام المجدولة | WorkManager | المراجعة المسائية وفحص الصحة |
| حقن التبعيات | Hilt | معيار أندرويد، ويبسّط حقن المستودعات في الخدمة والمستقبِلات |
| الاختبار | JUnit + Turbine + Room in-memory | اختبار المحلّل والاستعلامات |

- `minSdk = 26` (أندرويد 8) · `targetSdk` = أحدث إصدار مستقر · `compileSdk` = أحدث إصدار.
- تُستعمل أحدث الإصدارات المستقرة من المكتبات عند إنشاء المشروع، وتُثبَّت في `libs.versions.toml`.

### 3.2 تدفق البيانات

```
┌────────────────────┐
│ تطبيق دفع (بنكيلي…) │
└─────────┬──────────┘
          │ إشعار
          ▼
┌──────────────────────────┐     يرفض كل ما ليس من تطبيق مصدر
│ CaptureService           │──── (قبل أي حفظ أو معالجة)
│ (NotificationListener)   │
└─────────┬────────────────┘
          │ RawNotification
          ▼
┌──────────────────────────┐
│ IngestPipeline           │  1. استخراج النص  2. منع التكرار
│                          │  3. الحفظ الخام   4. التحليل البسيط
└─────────┬────────────────┘
          │ Transaction (PENDING)
          ▼
┌──────────────────────────┐     ┌────────────────────┐
│ SuggestionEngine         │────▶│ ClassifyNotifier   │──▶ إشعار بثلاثة أزرار
└──────────────────────────┘     └────────────────────┘
                                          │
              ┌───────────────────────────┼─────────────────────────┐
              ▼                           ▼                         ▼
   ClassifyActionReceiver        ClassifyActivity           (تجاهل الإشعار)
   (زر تصنيف مباشر)              (زر «أخرى…»)                       │
              │                           │                         ▼
              └──────────┬────────────────┘              EveningReviewWorker
                         ▼                               (مراجعة المساء)
                 Transaction (CLASSIFIED)
                         │
                         ▼
                 الواجهة: القائمة · المجموع · الملخص
```

### 3.3 هيكل الحزم

```
app/src/main/java/app/mahfaza/          ← اسم حزمة مؤقت، يُغيَّر لاحقاً
├── capture/
│   ├── CaptureService.kt              خدمة قراءة الإشعارات
│   ├── CaptureFilter.kt               قبول/رفض حسب التطبيق والنوع
│   ├── NotificationTextExtractor.kt   استخراج كل النصوص من extras
│   └── IngestPipeline.kt              منع التكرار + الحفظ + التحليل
├── parsing/
│   ├── TextNormalizer.kt              توحيد الأرقام والمسافات
│   ├── AmountParser.kt                استخراج المبلغ
│   ├── DirectionDetector.kt           داخل / خارج
│   ├── CounterpartyExtractor.kt       الطرف الآخر
│   └── ParseResult.kt
├── data/
│   ├── db/  (AppDatabase, Converters, migrations)
│   ├── entity/ (SourceApp, RawNotification, Transaction, Category, LabelEvent)
│   ├── dao/
│   └── repo/ (TransactionRepository, CategoryRepository, SourceAppRepository)
├── classify/
│   ├── SuggestionEngine.kt
│   ├── ClassifyNotifier.kt
│   ├── ClassifyActionReceiver.kt
│   └── ClassifyActivity.kt            نافذة صغيرة شفافة الخلفية
├── review/
│   ├── EveningReviewWorker.kt
│   └── ReviewScheduler.kt
├── health/
│   ├── CaptureHealth.kt               حالة الاتصال وآخر حدث
│   ├── HealthCheckWorker.kt
│   └── OemSettings.kt                 فتح إعدادات شاومي
├── export/
│   ├── BackupExporter.kt
│   └── BackupCrypto.kt
├── ui/
│   ├── onboarding/  home/  review/  transaction/
│   ├── summary/  categories/  settings/  capturelog/
│   └── theme/
└── di/
```

---

## 4. نموذج البيانات (Room)

### 4.1 الجداول

```kotlin
enum class Direction { OUT, IN, UNKNOWN }
enum class TxStatus { PENDING, CLASSIFIED, IGNORED }
enum class ClassifiedBy { USER_SHEET, USER_QUICK_ACTION, USER_REVIEW, AUTO }
enum class Confidence { HIGH, LOW, NONE }
enum class RawStatus { PARSED, NOT_TRANSACTION, DUPLICATE, FAILED }
enum class CategoryKind { EXPENSE, INCOME, TRANSFER }

@Entity(tableName = "source_app")
data class SourceAppEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val enabled: Boolean = true,
    val isSmsApp: Boolean = false,          // انظر §5.6
    val addedAt: Long,
)

@Entity(
    tableName = "raw_notification",
    indices = [Index("contentHash"), Index("receivedAt")]
)
data class RawNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val notificationKey: String,            // sbn.key
    val postTime: Long,                     // sbn.postTime
    val receivedAt: Long,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    val textLinesJson: String?,             // InboxStyle / MessagingStyle
    val contentHash: String,                // SHA-256 للنص الموحَّد + الحزمة
    val status: RawStatus,
    val parserVersion: Int,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(RawNotificationEntity::class, ["id"], ["rawNotificationId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [
        Index("occurredAt"), Index("status"),
        Index("counterpartyKey"), Index("categoryId"), Index("rawNotificationId"),
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rawNotificationId: Long?,           // null للعمليات اليدوية (سحب نقدي مثلاً)
    val sourcePackage: String?,
    val occurredAt: Long,                   // epoch ms UTC
    val amountMinor: Long?,                 // بوحدة 1/100 أوقية: 2500.00 أوقية = 250000
    val feeMinor: Long? = null,             // الرسوم إن ذُكرت منفصلة
    val currency: String = "MRU",
    val direction: Direction,
    val counterpartyRaw: String?,
    val counterpartyKey: String?,
    val categoryId: Long?,
    val status: TxStatus,
    val classifiedBy: ClassifiedBy?,
    val classifiedAt: Long?,
    val amountConfidence: Confidence,
    val userEdited: Boolean = false,        // يمنع إعادة المعالجة من الكتابة فوقها
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nameAr: String,
    val emoji: String,
    val kind: CategoryKind,
    val countsInTotals: Boolean = true,     // يحسم سؤال «العائلة» لاحقاً دون فقد بيانات
    val sortOrder: Int,
    val archived: Boolean = false,          // لا حذف نهائي للتصنيفات المستعملة
    val isSystem: Boolean = false,          // «تحويل بين حساباتي» و«أخرى» لا تُحذف
)

/** سجل كل قرار تصنيف: بيانات تدريب للتصنيف التلقائي لاحقاً. */
@Entity(tableName = "label_event", indices = [Index("transactionId")])
data class LabelEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val categoryId: Long,
    val previousCategoryId: Long?,
    val source: ClassifiedBy,
    val suggestedCategoryIds: String?,      // ما اقتُرح على المستخدم، مثل "3,7"
    val at: Long,
)
```

### 4.2 قرارات التصميم
- **المبالغ أعداد صحيحة (`Long`)** بوحدة 1/100 من الأوقية الجديدة. لا `Double` في المال.
- **النص الخام يُحفظ دائماً.** عندما يتحسّن المحلّل تُعاد معالجة الإشعارات القديمة (`parserVersion`) دون لمس أي عملية فيها `userEdited = true` أو مصنّفة يدوياً.
- **الاتجاه النهائي يأتي من التصنيف:** تصنيف من نوع `INCOME` يجعل العملية `IN`، ومن نوع `EXPENSE` يجعلها `OUT`. أما `TRANSFER` فيُستبعد من المجاميع.
- **التوقيت:** موريتانيا على UTC+0 دون توقيت صيفي، لكن الحدود الشهرية تُحسب بـ `ZoneId.systemDefault()` لتبقى صحيحة في أي مكان.
- **الأوقية القديمة:** إن ذكر الإشعار `MRO` أو «أوقية قديمة» يُقسم المبلغ على 10 عند الحفظ. وخيار العرض بالأوقية القديمة يضرب في 10 عند العرض فقط.

### 4.3 التصنيفات الافتراضية (تُزرع عند أول تشغيل)

| # | التصنيف | النوع | يُحسب في المجموع |
|---|---|---|---|
| 1 | 🛒 بقالة وسوق | EXPENSE | نعم |
| 2 | 🍽️ أكل خارجي | EXPENSE | نعم |
| 3 | 📱 رصيد وإنترنت | EXPENSE | نعم |
| 4 | 🚕 نقل ووقود | EXPENSE | نعم |
| 5 | 💡 كهرباء وماء | EXPENSE | نعم |
| 6 | 👨‍👩‍👧 العائلة | EXPENSE | نعم (قابل للتغيير) |
| 7 | 🎁 مناسبات وواجبات | EXPENSE | نعم |
| 8 | 🏥 صحة | EXPENSE | نعم |
| 9 | 💵 سحب نقدي | EXPENSE | نعم |
| 10 | 🤝 دين أو سلفة | EXPENSE | لا |
| 11 | ❓ أخرى | EXPENSE | نعم |
| 12 | 💼 راتب ودخل عمل | INCOME | نعم |
| 13 | 👥 استلام من شخص | INCOME | نعم |
| 14 | ↩️ استرجاع دين | INCOME | لا |
| 15 | 🔁 تحويل بين حساباتي | TRANSFER | لا (نظامي) |

### 4.4 استعلامات أساسية

```sql
-- مجموع صرف الشهر (المصنّف فقط)
SELECT COALESCE(SUM(t.amountMinor + COALESCE(t.feeMinor, 0)), 0)
FROM transactions t JOIN category c ON c.id = t.categoryId
WHERE t.status = 'CLASSIFIED' AND c.kind = 'EXPENSE' AND c.countsInTotals = 1
  AND t.occurredAt >= :monthStart AND t.occurredAt < :monthEnd;

-- ما ينتظر التصنيف في الشهر (يُعرض منفصلاً: «+ 12,000 غير مصنّفة»)
SELECT COUNT(*), COALESCE(SUM(amountMinor), 0) FROM transactions
WHERE status = 'PENDING' AND occurredAt >= :monthStart AND occurredAt < :monthEnd;

-- التوزيع حسب التصنيف
SELECT c.id, c.nameAr, c.emoji, SUM(t.amountMinor) AS total, COUNT(*) AS n
FROM transactions t JOIN category c ON c.id = t.categoryId
WHERE t.status = 'CLASSIFIED' AND c.kind = :kind
  AND t.occurredAt >= :monthStart AND t.occurredAt < :monthEnd
GROUP BY c.id ORDER BY total DESC;

-- أكبر الأطراف
SELECT counterpartyKey, MAX(counterpartyRaw) AS label, SUM(amountMinor) AS total, COUNT(*) AS n
FROM transactions t JOIN category c ON c.id = t.categoryId
WHERE t.status = 'CLASSIFIED' AND c.kind = 'EXPENSE' AND counterpartyKey IS NOT NULL
  AND t.occurredAt >= :monthStart AND t.occurredAt < :monthEnd
GROUP BY counterpartyKey ORDER BY total DESC LIMIT 10;
```

---

## 5. الالتقاط

### 5.1 الخدمة

```kotlin
@AndroidEntryPoint
class CaptureService : NotificationListenerService() {

    @Inject lateinit var filter: CaptureFilter
    @Inject lateinit var extractor: NotificationTextExtractor
    @Inject lateinit var pipeline: IngestPipeline
    @Inject lateinit var health: CaptureHealth

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        health.markConnected()
        // استرجاع ما بقي في شريط الإشعارات أثناء انقطاع الخدمة؛ منع التكرار يحمي من الازدواج
        scope.launch {
            runCatching { activeNotifications }.getOrNull()
                ?.filter(filter::accept)
                ?.forEach { pipeline.ingest(extractor.extract(it)) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!filter.accept(sbn)) return            // لا يُقرأ ولا يُحفظ أي شيء آخر
        val raw = extractor.extract(sbn)            // يُقرأ فوراً قبل أن يُعاد تدوير sbn
        scope.launch { pipeline.ingest(raw) }
    }

    override fun onListenerDisconnected() {
        health.markDisconnected()
        NotificationListenerService.requestRebind(ComponentName(this, CaptureService::class.java))
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
```

```xml
<service
    android:name=".capture.CaptureService"
    android:exported="true"
    android:label="@string/capture_service_label"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService" />
    </intent-filter>
</service>
```

### 5.2 الفلتر (`CaptureFilter`)
يُرفض الإشعار إذا تحقق **أيٌّ** مما يلي:
1. الحزمة ليست ضمن التطبيقات المصدر المفعّلة. القائمة محفوظة في الذاكرة كـ `StateFlow<Set<String>>` تُحدَّث من Room، ولا يُستعلم من القاعدة مع كل إشعار.
2. الحزمة هي التطبيق نفسه.
3. `FLAG_GROUP_SUMMARY`: ملخص مجموعة يكرر إشعارات فردية.
4. `FLAG_ONGOING_EVENT` أو `FLAG_FOREGROUND_SERVICE`: إشعارات «جارٍ التحميل…» وما شابهها.
5. وضع التصحيح فقط: يُقبل `com.android.shell` للاختبار عبر `adb` (انظر §11).

### 5.3 استخراج النص (`NotificationTextExtractor`)
يقرأ من `sbn.notification.extras`:
- `EXTRA_TITLE` و`EXTRA_TEXT` و`EXTRA_BIG_TEXT` و`EXTRA_SUB_TEXT`.
- `EXTRA_TEXT_LINES` (نمط InboxStyle): **كل سطر قد يكون عملية مستقلة** إذا جمّع التطبيق عدة عمليات.
- `EXTRA_MESSAGES` (نمط MessagingStyle): رسائل SMS في تطبيق الرسائل.
- كل القيم تُقرأ عبر `getCharSequence(...)?.toString()`، لأن بعضها `SpannableString` وليس `String`.

النص المعتمد للتحليل هو `bigText ?: text`، يُضاف إليه العنوان (الذي قد يحمل اسم الطرف).

### 5.4 منع التكرار
قد يُستدعى `onNotificationPosted` أكثر من مرة للعملية نفسها: عند تحديث الإشعار، أو عند إعادة الاتصال (§5.1)، أو بوصول الإشعار من التطبيق ومن SMS معاً.

| المستوى | القاعدة | النتيجة |
|---|---|---|
| خام | نفس `contentHash` + فارق `postTime` ≤ 2 دقيقة (أو مطابق تماماً عند الاستدراك) | `RawStatus.DUPLICATE`، لا تُنشأ عملية |
| عملية | نفس المبلغ + نفس الاتجاه + مصدران مختلفان + فارق ≤ 3 دقائق | تُربط بالعملية الأولى ولا يُرسل سؤال ثانٍ |

`contentHash = sha256(packageName + "|" + normalize(title + text + bigText))`. **لا يدخل الوقت في البصمة**، حتى يُطابَق الإشعار نفسه إذا أُعيد نشره. لكن المقارنة محصورة في نافذة زمنية قصيرة: عمليتان حقيقيتان متطابقتان النص في يوم واحد (رصيد 200 مرتين مثلاً) يجب ألا تُدمجا. الحالة الوحيدة التي قد تُدمج خطأً هي عمليتان متطابقتان خلال دقيقتين، وهي نادرة وتُضاف يدوياً.

### 5.5 خط المعالجة (`IngestPipeline.ingest`)
داخل معاملة Room واحدة (`withTransaction`):
1. حساب `contentHash`. إذا كان مكرراً: حفظ الخام بحالة `DUPLICATE` ثم الخروج.
2. تشغيل المحلّل (§6) على كل سطر مرشّح.
3. إذا لم يُعثر على مبلغ ولا كلمة دالة على عملية: يُحفظ الخام بحالة `NOT_TRANSACTION`، كإعلان أو رمز تحقق. يبقى ظاهراً في «سجل الالتقاط» مع زر «هذه عملية».
4. وإلا: تُنشأ `Transaction` بحالة `PENDING`، ثم تُستدعى `ClassifyNotifier.notify(txId)` بعد انتهاء المعاملة.

### 5.6 مصادر SMS (اختياري)
بعض العمليات قد تصل برسالة نصية. رسائل SMS تظهر كإشعار من تطبيق الرسائل، فتلتقطها الخدمة نفسها **دون صلاحية `READ_SMS`**.
- يختار المستخدم تطبيق الرسائل كمصدر (`isSmsApp = true`)، ويحدد أسماء المرسلين المقبولة، مثل اسم البنك.
- يُقبل الإشعار فقط إذا طابق العنوان (اسم المرسل) أحد المرسلين المحددين. **لا تُحفظ أي رسالة أخرى.**

---

## 6. التحليل البسيط

> لا ذكاء هنا: قواعد صريحة قابلة للاختبار. كل ما يُستخرج يمكن للمستخدم تصحيحه.

### 6.1 توحيد النص (`TextNormalizer`)
- الأرقام العربية الهندية `٠-٩` (U+0660–0669) والفارسية `۰-۹` (U+06F0–06F9) تتحول إلى `0-9`.
- `٬` (U+066C) تصبح `,`، و`٫` (U+066B) تصبح `.`.
- المسافات الخاصة (U+00A0, U+202F, U+2009) تصبح مسافة عادية، وتُحذف علامات الاتجاه (U+200E, U+200F, U+061C).
- التشكيل والتطويل (ـ) يُحذفان. ويوحَّد «أ إ آ» إلى «ا»، و«ى» إلى «ي»، و«ة» إلى «ه» **لمطابقة الكلمات المفتاحية فقط**.
- النص الفرنسي يُحوَّل إلى أحرف صغيرة وتُزال منه علامات النبر: `é → e`.

### 6.2 المبلغ (`AmountParser`)
1. **إخفاء ما ليس مبلغاً:** التواريخ `dd/mm/yyyy` و`yyyy-mm-dd`، والأوقات `hh:mm`.
2. **استخراج المرشحين:** أعداد بفواصل آلاف (`1 500` · `1,500` · `1.500`) مع كسر عشري اختياري (`,00` · `.50`).
   - فاصل يتبعه **3 أرقام بالضبط** ضمن نمط منتظم = فاصل آلاف.
   - فاصل يتبعه **رقم أو رقمان** في آخر العدد = كسر عشري.
3. **تصنيف كل مرشح حسب سياقه** (نافذة نحو 20 حرفاً قبله وبعده):

| السياق | الدور | الأثر |
|---|---|---|
| متبوع أو مسبوق بـ `MRU` / `UM` / `أوقية` / `ouguiya` | مبلغ | +3 |
| بعد `مبلغ` / `بقيمة` / `montant` / `de` | مبلغ | +2 |
| بعد `رصيد` / `الرصيد` / `solde` / `balance` | **رصيد**، مستبعد | −10 |
| بعد `رسوم` / `عمولة` / `frais` / `commission` | **رسوم**، تُحفظ في `feeMinor` | دور منفصل |
| 8 أرقام متصلة تبدأ بـ 2 أو 3 أو 4، أو مسبوقة بـ `+222`/`00222` | **هاتف**، مستبعد | −10 |
| 9 أرقام فأكثر دون فواصل | **مرجع عملية**، مستبعد | −10 |

4. **الاختيار:** صاحب أعلى نقاط. الثقة `HIGH` إذا كان بجوار رمز عملة ولا منافس له، و`LOW` إذا كان مختاراً بلا رمز عملة أو تقاربت النقاط، و`NONE` إذا لم يوجد مرشح.
5. عند `LOW` يُبرز المبلغ في نافذة التصنيف قابلاً للتعديل. وعند `NONE` يصبح حقل المبلغ إلزامياً قبل الحفظ.

> **أهم خطأ يجب منعه:** أخذ الرصيد بعد العملية على أنه مبلغها. لذلك تُعطى قاعدة «رصيد» وزناً سالباً كبيراً.

### 6.3 الاتجاه (`DirectionDetector`)
قوائم كلمات (بعد التوحيد) في ملف موارد، لا في الكود:

| خارج (OUT) | داخل (IN) | تجاهل (ليست عملية ناجحة) |
|---|---|---|
| دفع، دفعت، تحويل الى، ارسلت، سحب، شراء | استلمت، تم استلام، ايداع، وصلك، من طرف | فشل، فشلت، مرفوض، الغاء، رمز التحقق |
| paye, paiement, envoye, transfert vers, retrait, debit, achat | recu, credit, depot, de la part de | echec, echoue, refuse, annule, code |

- إذا تعارضت الكلمات أو غابت: `UNKNOWN`، والتصنيف الذي يختاره المستخدم هو الذي يحدد الاتجاه.
- كلمات «تجاهل» تجعل الإشعار `NOT_TRANSACTION`.

### 6.4 الطرف (`CounterpartyExtractor`)
محاولة بأفضل جهد، ونتيجة `null` مقبولة:
1. رقم هاتف موريتاني (8 أرقام تبدأ بـ 2/3/4، مع `+222` اختيارية) ← `counterpartyKey = "tel:" + الأرقام الثمانية`.
2. وإلا: النص بعد `الى` / `ل` / `من` / `à` / `vers` / `de la part de`، حتى أول رقم أو علامة ترقيم، بحد أقصى 40 حرفاً ← `counterpartyKey = "name:" + النص الموحَّد`.
3. وإلا: `null`. وتعتمد الاقتراحات حينها على التطبيق المصدر (§7.1).

### 6.5 القوالب الخاصة بكل تطبيق (اختياري)
إذا ثبت أن تطبيقاً ما يستعمل صيغة ثابتة، يُضاف له قالب Regex بمجموعات مسمّاة `(?<amount>…)` `(?<party>…)` في `assets/templates.json`، مفاتيحه أسماء الحزم. القالب يُجرَّب أولاً، والقواعد العامة احتياط. **هكذا لا يحتاج دعم تطبيق جديد إلى تعديل الكود.**

---

## 7. التصنيف

### 7.1 محرك الاقتراح (`SuggestionEngine`)
يُرجع قائمة مرتبة من التصنيفات، يأخذ الإشعار أول اثنين منها:
1. **الطرف نفسه:** آخر تصنيفين مختلفين استُعملا مع `counterpartyKey`، الأحدث أولاً.
2. **التطبيق المصدر:** إن لم يكتمل العدد، الأكثر استعمالاً مع `sourcePackage` في آخر 60 يوماً.
3. **عام:** الأكثر استعمالاً في آخر 30 يوماً، مع مراعاة الاتجاه إن كان معروفاً (`OUT` يعني تصنيفات `EXPENSE` و`TRANSFER`، و`IN` يعني `INCOME` و`TRANSFER`).
4. **افتراضي:** عند البداية، دون تاريخ: `OUT` ← بقالة، رصيد · `IN` ← استلام من شخص، تحويل بين حساباتي.

```sql
SELECT categoryId, MAX(occurredAt) AS lastUsed
FROM transactions
WHERE counterpartyKey = :key AND status = 'CLASSIFIED'
GROUP BY categoryId ORDER BY lastUsed DESC LIMIT 2;
```

### 7.2 الإشعار الفوري (`ClassifyNotifier`)

```
┌─────────────────────────────────────────────┐
│ 💸 دفعت 2,500 أوقية · بنكيلي                  │
│ إلى 22•••• 45                                │
│ ما نوعها؟                                    │
├───────────────┬───────────────┬─────────────┤
│ 📱 رصيد        │ 🛒 بقالة       │ أخرى…        │
└───────────────┴───────────────┴─────────────┘
```

- **القناة:** `classify_tx`، بأهمية `IMPORTANCE_HIGH` ليظهر منبثقاً مع أزراره. الصوت يتحكم فيه المستخدم من إعدادات النظام.
- **المعرّف:** `notificationId = txId.toInt()`، ليُلغى الإشعار بدقة بعد التصنيف.
- **التجميع:** `setGroup("pending_tx")`. إذا وُجد أكثر من 3 إشعارات معلّقة يُضاف إشعار ملخص للمجموعة.
- **`setOnlyAlertOnce(true)`** و**`setAutoCancel(true)`**.
- **الساعات الهادئة** (إعداد اختياري، مثلاً 23:00–07:00): لا إشعار فوري، والعملية تنتظر المراجعة.

**زرا التصنيف المباشر:** `PendingIntent.getBroadcast` إلى `ClassifyActionReceiver`:
- `requestCode` فريد لكل زوج (العملية، الزر)، و`FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`.
- المستقبِل يستعمل `goAsync()` ثم يكتب في القاعدة في كوروتين، ويسجل `LabelEvent`، ويلغي الإشعار، ثم يستدعي `finish()`.

**زر «أخرى…»:** `PendingIntent.getActivity` **مباشرة** إلى `ClassifyActivity`. أندرويد 12+ يمنع فتح نشاط عبر مستقبِل وسيط (notification trampoline).

### 7.3 نافذة التصنيف (`ClassifyActivity`)
- سمة شفافة، تظهر كورقة سفلية (bottom sheet) فوق أي تطبيق.
- المحتوى: المبلغ (قابل للتعديل، ومُبرز إن كانت ثقته `LOW`)، والطرف، والتطبيق، والوقت، ثم شبكة كل التصنيفات النشطة بالترتيب المقترح أولاً.
- رابط «عرض نص الإشعار الأصلي».
- زر «ليست عملية» يجعل الحالة `IGNORED`.
- لمسة على تصنيف = حفظ وإغلاق. لا زر «حفظ» منفصل.

### 7.4 المراجعة المسائية (`EveningReviewWorker`)
- **الجدولة:** `OneTimeWorkRequest` بتأخير مبدئي حتى الوقت المختار (افتراضياً 21:00)، كعمل فريد بسياسة `REPLACE`. **العامل يجدول نفسه لليوم التالي** في نهاية كل تشغيل. لا يُستعمل `PeriodicWorkRequest` لأنه لا يضمن ساعة محددة.
- **السلوك:** إذا كان عدد العمليات بانتظار التصنيف `N > 0`، يُرسل إشعار واحد على قناة `daily_review`: «N عمليات اليوم بانتظارك». لمسه يفتح شاشة المراجعة.
- قد يتأخر التنفيذ دقائق بسبب وضع توفير الطاقة (Doze)، وهذا مقبول.

### 7.5 التصنيف التلقائي (معطّل افتراضياً)
إعداد: «صنّف تلقائياً إذا اخترتُ التصنيف نفسه للطرف نفسه **3** مرات متتالية».
- يُحفظ بـ `ClassifiedBy.AUTO`، ويظهر بعلامة «تلقائي» قابلة للتغيير، ولا يُرسل سؤال.
- إذا غيّر المستخدم تصنيفاً تلقائياً، يُعاد عدّاد ذلك الطرف إلى الصفر.

---

## 8. الواجهات

| الشاشة | المحتوى |
|---|---|
| **الإعداد الأول** | (1) شرح وخصوصية ← (2) صلاحية قراءة الإشعارات ← (3) صلاحية إرسال الإشعارات (أندرويد 13+) ← (4) اختيار التطبيقات المصدر ← (5) إعداد شاومي ← (6) وقت المراجعة |
| **الرئيسية** | صرف الشهر · دخل الشهر · الصافي · بطاقة «N بانتظار التصنيف» · مؤشر الالتقاط · آخر العمليات |
| **المراجعة** | بطاقة لكل عملية معلّقة مع أزرار تصنيفات مقترحة · «صنّف الكل كـ…» للتحديد المتعدد |
| **العمليات** | قائمة بالشهر، مع تصفية حسب التصنيف/التطبيق/الاتجاه، وبحث بالطرف |
| **تفاصيل العملية** | النص الخام · تعديل المبلغ/الاتجاه/التصنيف · «ليست عملية» · سجل التصنيفات |
| **الملخص الشهري** | أشرطة أفقية حسب التصنيف (صرف/دخل) · أكبر 10 أطراف · عدد ومجموع غير المصنّف |
| **التصنيفات** | إضافة · تعديل الاسم والرمز · الترتيب بالسحب · «يُحسب في المجموع» · أرشفة |
| **سجل الالتقاط** | كل الإشعارات الخام بحالتها (عملية/ليست عملية/مكرر) · «هذه عملية» · «إعادة المعالجة» |
| **الإعدادات** | التطبيقات المصدر · مرسلو SMS · وقت المراجعة · الساعات الهادئة · التصنيف التلقائي · عرض الأوقية القديمة · نسخ احتياطي/استعادة · الصحة والتشخيص |
| **إضافة يدوية** | لعملية لم تُلتقط، مثل مصروف نقدي: مبلغ + تصنيف + تاريخ |

**تفاصيل الواجهة:**
- `android:supportsRtl="true"` والواجهة عربية أولاً.
- **الأرقام لاتينية** افتراضياً (`Locale.forLanguageTag("ar-u-nu-latn")`) لأنها أوضح في المبالغ. ويمكن التبديل إلى الأرقام العربية الهندية من الإعدادات.
- **تنسيق المبلغ:** `2 500` أو `2,500` حسب الإعداد، ودون كسور إذا كانت `.00`.
- **الملخص يفرّق دائماً بين المصنّف وغير المصنّف**، ولا يخلطهما في رقم واحد.

---

## 9. موثوقية الالتقاط على شاومي

### 9.1 الإعداد الأول (شاشة مخصصة)
| الخطوة | الطريقة | التحقق |
|---|---|---|
| صلاحية قراءة الإشعارات | `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` | `NotificationManagerCompat.getEnabledListenerPackages(ctx)` |
| استثناء من تحسين البطارية | `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (يتطلب الصلاحية بالاسم نفسه) | `PowerManager.isIgnoringBatteryOptimizations()` |
| البطارية «بلا قيود» (MIUI/HyperOS) | فتح صفحة تفاصيل التطبيق + تعليمات مصوّرة | يدوي، يؤكده المستخدم |
| التشغيل التلقائي (Autostart) | `ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")` داخل `try/catch`، والاحتياط صفحة تفاصيل التطبيق | يدوي، يؤكده المستخدم |
| قفل التطبيق في قائمة التطبيقات الحديثة | تعليمات فقط | يدوي |

### 9.2 المراقبة المستمرة
- **`CaptureHealth`** (في DataStore): `lastConnectedAt`، `lastDisconnectedAt`، `lastEventAt`، `lastEventPerPackage`.
- **مؤشر الرئيسية:**
  - 🟢 «الالتقاط يعمل · آخر عملية قبل ساعتين»
  - 🟠 «الخدمة منقطعة منذ …»
  - 🔴 «صلاحية قراءة الإشعارات مُلغاة» مع زر لإصلاحها.
- **`HealthCheckWorker`** (دوري كل 6 ساعات): إذا أُلغيت الصلاحية، أو ظلت الخدمة منقطعة أكثر من ساعة، يُرسل إشعار على قناة `health_alerts` ويُستدعى `requestRebind`.
- **الاستدراك:** عند كل إعادة اتصال يُفحص `activeNotifications` (§5.1)، فتُلتقط إشعارات الانقطاع إن بقيت في الشريط.

---

## 10. الخصوصية والأمان

- **لا صلاحية إنترنت إطلاقاً.** هذا ضمان تقني لا وعد فقط. وتُحذف الصلاحية صراحةً لو أضافتها مكتبة ما:
  ```xml
  <uses-permission android:name="android.permission.INTERNET" tools:node="remove" />
  ```
- **الفلترة قبل القراءة:** إشعارات التطبيقات غير المختارة لا تُقرأ نصوصها ولا تُحفظ.
- **النسخ الاحتياطي التلقائي معطّل:** `android:allowBackup="false"` مع `dataExtractionRules` تستثني كل شيء. البيانات لا تخرج إلى سحابة غوغل.
- **النسخة الاحتياطية اليدوية:**
  - تصدير JSON (التصنيفات + العمليات + سجل التصنيف، والنص الخام اختياري)، ثم ضغط، ثم تشفير **AES-256-GCM**.
  - المفتاح مشتق من كلمة مرور بـ **PBKDF2-HMAC-SHA256** بـ 600,000 تكرار وملح عشوائي 16 بايت.
  - صيغة الملف: `MAHFAZA1 | salt(16) | iv(12) | ciphertext+tag`.
  - الحفظ عبر `ACTION_CREATE_DOCUMENT`، فلا حاجة لصلاحية التخزين. المستخدم يختار المكان: ذاكرة خارجية، أو مجلد مزامنة.
- **الاستعادة:** دمج حسب `contentHash` والمعرّفات، مع معاينة قبل التنفيذ.
- **مؤجَّل:** تشفير القاعدة بـ SQLCipher، وقفل التطبيق بالبصمة.

### الصلاحيات

| الصلاحية | السبب |
|---|---|
| `BIND_NOTIFICATION_LISTENER_SERVICE` (على الخدمة) | الالتقاط |
| `POST_NOTIFICATIONS` | السؤال الفوري والمراجعة |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | الموثوقية على شاومي |
| `<queries>` بنية `MAIN/LAUNCHER` | عرض التطبيقات المثبتة لاختيار المصادر |

---

## 11. الاختبار

### 11.1 اختبارات المحلّل (الأهم)
- **جدول عينات** في `app/src/test/resources/fixtures/notifications.tsv`، أعمدته: `package · title · text · expectedAmountMinor · expectedDirection · expectedPartyKey · expectedStatus`.
- **مصدر العينات:** إشعارات حقيقية من «سجل الالتقاط»، بعد إخفاء الأرقام والأسماء (استبدالها بقيم وهمية بالصيغة نفسها).
- **كل خطأ يُكتشف في الاستعمال يُضاف عينةً** قبل إصلاحه.
- **حالات إلزامية:**
  - رصيد + مبلغ في الإشعار نفسه.
  - رسوم منفصلة.
  - رقم هاتف + مبلغ.
  - أرقام عربية هندية.
  - فاصل آلاف بمسافة وبنقطة.
  - عملية فاشلة.
  - رمز تحقق.
  - إشعار بأسطر متعددة.
  - نص فرنسي.
  - نص مختلط عربي/فرنسي.

### 11.2 اختبارات القاعدة
Room في الذاكرة: المجاميع الشهرية، واستبعاد `TRANSFER` و`countsInTotals = false`، ومنع التكرار، والاقتراحات.

### 11.3 الاختبار اليدوي للالتقاط
- **وضع التصحيح** يقبل `com.android.shell` كمصدر، ثم يُرسل إشعار تجريبي:
  ```bash
  adb shell cmd notification post -S bigtext -t "Bankily" test_tag "تم دفع 2500 MRU إلى 22000000"
  ```
- **شاشة «محاكاة إشعار»** في نسخة التصحيح: يُلصق النص ويُمرَّر في خط المعالجة كاملاً.
- **اختبار صمود على الهاتف الحقيقي:** 72 ساعة من الاستعمال العادي (قفل الشاشة، إعادة التشغيل، وضع توفير البطارية)، ثم مقارنة سجل الالتقاط بسجل التطبيقات.

---

## 12. المراحل

| المرحلة | المحتوى | معيار القبول |
|---|---|---|
| **م1 · الهيكل والالتقاط** | مشروع Compose + Hilt + Room · الخدمة · الفلتر · اختيار التطبيقات · سجل الالتقاط الخام | كل إشعار من التطبيقات السبعة يظهر في السجل، ولا شيء من غيرها، لمدة 72 ساعة على شاومي |
| **م2 · التحليل والعمليات** | المحلّل (§6) · منع التكرار · جدول العمليات · القائمة · مجموع الشهر · إعادة المعالجة | المحلّل ينجح في ≥ 95% من عينات السجل الحقيقية |
| **م3 · التصنيف** | التصنيفات الافتراضية · الاقتراح · الإشعار بالأزرار · نافذة «أخرى…» · تفاصيل العملية | تصنيف عملية من الإشعار بلمسة واحدة دون فتح التطبيق |
| **م4 · المراجعة والموثوقية** | المراجعة المسائية · الساعات الهادئة · الإعداد الأول كاملاً · مؤشر الصحة · فحص الصحة الدوري | إلغاء الصلاحية أو انقطاع الخدمة يُكتشف ويُنبَّه إليه خلال 6 ساعات |
| **م5 · الملخص والنسخ الاحتياطي** | الملخص الشهري · إدارة التصنيفات · التصدير/الاستيراد المشفّر · الإضافة اليدوية | استعادة نسخة احتياطية على تثبيت نظيف تعطي الأرقام نفسها |

بعد شهر من الاستعمال تُقاس مقاييس §1.5، ثم يُخطَّط للنسخة الثانية: المقارنة الشهرية، والميزانيات، واكتشاف التحويلات الداخلية، والتصنيف التلقائي من `label_event`.

---

## 13. المخاطر

| الخطر | الأثر | التخفيف |
|---|---|---|
| شاومي توقف الخدمة | ضياع عمليات بصمت | §9 كاملاً + استدراك `activeNotifications` + مؤشر الصحة |
| أندرويد 15+ يحجب محتوى الإشعارات التي يرى أنها تحوي رموز تحقق عن تطبيقات قراءة الإشعارات | إشعار عملية قد يصل بنص محجوب إن تضمن رمزاً | يُسجَّل كـ `FAILED` في السجل ويظهر للمستخدم، ويُضاف يدوياً |
| تحديث تطبيق دفع يغيّر صيغة إشعاره | فشل الاستخراج | النص الخام محفوظ + إعادة المعالجة + «سجل الالتقاط» يكشف الصيغ الجديدة |
| أخذ الرصيد على أنه المبلغ | أرقام خاطئة كلياً | قاعدة «رصيد» السالبة + عينات اختبار إلزامية + تعديل المبلغ في النافذة |
| إشعار واحد يجمع عدة عمليات | ضياع عمليات | معالجة كل سطر من `EXTRA_TEXT_LINES` على حدة |
| العملية نفسها من التطبيق ومن SMS | احتساب مزدوج | منع التكرار على مستوى العملية (§5.4) |
| كثرة الأسئلة تزعج | تجاهل التطبيق | اقتراحات دقيقة + الساعات الهادئة + المراجعة المسائية + التصنيف التلقائي الاختياري |

---

## 14. قرارات مفتوحة

1. **تحويلات العائلة:** تُحسب في مجموع الصرف أم لا؟ القرار يُطبَّق بتغيير `countsInTotals` دون أي تعديل في البيانات.
2. **الرسوم:** تُضاف إلى مبلغ المصروف (الافتراض الحالي) أم تُعرض تصنيفاً مستقلاً «رسوم»؟
3. **اسم التطبيق** واسم الحزمة النهائي (`app.mahfaza` مؤقت).
4. **قائمة مرسلي SMS،** إن احتيج إليها بعد مرحلة الالتقاط.
