package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeatPickTest {
    private fun d(id: String, lat: Double, lon: Double, first: Long, last: Long) =
        Detection(Source.BLE, id, null, -60, null, first, last, 1, 0, -60, lat, lon)

    @Test fun groupsNearbyByDeviceNewestFirst() {
        val rows = listOf(
            d("a", 10.0, 10.0, 100, 200),
            d("a", 10.0003, 10.0, 500, 600), // ~33 m away, same device
            d("b", 10.0001, 10.0, 300, 400),
            d("c", 10.01, 10.0, 700, 800), // ~1.1 km away
        )
        val pick = pickHeat(rows, 10.0, 10.0, 100.0)!!
        assertEquals(listOf("a", "b"), pick.rows.map { it.latest.id })
        assertEquals(2, pick.rows[0].encounters)
        assertEquals(100L, pick.rows[0].first)
        assertEquals(600L, pick.rows[0].last)
    }

    @Test fun nothingNearbyIsNull() {
        assertNull(pickHeat(listOf(d("c", 10.01, 10.0, 0, 1)), 10.0, 10.0, 100.0))
        assertNull(pickHeat(emptyList(), 10.0, 10.0, 100.0))
    }
}
