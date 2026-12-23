package com.maknoon.mizan.core.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Runs every migration on the framework's real SQLite, from schema 1 to the current schema.
 *
 * The test runs on SDK 26 and 36: Android 8 ships SQLite 3.22, where newer upsert syntax fails
 * to parse, and the same DDL has to work on the modern engine too.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 36])
class MizanDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MizanDatabase::class.java,
    )

    private val migrations = arrayOf(
        MizanDatabase.MIGRATION_1_2,
        MizanDatabase.MIGRATION_2_3,
        MizanDatabase.MIGRATION_3_4,
        MizanDatabase.MIGRATION_4_5,
        MizanDatabase.MIGRATION_5_6,
        MizanDatabase.MIGRATION_6_7,
        MizanDatabase.MIGRATION_7_8,
    )

    @Test
    fun `migrating from 1 to 8 keeps the stored rows and drops network_profiles`() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL(
                "INSERT INTO device_daily (epochDay, rxBytes, txBytes, partial, updatedAtMillis) " +
                    "VALUES (20766, 1000, 250, 0, 123)",
            )
            execSQL(
                "INSERT INTO device_state (id, epochDay, bootEpochMillis, lastRxBytes, lastTxBytes, " +
                    "todayRxBytes, todayTxBytes, updatedAtMillis, startedAtMillis, partial) " +
                    "VALUES (1, 20766, 500, 10, 20, 30, 40, 123, 99, 0)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(DB_NAME, 8, false, *migrations)

        assertThat(tableNames(db)).containsAtLeast(
            "device_daily",
            "device_state",
            "device_hourly",
            "app_daily",
            "budgets",
            "alert_events",
        )
        assertThat(tableNames(db)).doesNotContain("network_profiles")

        db.query("SELECT rxBytes, txBytes, partial FROM device_daily WHERE epochDay = 20766").use { cursor ->
            assertThat(cursor.moveToFirst()).isTrue()
            assertThat(cursor.getLong(0)).isEqualTo(1000L)
            assertThat(cursor.getLong(1)).isEqualTo(250L)
            assertThat(cursor.getInt(2)).isEqualTo(0)
        }
        // The new hourly table accepts writes and the unique alert index still rejects a duplicate.
        db.execSQL("INSERT INTO device_hourly (epochDay, hour, rxBytes, txBytes) VALUES (20766, 5, 1, 2)")
        db.execSQL("INSERT INTO alert_events (at, type, scope, targetId, period, periodStartEpochDay, measuredBytes, limitBytes, acknowledged) VALUES (1, 'BUDGET_80', 'DEVICE', 'device', 'DAILY', 20766, 80, 100, 0)")
        db.execSQL("INSERT OR IGNORE INTO alert_events (at, type, scope, targetId, period, periodStartEpochDay, measuredBytes, limitBytes, acknowledged) VALUES (2, 'BUDGET_80', 'DEVICE', 'device', 'DAILY', 20766, 80, 100, 0)")
        db.query("SELECT COUNT(*) FROM alert_events").use { cursor ->
            cursor.moveToFirst()
            assertThat(cursor.getInt(0)).isEqualTo(1)
        }
        db.close()
    }

    @Test
    fun `migrating from 7 to 8 drops the profile table and keeps budgets`() {
        helper.createDatabase(DB_NAME, 7).apply {
            execSQL(
                "INSERT INTO budgets (scope, targetId, period, limitBytes, enabled, createdAt) " +
                    "VALUES ('DEVICE', 'device', 'DAILY', 1000, 1, 5)",
            )
            execSQL(
                "INSERT INTO network_profiles (name, transport, systemMetered, metered, monthlyBudgetBytes, blockedPackages, createdAt) " +
                    "VALUES ('Home', 'WIFI', 0, 0, NULL, '', 1)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            DB_NAME,
            8,
            false,
            MizanDatabase.MIGRATION_7_8,
        )

        assertThat(tableNames(db)).doesNotContain("network_profiles")
        db.query("SELECT COUNT(*) FROM budgets").use { cursor ->
            cursor.moveToFirst()
            assertThat(cursor.getInt(0)).isEqualTo(1)
        }
        db.close()
    }

    private fun tableNames(db: SupportSQLiteDatabase): List<String> {
        val names = mutableListOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            while (cursor.moveToNext()) names.add(cursor.getString(0))
        }
        return names
    }

    private companion object {
        const val DB_NAME = "migration-test.db"
    }
}
