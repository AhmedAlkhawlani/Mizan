# 02 — منصة أندرويد: ما يمكن وما لا يمكن

> هذا أهم ملف في المخطط. أي قرار مخالف لما هنا سيُنتج تطبيقاً لا يعمل على الأجهزة الحقيقية.

## 1) قياس السرعة اللحظية — ممكن بدون صلاحيات

| API | ماذا يعطي | ملاحظات |
|---|---|---|
| `TrafficStats.getTotalRxBytes()/getTotalTxBytes()` | إجمالي الجهاز التراكمي منذ الإقلاع | لا يحتاج صلاحية؛ يشمل Wi‑Fi وخلوي |
| `TrafficStats.getMobileRxBytes()/getMobileTxBytes()` | الخلوي فقط | تراكمي |
| `TrafficStats.getRxBytes(iface)` | واجهة محددة (wlan0/rmnet0) | مفيد لفصل Wi‑Fi عن الخلوي |
| `TrafficStats.getUidRxBytes(uid)` | **غير موثوق** لأي UID غير تطبيقك | منذ Android 7 يعيد `UNSUPPORTED` |

**القرار:** السرعة اللحظية تُحسب من فرق العدّادات الكلية على مستوى الجهاز/الواجهة كل ثانية.
لا نحاول نسبة السرعة اللحظية لتطبيق معيّن في v1. `VpnService` في المرحلة 6 يقيس محاولات
المحظور فقط ولا يمرّر ترافيك المسموح (انظر §7).

## 2) استهلاك كل تطبيق — ممكن مع Usage Access

| الخيار | يحتاج | يعطي | حدود |
|---|---|---|---|
| `NetworkStatsManager.queryDetailsForUid(...)` | صلاحية `PACKAGE_USAGE_STATS` عبر إعدادات النظام | بايتات لكل UID/Hash داخل نطاق زمني | بكت (bucket) وليس لحظياً؛ قد يتأخر دقائق |
| `NetworkStatsManager.querySummaryForDevice(...)` | نفس الصلاحية | ملخص الجهاز حسب نوع الشبكة | للتحقق والمقارنة |
| `UsageStatsManager` | نفس الصلاحية | التطبيق في المقدمة | اختياري لتصنيف «خلفية/أمامية» |
| `VpnService` + TUN | موافقة VPN | حظر حقيقي وعدّ محاولات المحظور | VPN نشط واحد فقط؛ أيقونة VPN؛ استهلاك بطارية؛ لا يمرّر ترافيك المسموح بلا `INTERNET` |

**القرار:**
- v1: `NetworkStatsManager` للاستهلاك التاريخي لكل تطبيق، مع مزامنة كل 15 دقيقة وعند فتح التطبيق.
- مرحلة 6: `VpnService` لحظر التطبيقات المحظورة محلياً وعدّ محاولاتها، بلا إذن `INTERNET`.

**كيف تُطلب الصلاحية؟**
```kotlin
val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
```
والتحقق:
```kotlin
val appOps = context.getSystemService(AppOpsManager::class.java)
val mode = appOps.checkOpNoThrow(
    AppOpsManager.OPSTR_GET_USAGE_STATS,
    Process.myUid(),
    context.packageName
)
val granted = mode == AppOpsManager.MODE_ALLOWED
```
وتُعلَن في المانيفست:
```xml
<uses-permission
    android:name="android.permission.PACKAGE_USAGE_STATS"
    tools:ignore="ProtectedPermissions" />
```

## 3) الشبكات المقنّنة والهوتسبوت

| السؤال | API | ملاحظة |
|---|---|---|
| هل الشبكة الحالية مقنّنة؟ | `ConnectivityManager.isActiveNetworkMetered` | ✅ الأساس |
| هل المستخدم قال «غير مقنّنة» مؤقتاً؟ | `NET_CAPABILITY_TEMPORARILY_NOT_METERED` (API 30) | ✅ |
| Wi‑Fi أم خلوي؟ | `NetworkCapabilities.TRANSPORT_WIFI/CELLULAR` | ✅ |
| تجوال؟ | `NET_CAPABILITY_NOT_ROAMING` | ✅ |
| اسم الشبكة (SSID)؟ | `WifiInfo` من `NetworkCapabilities` | ⚠️ يحتاج `ACCESS_FINE_LOCATION` على Android 10+ |
| هل أنا نقطة اتصال (Hotspot)؟ | `TetheringManager`/حالة النظام | ⚠️ واجهات محدودة |
| استهلاك الدورة من المشغّل | `NetworkStatsManager` + `SubscriptionManager` | ⚠️ لا توجد واجهة موحّدة موثوقة |

**القرار:** لا نطلب صلاحية الموقع لأجل SSID. بدلاً منها:
- نستخدم `isActiveNetworkMetered` كمصدر أساسي.
- المستخدم ينشئ **ملفات تعريف** (اسم حر): «البيت — غير مقنّن»، «هوتسبوت — مقنّن 2GB»، ويربطها يدوياً بالشبكة الحالية.
- عند تغيّر الشبكة نسأل مرة واحدة: «هل نعتبر هذه الشبكة مقنّنة؟».

## 4) التنبيهات التي «لا تختفي إلا بالضغط»

| القدرة | API | الحقيقة |
|---|---|---|
| إشعار دائم لا يُكنسل بالسحب | `setOngoing(true)` + `setAutoCancel(false)` | ✅ على معظم الأجهزة، مع اختلافات من الشركات |
| صوت عند الظهور | قناة `IMPORTANCE_HIGH` + `setSound` | ✅ |
| إبقاء الشاشة/إظهار ملء الشاشة | `USE_FULL_SCREEN_INTENT` | ❌ مقيّد في Android 14 لتطبيقات المكالمات/المنبّه فقط |
| إشعار يتطلب ضغطاً | `setOngoing(true)` + إجراء «حسناً» | ✅ الأفضل عملياً |
| إعادة إظهاره دورياً | `AlarmManager`/`WorkManager` | ⚠️ Exact alarms مقيّدة على 12+ |

**القرار:** قناة `IMPORTANCE_HIGH` + إشعار `ongoing` بصوت وإجراء «حسناً»، مع إعادة الإظهار عند
كل حدث. لا نعتمد على full-screen intent.

## 5) الخدمة الأمامية (Foreground Service)

- مطلوبة لقياس مستمر؛ بدونها سيقتل النظام العملية.
- Android 14+: يجب تحديد `foregroundServiceType`:
  - `dataSync` ⇒ يتطلب `FOREGROUND_SERVICE_DATA_SYNC`، ومقيّد في الخلفية.
  - `specialUse` ⇒ يتطلب `FOREGROUND_SERVICE_SPECIAL_USE` وتبريراً في Play.
- إشعار الخدمة إلزامي ولا يمكن إخفاؤه.
- **القرار:** `specialUse` مع تبرير واضح، مع مفتاح «إيقاف المراقبة» للمستخدم، وتقليل التحديث للثانية فقط أثناء التشغيل الظاهر.

## 6) العمل في الخلفية

| الأداة | الاستخدام | القيود |
|---|---|---|
| `ForegroundService` | القياس اللحظي | إشعار إلزامي |
| `WorkManager` | مزامنة كل 15 دقيقة | الحد الأدنى 15 دقيقة |
| `AlarmManager` | منتصف الليل/الدورة | Exact يحتاج صلاحية ومقيّد |
| `RECEIVE_BOOT_COMPLETED` | إعادة الجدولة بعد الإقلاع | ✅ |

**القرار:** التصفير اليومي يُفحص عند: فتح التطبيق، بدء الخدمة، واستيقاظ WorkManager. لا نعتمد على منبّه دقيق.

## 7) `VpnService` للحظر الحقيقي (مرحلة 6)

**قرار 2026-11-02: حجب فقط، بلا إذن `INTERNET`.**

- `VpnService.prepare()` → موافقة المستخدم.
- `Builder.addAllowedApplication` للتطبيقات **المحظورة فقط**؛ بقية التطبيقات تبقى خارج النفق.
- TUN يستقبل حزم المحظور فقط وتُسقط فوراً؛ لا يُفتح أي مقبس خارجي ولا يُمرَّر ترافيك.
- الفائدة: يبقى التطبيق بلا إذن `INTERNET`، فلا يستطيع الاتصال بأي سيرفر حتى لو أراد.
- الأثر: عدّاد VPN يغطي **محاولات المحظور** فقط؛ استهلاك المسموح يبقى من `NetworkStatsManager`،
  والسرعة اللحظية لكل تطبيق تبقى خارج النطاق (بخلاف الافتراض الأولي في §1).
- قيود: VPN واحد فقط؛ لا يعمل مع VPN آخر؛ أيقونة في شريط الحالة؛ استهلاك بطارية؛ سياسات Play صارمة.
- **القرار:** مرحلة منفصلة اختيارية، مع شاشة شرح صريحة، وبدون أي إرسال بيانات خارج الجهاز.

**التنفيذ في 6.2 (`MizanVpnService`):**
- الخدمة معلنة بـ`android:permission="android.permission.BIND_VPN_SERVICE"` مع فلتر
  `android.net.VpnService`، و`foregroundServiceType="specialUse"` ونوعه الفرعي
  `blocking_only_vpn_firewall`، وإشعار قناة LOW صامت بإجراء «إيقاف».
- النفق مزدوج المكدّس: عنوان `10.111.222.1/32` و`fd00:6d69:7a61:6e::1/128`، مسار افتراضي
  `0.0.0.0/0` و`::/0`، DNS وهمي `10.111.222.2` و`fd00:6d69:7a61:6e::2`، MTU 1500،
  و`setBlocking(true)`. حلقة قراءة واحدة تقرأ كل حزمة وتُسقطها؛ لا مقبس، ولا NAT، ولا إعادة توجيه.
- المخطط النقي `planVpnTunnel` في `:core:domain` ينقّي القائمة (فارغ، اسم الحزمة الذاتي، غير
  المثبّت) ويوحّد ويرتّب. مخطط `null` أو عدد تطبيقات صفر ⇒ لا `establish()`، لأن Builder بلا
  `addAllowedApplication` يوجّه **كل** تطبيقات الجهاز إلى النفق.
- تعديل القائمة أثناء التشغيل لا يعدّل نفقاً قائماً: الخدمة تعيد البناء داخلياً بجولة جديدة من
  عدّاد `generation` يمنع سباق حلقة قديمة مع نفق جديد. التفضيل محفوظ في DataStore
  (`data_saver_enabled`، والقوائم في `firewall_lists` + `active_firewall_list` + مفاتيح `firewall_list_<id>_*`؛
  مفتاح `data_saver_blocked_packages` القديم يُقرأ مرة واحدة لترحيل قائمة 1.x).
- الإيقاف الصريح يصل كأمر `ACTION_STOP` إلى الخدمة التي تغلق `ParcelFileDescriptor` ثم
  `stopSelf`؛ `stopService` وحدها لا تدمّر خدمة VPN نشطة لأن النظام يمسكها. بعد الإغلاق يُحرَّر
  الربط ويُستدعى `onDestroy`.
- قيود معروفة: الحجب بالـUID (تطبيقات تشترك في UID واحد تُحجب معاً). لا صلاحية جديدة على
  المستخدم ولا إذن `INTERNET`.

**التنفيذ في 1.2.0/1.3.0 (ما بقي بعد التنظيف):**
- **حذف عدّاد المحاولات:** لم يعد النفق يحلل رؤوس الحزم ولا يستدعي `getConnectionOwnerUid`؛ حلقة
  القراءة تملأ مخزنًا واحدًا معاد الاستخدام وتُسقط ما يصل. القراءة نفسها هي ما يجعل الواجهة
  تُسقط الترافيك، فلا حاجة لأي حساب. حُذفت معها `BlockedTraffic` و`IpPacket` و`FlowOwnerCache`
  و`SaverTrafficHolder` وبطاقة العدّاد.
- **قرار الحجب:** `shouldBlockTraffic(resolved) = resolved.connected` في `:core:domain` — لا مقنّن
  ولا نطاق: القائمة الفعّالة تُطبَّق على كل الشبكات. `AndroidNetworkStateSource` يسأل عن الشبكة
  **تحت** نفق VPN (`allNetworks` بلا VPN) حتى لا يعدّ النفق نفسه اتصالاً؛ لا شيء تحته = لا اتصال =
  إغلاق النفق ونشر `SaverPause.NO_CONNECTION` مع إبقاء الخدمة والمفتاح مفعّلين.
- **متابعة الشبكة:** `NetworkRequest` مرشّح بالنقل (WIFI|CELLULAR|ETHERNET) مع `@Volatile blocking`؛
  `onNetworkChanged` يعيد البناء فقط عند تغيّر القرار فعلياً. `unregisterNetworkCallback` في
  الإيقاف الصريح و`onRevoke` يمنع سباق حدث متأخر.
- **شاشة الحماية:** `SaverViewModel` يجمع خمسة مصادر: التفعيل، `blockedPackages` (من القائمة
  الفعّالة)، `listState` (التطبيقات المثبتة + الاستخدام + الفلتر/الترتيب/التراجع)،
  `SaverStateHolder`، و`guardContext` (الشبكة المحلولة من `ResolvedNetworkHolder`، القوائم،
  `otherVpnActive`، والاستثناءات من `SmartWindowGrantsHolder`). لا استدعاء `NetworkStatsManager`
  هنا ولا صلاحية جديدة.
- **النافذة الذكية (8.1):** `BlockedAppWatcher` داخل الخدمة يقرأ `UsageStatsManager.queryEvents`
  عند إضاءة الشاشة فقط؛ `SmartWindowOffer` يستثني ميزان والمشغّل وSystemUI ولوحات المفاتيح
  المفعّلة (`AndroidInstalledAppsSource.systemSurfaces()`). البطاقة `ComposeView` تُربط بمالكي
  Lifecycle/ViewModelStore/SavedState وتُبنى بسياق `AppLanguage.localized`، والإشعار البديل عند
  رفض `SYSTEM_ALERT_WINDOW`.
- **الهوية:** مخطط داكن ثابت (لا Dynamic Color) على كل الشاشات، و`LocalizedDirection` في الجذر
  وكل نشاط، والنصوص في `values/` و`values-en/`، والأرقام تُعرض LTR داخل جملة RTL.

## 8) الصلاحيات المطلوبة (القائمة النهائية لـ 1.3.0)

```xml
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<uses-permission android:name="android.permission.PACKAGE_USAGE_STATS"
    tools:ignore="ProtectedPermissions" />
<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES"
    tools:ignore="QueryAllPackagesPermission" />
<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
```
- **لا `INTERNET`**: أُزيل بقرار 2026-11-02. الحجب لا يمرّر ترافيكاً ولا يفتح مقبساً خارجياً،
  فلا يحتاجه التطبيق؛ وبقاؤه غائباً هو أقوى ضمانة أن ميزان لا يتصل بأي سيرفر.
- **`SYSTEM_ALERT_WINDOW` هي الصلاحية الوحيدة المضافة بعد v1**، والاستثناء الوحيد المسموح في
  `docs/05 §8`: النافذة الذكية في 8.1 ترسم بطاقة فوق التطبيق المحجوب. تُطلب **فقط** عند تفعيل
  الميزة من شاشتها (لا عند التثبيت، ولا في الخلفية، ولا عند الإقلاع)، ورفضها لا يعطّل الميزة:
  السؤال يصل كإشعار علوي بالإجراءات الأربعة نفسها. لا شيء آخر في التطبيق يستخدم هذه الصلاحية.
- خدمة VPN (`MizanVpnService`، 6.2) تعلن `android:permission="android.permission.BIND_VPN_SERVICE"`،
  وهي صلاحية على مستوى المكوّن لا إذن مستخدم، ولا تُضاف إلى القائمة أعلاه.
- `QUERY_ALL_PACKAGES` لأجل عرض أسماء التطبيقات؛ بديله `<queries>` إن أمكن لتقليل سياسة Play.
- لا `READ_PHONE_STATE`، ولا `ACCESS_FINE_LOCATION` في v1.

**صلاحيتان تظهران في APK ولا تُكتبان هنا، لأنهما مدمجتان من المكتبات لا منّا:**

| الصلاحية | المصدر | الأثر |
|---|---|---|
| `WAKE_LOCK` | `androidx.work:work-runtime` | إبقاء الجهاز مستيقظاً أثناء مزامنة دورية |
| `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | `androidx.core` | صلاحية داخلية للتطبيق نفسه تحمي مستقبلاته |

تُتحقَّق القائمة الفعلية من الـAPK لا من المصدر: `aapt2 dump permissions <apk>`.
آخر تحقق (1.3.0): لا `INTERNET`، والصلاحيات في APK هي الثماني أعلاه (ومنها `SYSTEM_ALERT_WINDOW`)
+ `WAKE_LOCK` و`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

## 9) خصوصية ودقة — قواعد صارمة

1. لا نجمع أسماء مواقع ولا DNS ولا محتوى.
2. لا نرسل أي شيء للخارج؛ التطبيق يعمل كلياً offline.
3. عندما نعرض رقماً من `NetworkStatsManager` نقول إنه «حتى آخر مزامنة»، لا «لحظي».
4. عند تعذّر القياس نعرض «—» ولا نخمّن.
5. تُوسم الأيام الجزئية `partial` في قاعدة البيانات والواجهة.

## 10) مصفوفة القدرات باختصار

| الميزة | ممكن؟ | الطريقة | ملاحظة |
|---|---|---|---|
| سرعة لحظية للجهاز | ✅ | TrafficStats | دقة جيدة |
| سرعة لحظية لكل تطبيق | ⚠️ | VpnService فقط | مرحلة 6 |
| استهلاك كل تطبيق | ✅ | NetworkStatsManager | يحتاج Usage Access |
| منع تطبيق من الشبكة | ✅ | VpnService | بدون root |
| قتل تطبيق | ✅ | `ActivityManager.killBackgroundProcesses` | غير موثوق؛ نتجنبه — الحظر أفضل |
| تمييز مقنّن | ✅ | isActiveNetworkMetered | ✅ |
| SSID الشبكة | ⚠️ | WifiInfo + موقع | نتجنبه في v1 |
| إشعار دائم بصوت | ✅ | Ongoing + channel | اختلافات OEM |
| Widget | ✅ | Glance | ✅ |
| QS Tile | ✅ | TileService | ✅ |
