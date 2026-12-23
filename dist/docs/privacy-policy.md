# 15 — سياسة الخصوصية

> **سارية من:** 2026-11-05 · **آخر تحديث:** 2026-12-23 · **تنطبق على:** Mizan 1.3.0 (`com.maknoon.mizan`)

## بالعربية

### الخلاصة

ميزان عدّاد بيانات يعمل على جهازك وحده. **لا يجمع شيئاً، ولا يرسل شيئاً، ولا يملك صلاحية الاتصال
بالإنترنت أساساً.** كل الأرقام التي يراها المستخدم تُقرأ من نظام أندرويد وتُخزَّن في قاعدة بيانات
محلية خاصة بالتطبيق.

### ما لا نفعله إطلاقاً

- لا حساب، ولا تسجيل، ولا بريد إلكتروني.
- لا تحليلات، ولا تتبّع، ولا إعلانات، ولا معرّفات إعلانية.
- لا اتصال بأي خادم: التطبيق **لا يعلن** صلاحية `android.permission.INTERNET`، فلا يستطيع
  إرسال بايت واحد إلى الشبكة، ولا استقبال تحديثات أو تعليمات من أي طرف.
- لا قراءة للرسائل، ولا لجهات الاتصال، ولا للموقع، ولا لسجل المكالمات، ولا لمعرّفات الجهاز
  (IMEI/MAC/SSID/Android ID).
- لا بيع أو مشاركة بيانات مع أي جهة، لعدم وجود بيانات تُشارك.

### ما يقرأه التطبيق، وأين يبقى

| المصدر | ما يُقرأ | أين يُخزَّن | لماذا |
|---|---|---|---|
| `TrafficStats` | عدّادات بايتات الجهاز (رفع/تنزيل) لكل واجهة | Room داخل التطبيق، بالساعة وباليوم | السرعة اللحظية والسجل والميزانيات |
| `NetworkStatsManager` | عدّادات بايتات كل تطبيق، بعد منح صلاحية الاستخدام | Room داخل التطبيق | تبويب التطبيقات وتفاصيلها |
| `UsageStatsManager` | اسم حزمة التطبيق الذي انتقل إلى المقدمة (فقط عند تفعيل النافذة الذكية وإضاءة الشاشة) | في الذاكرة فقط، لا يُخزَّن | النافذة الذكية عند فتح تطبيق محجوب |
| `ConnectivityManager` | نوع الشبكة الحالية وهل هي متصلة | حالة لحظية، لا تُخزَّن | شريحة الشبكة وإغلاق النفق عند انقطاع الاتصال |
| `PackageManager` | أسماء التطبيقات وأيقوناتها وحزم لوحة المفاتيح والمشغّل | لا يُخزَّن خارج القائمة التي تُنشئها | قوائم السماح واستثناء SystemUI/الكيبورد |
| إعدادات المستخدم | الميزانيات، يوم الدورة، القوائم والاستثناءات، التفضيلات | DataStore وRoom داخل التطبيق | تذكّر اختياراتك |

كل ما سبق يبقى على الجهاز. لا نسخة سحابية: `android:allowBackup="false"` مع
`dataExtractionRules` و`backup_rules` يستبعد كل المجالات من النسخ السحابي والنقل بين الأجهزة.

### الصلاحيات

لا صلاحية موقع، ولا رسائل، ولا جهات اتصال، ولا `AccessibilityService`. الصلاحيات المعلنة:

- `PACKAGE_USAGE_STATS` (يُمنح من إعدادات النظام): أرقام كل تطبيق وتحديد التطبيق الأمامي للنافذة الذكية.
- `QUERY_ALL_PACKAGES`: عرض أسماء التطبيقات وأيقوناتها في القوائم.
- `SYSTEM_ALERT_WINDOW` (اختيارية، تُطلب فقط عند تفعيل النافذة الذكية): رسم البطاقة فوق التطبيق المحجوب.
  عند رفضها تعمل الميزة بإشعار بديل.
- `POST_NOTIFICATIONS` · `FOREGROUND_SERVICE(_SPECIAL_USE)` · `RECEIVE_BOOT_COMPLETED` ·
  `ACCESS_NETWORK_STATE`.

### جدار الحماية (اختياري)

عند تفعيله، ينشئ التطبيق نفق `VpnService` **محلياً وبغرض الحجب فقط**:

- لا يوجّه الترافيك إلى خادم، ولا يمرّ عبر أي طرف ثالث، ولا يفتح أي مقبس خارجي.
- لا يفكّ تشفيراً ولا يقرأ محتوى الحزم ولا يعدّ بايتات محجوبة؛ يقرأ النفق ويُسقط ما يصله،
  فيمنع حزم التطبيقات غير المسموح لها من الوصول للشبكة.
- التطبيقات غير المحجوبة تُستثنى من النفق ولا تمرّ به أصلاً.
- إيقاف المفتاح أو إلغاء الموافقة من إعدادات النظام يُغلق النفق فوراً.

### التصدير والمشاركة

تصدير CSV يحدث فقط عندما تطلبه أنت، عبر منتقي ملفات النظام، ويُكتب الملف حيث تختار. لا يقرأ
ميزان أي ملف ولا يرفعه. مسؤولية ما تفعله بالملف بعد تصديره عليك.

### الاحتفاظ والحذف

- السجل اليومي وبالساعة يبقى في قاعدة بيانات التطبيق حتى تحذفه.
- **مسح بيانات التطبيق** من إعدادات أندرويد يمسح كل السجل والإعدادات نهائياً.
- إزالة التطبيق تمسح بياناته أيضاً.
- لا نملك نسخة من بياناتك على أي خادم، فلا يمكننا استرجاعها أو حذفها نيابة عنك — لا شيء لدينا.

### الأطفال

التطبيق لا يجمع بيانات من أي مستخدم، بمن فيهم الأطفال، ولا يعرض إعلانات.

### التغييرات

أي تغيير في هذه السياسة يُوثَّق في المستودع مع الإصدار الذي أدخله. نطاق التطبيق مغلق عند 1.3.0،
ولا يوجد فيه مسار لإرسال بيانات ولا خطة لإضافة واحد.

### التواصل

للاستفسار أو الإبلاغ عن مشكلة خصوصية، افتح Issue في مستودع المشروع، أو راسل المشرف عبر قناة
المشروع نفسها. لا نطلب بيانات شخصية للرد.

---

## In English

### Summary

Mizan is a data meter that runs entirely on your device. It collects nothing, sends nothing, and
does not even hold the `android.permission.INTERNET` permission, so it is technically incapable
of network communication. Every figure it shows is read from Android and stored in the app's
private local database.

### What Mizan never does

- No account, sign-up, or email address.
- No analytics, tracking, ads, or advertising identifiers.
- No server communication. Without the `INTERNET` permission the app cannot send or receive a
  single byte and cannot be updated or instructed remotely.
- No access to SMS, contacts, location, call logs, or device identifiers (IMEI/MAC/SSID/Android ID).
- No selling or sharing of data, because there is no data to share.

### What it reads and where it stays

| Source | Read | Stored | Purpose |
|---|---|---|---|
| `TrafficStats` | Device byte counters per interface | Room, hourly and daily, inside the app | Live speed, history, budgets |
| `NetworkStatsManager` | Per-app byte counters, after you grant Usage access | Room, inside the app | Apps tab and app details |
| `UsageStatsManager` | Package name of the foreground app (only while the smart window is on and the screen is lit) | In memory only, never stored | Smart window when a blocked app opens |
| `ConnectivityManager` | Current transport and whether anything is connected | Live state, not stored | Network chip and closing the tunnel with no connection |
| `PackageManager` | App names, icons, launcher and keyboard packages | Not stored beyond the lists you create | Allow lists and excluding SystemUI/keyboards |
| Your settings | Budgets, cycle day, lists and exceptions, preferences | DataStore and Room, inside the app | Remembering your choices |

Nothing leaves the device. Cloud backup is disabled (`android:allowBackup="false"` with
`dataExtractionRules` and `backup_rules` excluding every domain from cloud backup and device
transfer).

### Permissions

No location, SMS, contacts, or `AccessibilityService`. Declared permissions:

- `PACKAGE_USAGE_STATS` (granted from system settings): per-app figures and the foreground app for
  the smart window.
- `QUERY_ALL_PACKAGES`: app names and icons in the lists.
- `SYSTEM_ALERT_WINDOW` (optional, requested only when the smart window is switched on): draw the
  card over the blocked app. When refused, the feature works through a notification.
- `POST_NOTIFICATIONS` · `FOREGROUND_SERVICE(_SPECIAL_USE)` · `RECEIVE_BOOT_COMPLETED` ·
  `ACCESS_NETWORK_STATE`.

### Firewall (optional)

When enabled, the app creates a **local, blocking-only** `VpnService` tunnel:

- Traffic is never routed to a server or any third party, and no upstream socket is opened.
- No decryption, no payload inspection, and no blocked-byte counter: the tunnel is read and the
  packets are discarded, which is what stops apps outside the allow list from reaching the network.
- Apps that are allowed are excluded from the tunnel entirely.
- Turning the switch off, or revoking VPN consent in system settings, tears the tunnel down at once.

### Export and sharing

A CSV export happens only when you request it, through the system file picker, and is written
wherever you choose. Mizan never reads or uploads files. What you do with the exported file is up
to you.

### Retention and deletion

- Usage history stays in the app's database until you delete it.
- **Clear app data** in Android settings erases all history and preferences permanently.
- Uninstalling the app also erases its data.
- We hold no copy of your data on any server, so there is nothing for us to retrieve or delete.

### Children

The app collects no data from any user, including children, and shows no ads.

### Changes

Any change to this policy is recorded in the project repository alongside the release that
introduces it. The app's scope is closed at 1.3.0: it has no data-egress path and no plan to add one.

### Contact

For privacy questions, open an Issue in the project repository or reach the maintainer through the
project's own channel. No personal information is required to get an answer.
