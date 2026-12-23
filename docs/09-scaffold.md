# 09 — إعداد البناء الفعلي (1.3.0)

> استُبدل هذا الملف (كان سقالة Gradle الأولية بإصدارات قديمة وHilt وTurbine لم تُستخدم قط) بوصف
> الإعداد الفعلي على القرص.

## الوحدات

| الوحدة | النوع | ملاحظات |
|---|---|---|
| `:app` | Android Application | Compose · Navigation · Glance · WorkManager · Room/DataStore عبر `:core:data` |
| `:core:domain` | Kotlin/JVM خالص | بلا أي `android.*` |
| `:core:data` | Android Library | Room (KSP) · DataStore · مستودعات · CSV · `alert_events` |
| `:core:platform` | Android Library | أغلفة `TrafficStats` · `NetworkStatsManager` · `ConnectivityManager` · `PackageManager` · `UsageAccess` |
| `:core:designsystem` | Android Library | السمة الداكنة والمكوّنات المشتركة |

## الإصدارات (`gradle/libs.versions.toml`)

| المكوّن | الإصدار |
|---|---|
| AGP / Gradle | 8.13.2 / 8.13 |
| Kotlin / KSP | 2.2.21 / 2.2.21-2.0.5 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 |
| Java / Kotlin JVM target | 17 (يعمل على JDK 21) |
| Compose BOM | 2025.10.01 |
| activity-compose | 1.12.2 |
| lifecycle | 2.10.0 |
| navigation-compose | 2.9.8 |
| room | 2.7.2 |
| datastore | 1.1.7 |
| work-runtime-ktx / work-testing | 2.10.5 |
| glance-appwidget | 1.2.0 |
| coroutines | 1.10.2 |
| Robolectric | 4.18.1 |
| androidx.test core / ext-junit | 1.7.0 / 1.3.0 |
| junit / truth | 4.13.2 / 1.4.4 |

**لا Hilt، لا Turbine، لا MockK، لا Dagger** — الحقن يدوي عبر `MizanDatabaseProvider` و`MizanSettings`
وكائنات الحالة (`MonitoringStateHolder`, `SaverStateHolder`, `SmartWindowGrantsHolder`).

## إعدادات مهمة

- `app/build.gradle.kts`: `isMinifyEnabled = true` و`isShrinkResources = true` للإصدار،
  `bundle { language { enableSplit = false } }`، `testOptions.unitTests` بذاكرة 2GB و`isIncludeAndroidResources`.
- `core/data`: KSP يكتب المخططات إلى `core/data/schemas/`، واختبارات الهجرة تقرؤها من assets.
- `app/proguard-rules.pro`: يبقي منشئي `ListenableWorker` ومستقبِلات Glance.
- التوقيع: `keystore.properties` (مستبعد من git) أو متغيرات `MIZAN_RELEASE_*`؛ عند غيابها يُبنى
  الإصدار غير موقّع (مسار F‑Droid).

## الأوامر

```bash
./gradlew :app:testDebugUnitTest :core:data:testDebugUnitTest :core:platform:testDebugUnitTest :core:domain:test lintDebug assembleDebug
./gradlew assembleRelease
```
