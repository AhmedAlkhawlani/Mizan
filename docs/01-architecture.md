# 01 — الهندسة والوحدات (الواقع النهائي 1.3.0)

## نظرة عامة

```text
┌────────────────────────────────────────────────────────────┐
│                :app (UI · الخدمات · الودجات)                 │
│  Compose · Navigation · ViewModels · Glance · Tile · VPN    │
└───────────────▲──────────────────────────────▲─────────────┘
                │ Flow/StateFlow               │
┌───────────────┴──────────────────────────────┴─────────────┐
│                     :core:domain                            │
│  محاسب الترافيك · الميزانيات · الدورات · القوائم · SmartWindow │
└───────────────▲──────────────────────────────▲─────────────┘
                │                              │
┌───────────────┴───────────┐   ┌──────────────┴─────────────┐
│        :core:data         │   │      :core:platform        │
│ Room v8 · DataStore · Repos│   │ TrafficStats · NetworkStats│
│ CSV · AlertCoordinator     │   │ Connectivity · PackageMgr  │
└───────────────────────────┘   └────────────────────────────┘
┌────────────────────────────────────────────────────────────┐
│                  :core:designsystem                         │
│  MizanTheme (داكن) · MizanPalette · FractionBar · UsageBarChart │
└────────────────────────────────────────────────────────────┘
```

## الوحدات

| الوحدة | المسؤولية | يعتمد على |
|---|---|---|
| `:app` | الشاشات، ViewModels، الخدمات (`MonitoringService`, `MizanVpnService`)، النافذة الذكية، الودجات، البلاطة، المستقبِلات | كل الوحدات |
| `:core:domain` | Kotlin/JVM خالص: `TrafficAccountant`, `BudgetAlertEngine`, `BillingCycleCalculator`, `ByteFormatter`, `BidiText`, `FirewallList`, `SmartWindow`, `VpnTunnelPlan`, `GuardList` | — |
| `:core:data` | `MizanDatabase` (v8)، DAOs، `MizanSettings` (DataStore)، مستودعات الاستخدام، `UsageCsv`، `BudgetAlertCoordinator`، `WidgetConfigStore` | domain |
| `:core:platform` | `AndroidTrafficSource`, `AndroidNetworkStatsSource`, `AndroidNetworkStateSource`, `AndroidInstalledAppsSource` (+ `systemSurfaces`), `UsageAccess`, `AndroidDefaultApps` | domain |
| `:core:designsystem` | السمة الداكنة والمكوّنات المشتركة | — |

لا `:feature:*` — كل الشاشات في `:app`، والمنطق الخالص في `:core:domain` مُختبر على JVM.

## تدفّق البيانات

1. **لحظي (1 ثانية):** `MonitoringService` → `TrafficStats` → `DeviceUsageRepository`/`TrafficAccountant`
   → `MonitoringStateHolder` → الرئيسية/الودجات/البلاطة/الإشعار.
2. **دوري (15 دقيقة + عند الفتح):** `WorkManager` → `AndroidNetworkStatsSource` → `AppUsageRepository` → Room.
3. **يومي:** عند تغيّر اليوم المحلي تُفتح دورة يوم جديدة وتُوسم الأيام الناقصة `partial`، وتُقيَّم
   الميزانيات كل دقيقة من الخدمة وبعد كل مزامنة.
4. **الحماية:** `MizanVpnService` يقرأ `MizanSettings.activeFirewallList` + `SmartWindowGrantsHolder`
   → `managedBlockedPackages` → `planVpnTunnel` → `addAllowedApplication`؛ `BlockedAppWatcher` يراقب
   التطبيق الأمامي عند إضاءة الشاشة ويسأل عبر `SmartWindowController`.

## الحالة والـ DI

- لا Hilt ولا Dagger: `MizanDatabaseProvider` (Room) و`MizanSettings` (DataStore) وكائنات حالة
  (`MonitoringStateHolder`, `SaverStateHolder`, `SmartWindowGrantsHolder`, `ResolvedNetworkHolder`).
- الخدمات تعمل على `CoroutineScope` مرتبط بدورة حياتها؛ الواجهة تجمع `StateFlow` بـ`collectAsStateWithLifecycle`.
- لا عمل ثقيل على `Dispatchers.Main`.

## التخزين

- Room **v8**: `device_daily` · `device_hourly` · `device_state` · `app_daily` · `budgets` · `alert_events`.
  (حُذف `network_profiles` في الهجرة 7→8.)
- DataStore `mizan_settings`: التفعيل، الدورة، القوائم، الشارة، اللغة عبر SharedPreferences منفصلة
  (`LanguagePreference`) لأنها تُقرأ في `attachBaseContext` قبل أي كوروتين.
- DataStore `mizan_widgets`: إعداد كل نسخة ودجة.
