# 06 — الاختبار والتحقق

> **الوضع النهائي (1.3.0):** كل الاختبارات تُشغَّل محلياً على الكمبيوتر (JVM + Robolectric + Compose UI
> + Room + WorkManager) بلا هاتف. ما لا يستطيع Robolectric محاكاته ماديّاً مُدرج في §5، وما سبق
> التحقق منه على جهاز حقيقي مُوثَّق في `docs/12-progress.md`.

## 1) هرم الاختبار الفعلي

```text
┌──────────────────────────────────────────────┐
│ Device / manual (تاريخي فقط — لا يُشغَّل آلياً) │  قليل، موثّق في docs/12
├──────────────────────────────────────────────┤
│ Robolectric + Compose UI + Room + WorkManager │  شاشات، خدمات، هجرات، عمال
├──────────────────────────────────────────────┤
│ Unit (JVM خالص)                               │  الأغلبية: منطق :core:domain و:core:data
└──────────────────────────────────────────────┘
```

| الطبقة | المكتبة | أين |
|---|---|---|
| JVM خالص | JUnit 4 · Truth · coroutines-test | `:core:domain` · `:core:data` (المنطق والمستودعات) |
| Robolectric | `org.robolectric:robolectric:4.18.1` | `:app` · `:core:data` · `:core:platform` |
| Compose UI | `androidx.compose.ui:ui-test-junit4` + `ui-test-manifest` (من BOM `2025.10.01`) | `:app` |
| Room | `androidx.room:room-testing:2.7.2` + `androidx.test:core` | `:core:data` |
| WorkManager | `androidx.work:work-testing:2.10.5` | `:app` |

**الإعداد:**
- `app` و`core:data` و`core:platform`: `testOptions.unitTests.isIncludeAndroidResources = true`؛
  اختبارات `app` بحد أقصى للذاكرة 2GB (Compose + Robolectric + Room).
- `core:data`: `sourceSets.test.assets` يضم `schemas/` لقراءة `MigrationTestHelper` لمخططات 1..8.
- `@Config(sdk = [...])`: معظم شاشات `app` على **31**؛ الهجرات والاستعلامات على **26 و36** معاً
  (Android 8 يحمل SQLite 3.22 وAndroid 16 محركاً حديثاً)؛ `@Config(qualifiers = "w411dp-h891dp-xxhdpi")`
  لشاشات الهاتف؛ اختبارات الحوار العربية تضيف `ar-rSA` لأن نافذة الحوار تتبع إعداد المضيف.

## 2) ماذا يثبته Robolectric محلياً

| المجال | الاختبارات | ما تُثبته |
|---|---|---|
| **الشاشات بالعربية والإنجليزية** | `SettingsScreenTest` · `DashboardScreenTest` · `AppsScreenTest` · `AppDetailScreenTest` · `HistoryScreenTest` · `BudgetScreenTest` · `SaverScreenTest` · `OnboardingScreenTest` · `StatusBadgeScreenTest` · `LanguageScreenTest` · `SmartWindowScreenTest` · `AboutAndHelpScreenTest` · `WidgetConfigTest` · `MizanAppTest` | النصوص باللغتين، اتجاه RTL/LTR عبر `LocalizedDirection`، النقرات والتنقل، الحوارات، غياب «قريباً» من الإعدادات، البقاء سليماً عند تكبير الخط **1.3× و2.0×** (`LocalDensity.fontScale`)، وجود `contentDescription`/`Role`/`heading` لدلالات TalkBack |
| **النافذة الذكية** | `SmartWindowOverlayTest` | فتح البطاقة عبر `ShadowWindowManagerImpl`، ربط `ViewTreeLifecycleOwner` و`ViewTreeViewModelStoreOwner` و`ViewTreeSavedStateRegistryOwner`، سياق اللغة المختارة، الأزرار الأربعة بالعربية والإنجليزية، الإغلاق، والمسار البديل عند سحب الصلاحية |
| **Room على SQLite حقيقي** | `MizanDatabaseMigrationTest` · `MizanDatabaseQueriesTest` | الهجرة الكاملة **1 → 8** مع بقاء الصفوف وحذف `network_profiles`، و`@Upsert` (INSERT+UPDATE لا `ON CONFLICT`)، `INSERT OR IGNORE` + `UPDATE`، `uid >= 10000`، وفهرس التنبيهات الفريد — على SDK 26 و36 |
| **الخدمات والمستقبِلات** | `MizanVpnServiceTest` · `MonitoringActionReceiverTest` · `BootReceiverTest` · `MizanTileServiceTest` · `BudgetAlertNotifierTest` | `startForeground` وإشعار الخدمة، `ACTION_STOP`، `onRevoke` ⇒ `REVOKED`، حفظ «إيقاف المراقبة» في DataStore، جدولة المزامنة عند الإقلاع، بلاطة الإعدادات السريعة، إشعار التنبيه الدائم وزر «حسناً» وإلغاؤه |
| **الإشعارات** | `MonitoringNotificationTest` · `BudgetAlertNotifierTest` | نص السرعة/اليوم، `ongoing`، إجراء الإيقاف، حالة الحارس «نشط/لا اتصال» |
| **WorkManager** | `AppUsageSyncWorkerTest` · `BootReceiverTest` | نجاح العامل بلا صلاحية Usage Access، وتسجيل العمل الدوري عند الإقلاع |
| **الودجات وشاشاتها** | `WidgetConfigTest` · `BudgetWidgetUiStateTest` · `BudgetWidgetRepositoryTest` | شاشة الإعداد باللغتين، الخلفية الداكنة للنافذة، الإلغاء عند غياب `appWidgetId`، حالات الحلقة (`—`/بدون ميزانية/تجاوز) |
| **المنصة** | `AndroidInstalledAppsSourceTest` | استبعاد `uid < 10000` واشتراط `INTERNET`، وجمع المشغّل ولوحة المفاتيح وSystemUI في `systemSurfaces()` |
| **المنطق الخالص** | اختبارات `:core:domain` و`:core:data` القائمة | المحاسب، الدورات، الميزانيات والتنبيهات، التنسيق وbidi، القوائم، `SmartWindow`، CSV، إعدادات DataStore |

## 3) البوابة

```bash
# اختبارات debug لكل وحدة مرة واحدة (لا تُشغَّل Robolectric مرتين)
./gradlew :app:testDebugUnitTest :core:data:testDebugUnitTest :core:platform:testDebugUnitTest :core:domain:test lintDebug assembleDebug

# الإصدار (R8)
./gradlew assembleRelease
```

CI (`.github/workflows/android-ci.yml`) يشغّل نفس البوابة ثم يفحص `aapt2 dump permissions` على
APK التأكد من **غياب `INTERNET`**، ثم يبني `assembleRelease` غير موقّع. خطوة `test` العامة لم تعد
تُستخدم لأنها تشغّل اختبارات debug وrelease معاً فتتكرر مجموعة Robolectric.

## 4) ملاحظات تشغيل Robolectric

- أول تشغيل لكل SDK ينزّل `android-all-instrumented` من Maven Central (90–200MB لكل إصدار) ويُخزّنه
  في `~/.m2`؛ التشغيلات التالية سريعة.
- **نص داخل `AlertDialog`:** الحوار نافذة مستقلة تتبع لغة المضيف لا `LocalContext` المُمرَّر؛ لذلك
  اختبارات الحوار العربية تضبط `@Config(qualifiers = "ar-rSA-…")`.
- **`OutlinedTextField` داخل `AlertDialog`** يمنع مستمع الخمول في Compose من الهدوء تحت Robolectric؛
  لذلك اختُبر محتوى حوار ميزانية التطبيق (`AppBudgetDialogHeader`/`AppBudgetDialogFields`) مباشرة،
  وبقيت تغطية `AlertDialog` نفسه في حوارات السجل والحماية.
- **`goAsync()`** يعيد `null` عند استدعاء مستقبِل مباشرة في الاختبار؛ `BootReceiver` و
  `BudgetAlertActionReceiver` يتعاملان معه بأمان (`pending?.finish()`).
- **`ContextCompat.registerReceiver`** يتطلب منح `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` في
  اختبار الخدمة (يُمنح تلقائياً على الجهاز عند التثبيت).
- **`UsageAccess.isGranted`** يعيد `true` افتراضياً في Robolectric؛ الاختبارات التي تحتاج الرفض
  تضبط `ShadowAppOpsManager.setMode(OPSTR_GET_USAGE_STATS, …, MODE_IGNORED)`.

## 5) الحدود المادية (لا يحاكيها Robolectric)

هذه وحدها تحتاج جهازاً حقيقياً، وقد جرى التحقق مما تيسّر منها تاريخياً على Samsung SM‑N976V
(Android 12) وGalaxy S9 (Android 10) كما هو موثّق في `docs/12-progress.md`:

- نفق `tun0` الفعلي وحجب الحزم في نواة Linux، و`VpnService.Builder.establish()` الحقيقي.
- نافذة موافقة VPN النظامية و`VpnService.prepare()`.
- `NetworkStatsManager` بأرقام جهاز حقيقية (ودقة ≤1% مقابل دلو مغلق — §9.1 في `docs/12`).
- شريط الحالة وOne UI وسلوك الشركات المصنّعة (سامسونج، قتل الخدمة، تحسين البطارية).
- عرض Glance الحقيقي داخل مشغّل الشاشة الرئيسية وسحب الودجات.
- نافذة `SYSTEM_ALERT_WINDOW` فوق تطبيق حقيقي (تحقّق 706 مللي على One UI — §23.1).
- استهلاك البطارية الفعلي، وإقلاع الجهاز الحقيقي، وقياس زمن الظهور على أجهزة مختلفة.

## 6) الاختبار اليدوي عند الحاجة (اختياري)

- [ ] تثبيت نظيف ثم منح Usage Access وسحبها.
- [ ] إشعار دائم يبقى بعد إعادة التشغيل.
- [ ] تنبيه 80% يظهر ويبقى حتى «حسناً».
- [ ] تبديل Wi‑Fi/خلوي يحدّث الشريحة.
- [ ] فتح تطبيق محجوب ⇒ البطاقة أو الإشعار البديل، والأزرار الأربعة.
- [ ] `aapt2 dump permissions` بلا `INTERNET`.
