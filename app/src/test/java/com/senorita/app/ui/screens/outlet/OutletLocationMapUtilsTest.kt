package com.senorita.app.ui.screens.outlet

import com.senorita.app.data.local.MockData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutletLocationMapUtilsTest {

    @Test
    fun `single outlet centers at origin`() {
        val single = MockData.outlets.take(1)
        val (nx, ny) = computeOutletNormalizedAnchor(single.first(), single)
        assertEquals(0f, nx, 1e-5f)
        assertEquals(0f, ny, 1e-5f)
    }

    @Test
    fun `northern and western outlets produce negative y and negative x anchors`() {
        val outlets = MockData.outlets
        val northWest = outlets.first { it.id == "out_3" } // Karawaci: lat -6.2233, lng 106.6089 (most north & west)
        val southEast = outlets.first { it.id == "out_2" } // BSD City: lat -6.3012, lng 106.6541 (most south & east)

        val (nwX, nwY) = computeOutletNormalizedAnchor(northWest, outlets)
        val (seX, seY) = computeOutletNormalizedAnchor(southEast, outlets)

        assertTrue("Westernmost outlet should have negative X", nwX < 0f)
        assertTrue("Northernmost outlet should have negative Y", nwY < 0f)
        assertTrue("Easternmost outlet should have positive X", seX > 0f)
        assertTrue("Southernmost outlet should have positive Y", seY > 0f)
    }
}
