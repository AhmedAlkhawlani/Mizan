package com.maknoon.mizan.core.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.maknoon.mizan.core.domain.budget.BudgetPeriod
import com.maknoon.mizan.core.domain.budget.BudgetScope
import com.maknoon.mizan.core.domain.budget.DEVICE_TARGET_ID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Exercises the real Room queries against the framework SQLite on SDK 26 and 36. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 36])
class MizanDatabaseQueriesTest {

    private lateinit var db: MizanDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MizanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app usage queries hide framework uids and keep the heaviest first`() = runBlocking {
        val dao = db.appUsageDao()
        dao.upsertAll(
            listOf(
                AppDailyEntity(20_766, 1000, "com.android.shell", "Shell", 0, 900, 100, 1),
                AppDailyEntity(20_766, 10001, "com.android.chrome", "Chrome", 0, 300, 50, 1),
                AppDailyEntity(20_766, 10002, "com.google.android.youtube", "YouTube", 0, 500, 20, 1),
            ),
        )

        val totals = dao.observeTotals(20_766, 20_766).first()
        assertThat(totals.map { it.packageName })
            .containsExactly("com.google.android.youtube", "com.android.chrome")
            .inOrder()
        val byPackage = dao.totalsByPackage(20_766, 20_766).associate { it.packageName to it.bytes }
        assertThat(byPackage).doesNotContainKey("com.android.shell")
        assertThat(byPackage["com.android.chrome"]).isEqualTo(350L)
        assertThat(dao.topForDay(20_766)?.packageName).isEqualTo("com.google.android.youtube")
    }

    @Test
    fun `upsert replaces the day instead of adding to it`() = runBlocking {
        val dao = db.appUsageDao()
        val row = AppDailyEntity(20_766, 10001, "com.android.chrome", "Chrome", 0, 100, 10, 1)
        dao.upsertAll(listOf(row))
        dao.upsertAll(listOf(row.copy(rxBytes = 250, txBytes = 25, lastSyncedAt = 2)))

        val totals = dao.observeTotals(20_766, 20_766).first()
        assertThat(totals).hasSize(1)
        assertThat(totals.single().rxBytes).isEqualTo(250L)
        assertThat(totals.single().txBytes).isEqualTo(25L)
    }

    @Test
    fun `hourly buckets open once and accumulate`() = runBlocking {
        val dao = db.deviceUsageDao()
        dao.addHourly(20_766, 5, 100, 10)
        dao.addHourly(20_766, 5, 200, 20)
        dao.addHourly(20_766, 6, 50, 5)

        val hours = dao.observeHourly(20_766).first()
        assertThat(hours).hasSize(2)
        assertThat(hours[0].hour).isEqualTo(5)
        assertThat(hours[0].rxBytes).isEqualTo(300L)
        assertThat(hours[0].txBytes).isEqualTo(30L)
        assertThat(hours[1].hour).isEqualTo(6)
    }

    @Test
    fun `device budgets upsert by period and only enabled caps are listed`() = runBlocking {
        val dao = db.budgetDao()
        dao.upsert(BudgetEntity(scope = BudgetScope.DEVICE, targetId = DEVICE_TARGET_ID, period = BudgetPeriod.DAILY, limitBytes = 1000, enabled = true, createdAt = 1))
        val existing = dao.deviceBudget(BudgetPeriod.DAILY)!!
        dao.upsert(existing.copy(limitBytes = 2000, enabled = false))

        assertThat(dao.observeDevice().first()).hasSize(1)
        assertThat(dao.deviceBudget(BudgetPeriod.DAILY)?.limitBytes).isEqualTo(2000L)
        assertThat(dao.enabledBudgets()).isEmpty()
        assertThat(dao.deviceBudget(BudgetPeriod.MONTHLY)).isNull()
    }

    @Test
    fun `alert ledger ignores duplicate thresholds for the same period`() = runBlocking {
        val dao = db.alertEventDao()
        val event = AlertEventEntity(
            at = 1,
            type = "BUDGET_80",
            scope = BudgetScope.DEVICE,
            targetId = DEVICE_TARGET_ID,
            period = BudgetPeriod.DAILY,
            periodStartEpochDay = 20_766,
            measuredBytes = 800,
            limitBytes = 1000,
            acknowledged = false,
        )
        dao.insertAll(listOf(event))
        dao.insertAll(listOf(event.copy(at = 2)))
        assertThat(dao.budgetLedger()).hasSize(1)

        dao.acknowledge(BudgetScope.DEVICE, DEVICE_TARGET_ID, BudgetPeriod.DAILY, 20_766)
        val dbRow = db.query("SELECT acknowledged FROM alert_events", emptyArray()).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
        assertThat(dbRow).isEqualTo(1)
    }
}
