<div dir="rtl">

# الشيفرة والاختبار

Kotlin وJetpack Compose، وHilt للربط، وRoom للقاعدة، وDataStore للإعدادات، وWorkManager لما يعمل في موعده. وحدة Gradle واحدة، والحزم مقسّمة بحسب ما تفعله.

<img src="art/layers.svg" width="100%" alt="طبقات الشيفرة وحزمها">

لتفهم المشروع في ربع ساعة، اتبع عملية واحدة: `CaptureService` ثم `CaptureFilter` ثم `IngestPipeline` ثم `TransactionParser` ثم `PaymentAsker` ثم `TransactionRepository.classify`.

## الجداول

<img src="art/tables.svg" width="100%" alt="ستة جداول وما يربطها">

ثلاثة قرارات تفسّر أكثرها:

- **المال أعداد صحيحة.** <bdi>2,500.00</bdi> أوقية تُحفظ `250000`. لا كسور عشرية في الحساب.
- **النص الخام لا يُرمى**، حتى نص ما ليس عملية. به تُصلَح أخطاء القراءة بأثر رجعي.
- **كل تصنيف حدث يُسجَّل**، بما اقتُرح عليك وما اخترت. منه يعمل التصنيف التلقائي.

المخطط في إصداره الثالث، وكل ترقية مختبرة على قاعدة قديمة من [`app/schemas`](../app/schemas).

## البناء

| الأمر | ماذا يعطيك |
|---|---|
| `./gradlew :app:installDebug` | نسخة تطوير باسم حزمة مستقل `app.sidiya.debug` |
| `./gradlew :app:installPhone` | النسخة نفسها ببياناتها، لكن بسرعة النسخة النهائية |
| `./gradlew :app:assembleRelease` | نسخة نهائية مصغّرة، موقّعة إن وُجد مفتاحك |

### مفتاح التوقيع

المفتاح خارج المستودع. يبحث البناء عن ملف `~/.sidiya-signing/signing.properties`، أو عن المسار المكتوب في المتغيّر `SIDIYA_SIGNING`، وفيه أربعة أسطر:

```properties
storeFile=/path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

إن لم يجده أخرج نسخة غير موقّعة. ومن يفقد مفتاحه لا يستطيع تحديث تطبيق ثبّته الناس، فاحفظ نسخة منه.

### خط الأرقام البارزة

المبالغ الكبيرة بخط Brunson، وحقوقه محفوظة، فليس في المستودع. ضع نسختك في `app/private/res/font/figures.ttf`. وبدونها يظهر مكانه Mulish Bold، ولا يتغيّر شيء آخر.

قِس الأداء على `phone` لا على `debug`: نسخة التطوير أبطأ بكثير، وستخدعك.

## الاختبار

```bash
./gradlew :app:testDebugUnitTest
```

94 اختبارًا، كلها على الحاسوب، وفيها فتح الشاشات نفسها والضغط عليها عبر Robolectric. أهمها جدول العيّنات [`notifications.tsv`](../app/src/test/resources/fixtures/notifications.tsv): كل سطر فيه إشعار ونتيجته المنتظرة.

ولتجرّب المسار كاملًا على هاتف متصل بنسخة تطوير، أرسل إشعارًا كأنه من تطبيق دفع:

```bash
adb shell "cmd notification post -S bigtext -t Bankily demo 'تم دفع 2500 MRU إلى 22000000'"
```

أو اضغط **+** في سجل الالتقاط واكتب النص. الطريقان مغلقان في النسخة النهائية.

## قبل أن تُرسل تغييرًا

- لا تضع إشعارًا حقيقيًا في الاختبارات ولا في مشكلة على GitHub. غيّر الأرقام والأسماء، وأبقِ الشكل.
- النصوص في `values/strings.xml` بالعربية و`values-en/strings.xml` بالإنجليزية، والاثنان معًا دائمًا.
- الخط Mulish في التطبيق، ومعه IBM Plex Sans Arabic في الموقع ورسوم التوثيق، وكلاهما برخصة SIL Open Font، ونصّها في [`site/fonts`](../site/fonts).

---

التالي: [المواصفات الأصلية](spec-v1.md) · [الصفحة الرئيسية](../README.ar.md)

</div>
