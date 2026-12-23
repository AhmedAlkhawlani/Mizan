# 13 — حالة التسليم النهائية (Mizan 1.3.0)

> **هذا الملف مرجع نهائي، لا برومبت جلسة قادمة.** المشروع أُغلق عند الإصدار **1.3.0**
> (`versionCode 10`): تطوير الميزات توقّف بقرار المالك، ولا توجد خطوات مستقبلية.

## الحالة الفعلية

| البند | القيمة |
|---|---|
| الإصدار | `1.3.0` · `versionCode 10` · فرع `main` |
| الحزمة | `dist/releases/1.3.0/Mizan-v1.3.0-Release.apk` + `SHA256SUMS.txt` + ملاحظات ar/en |
| الاختبارات | **429 اختباراً محلياً · 0 فشل**: `app 163` (منها Robolectric + Compose UI) · `data 70` (منها هجرات Room 1→8) · `platform 28` · `domain 168` |
| Lint | 0 أخطاء · تحذيرات غير حاجزة فقط (إصدارات أحدث، سمات ودجات لأحدث واجهات، أسلوب) |
| Room | **الإصدار 8** · 6 جداول: `device_hourly` · `device_daily` · `device_state` · `app_daily` · `budgets` · `alert_events` (حُذف `network_profiles` بهجرة 7→8) |
| الصلاحيات في APK | `FOREGROUND_SERVICE` · `FOREGROUND_SERVICE_SPECIAL_USE` · `POST_NOTIFICATIONS` · `RECEIVE_BOOT_COMPLETED` · `PACKAGE_USAGE_STATS` · `QUERY_ALL_PACKAGES` · `SYSTEM_ALERT_WINDOW` · `ACCESS_NETWORK_STATE` · `WAKE_LOCK` (WorkManager) · `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (androidx.core) — **بلا `INTERNET`** |
| الشاشات | 5 تبويبات: الرئيسية · التطبيقات · الحماية · السجل · الإعدادات (+ تفصيل تطبيق · الميزانية والدورة · شارة شريط الحالة · اللغة · النافذة الذكية · عن ميزان · دليل الاستخدام) |
| البناء المحلي | JDK 21 · Gradle 8.13 · AGP 8.13.2 · Kotlin 2.2.21 · compileSdk/targetSdk 36 · minSdk 26 |

## البوابة

```bash
./gradlew :app:testDebugUnitTest :core:data:testDebugUnitTest :core:platform:testDebugUnitTest :core:domain:test lintDebug assembleDebug
./gradlew assembleRelease
```

CI يشغّل نفس البوابة، ثم يتحقق من غياب `INTERNET` في APK المبني، ثم يبني `assembleRelease`.

## ما تغيّر في 1.3.0 (فوق 1.2.0)

1. **النافذة الذكية (8.1):** مراقب التطبيق الأمامي داخل خدمة VPN، بطاقة فوق التطبيق أو إشعار بديل،
   أربعة إجراءات، عدّاد مؤقت، سؤال التطبيق الجديد، شاشة إعدادات، بطاقة «استثناءات نشطة».
2. **إصلاحات النافذة الذكية:** لغة البطاقة تتبع اختيار التطبيق، ربط `ViewTreeViewModelStoreOwner`،
   واستثناء SystemUI ولوحات المفاتيح والمشغّل من السؤال.
3. **إغلاق النطاق:** حذف قسم «قادم قريباً» ونصوصه الـ12 من الإعدادات؛ لا زر معطّل ولا وعد مستقبلي.
4. **قاعدة البيانات:** حذف `network_profiles` نهائياً بهجرة 7→8 مع `8.json`.
5. **إصلاحات واجهة/منصة:** ثيم داكن ثابت لشاشات إعداد الودجات والنافذة عند الإقلاع؛ بلاطة الإعدادات
   السريعة تستخدم `startActivityAndCollapse`؛ ودجة السرعة لا تقول «متوقف» عند برودة العملية والمراقبة
   مفعّلة؛ زر ⋯ في الحماية له وصف لـTalkBack؛ إيقاف الحارس المُلغى يكتب «إيقاف» عبر نطاق متتبَّع؛
   مستقبِلات التنبيه والإقلاع آمنة مع `goAsync` الغائب؛ `bundle` بلا تقسيم لغات.
6. **اختبارات محلية كاملة:** Robolectric 4.18.1 + Compose UI + Room testing + WorkManager testing
   بلا هاتف (`docs/06-testing.md`).

## ما لم يُتحقَّق منه على جهاز (بصراحة)

- نفق `tun0` الفعلي وحجب الحزم في النواة، ونافذة موافقة VPN النظامية.
- أرقام `NetworkStatsManager` على أجهزة حديثة بعد 1.2.0 (القياس التاريخي ≤1% موثّق في `docs/12 §9.1`).
- سلوك One UI/سامسونج مع 1.3.0 (التحقق التاريخي للنافذة الذكية في `docs/12 §23.1`).
- عرض Glance الحقيقي داخل مشغّل الشاشة الرئيسية وسحب الودجات.
- استهلاك البطارية وإقلاع جهاز حقيقي.

هذه البنود تحتاج جهازاً حقيقياً؛ لم يُثبَّت 1.3.0 على أي هاتف ضمن إغلاق المشروع.

## أين تقرأ

- `README.md` — نظرة عامة وبوابة البناء.
- `docs/06-testing.md` — ما يثبته Robolectric محلياً وحدوده.
- `docs/12-progress.md` — سجل الإصدارات والأدلة والقياسات التاريخية.
- `docs/16-feature-pack-v2.md` — أرشيف ما نُفّذ في 2.0 وما أُلغي.
- `docs/14-user-guide*.md` و`docs/15-privacy.md` — دليل المستخدم وسياسة الخصوصية.
