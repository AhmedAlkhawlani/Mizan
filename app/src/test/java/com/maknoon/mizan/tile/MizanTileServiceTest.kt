package com.maknoon.mizan.tile

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [31])
class MizanTileServiceTest {

    @Test
    fun `listening and clicking the tile do not crash`() {
        val controller = Robolectric.buildService(MizanTileService::class.java).create()
        val service = controller.get()
        service.onStartListening()
        service.onClick()
        service.onStopListening()
        assertThat(service.qsTile).isNotNull()
    }
}
