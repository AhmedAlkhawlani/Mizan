package com.maknoon.mizan.core.platform.usage

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31])
class AndroidInstalledAppsSourceTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    private fun install(name: String, uid: Int, vararg permissions: String) {
        val info = PackageInfo().apply {
            packageName = name
            applicationInfo = ApplicationInfo().apply {
                packageName = name
                this.uid = uid
                nonLocalizedLabel = name
            }
            requestedPermissions = permissions
        }
        Shadows.shadowOf(context.packageManager).installPackage(info)
    }

    @Test
    fun `only apps above the framework uid range with INTERNET are listed`() {
        install("com.android.shell", 1000, android.Manifest.permission.INTERNET)
        install("com.android.chrome", 10001, android.Manifest.permission.INTERNET)
        install("com.example.offline", 10002)
        install("com.example.other", 10003, "android.permission.CAMERA")

        val apps = AndroidInstalledAppsSource(context).appsWithInternetAccess()

        assertThat(apps.map { it.packageName }).containsExactly("com.android.chrome")
        assertThat(apps.single().uid).isEqualTo(10001)
    }

    @Test
    fun `system surfaces cover the launcher, the keyboard and SystemUI`() {
        Shadows.shadowOf(context.packageManager).addResolveInfoForIntent(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            ResolveInfo().apply {
                activityInfo = ActivityInfo().apply { packageName = "com.example.launcher" }
            },
        )
        val imm = context.getSystemService(InputMethodManager::class.java)
        Shadows.shadowOf(imm).setEnabledInputMethodInfoList(
            listOf(
                InputMethodInfo(
                    "com.example.keyboard",
                    "com.example.keyboard.Service",
                    "Keyboard",
                    "",
                ),
            ),
        )

        val surfaces = AndroidInstalledAppsSource(context).systemSurfaces()

        assertThat(surfaces).containsAtLeast(
            "com.android.systemui",
            "com.example.launcher",
            "com.example.keyboard",
        )
    }
}
