package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class JaxCallsTest {
    private fun row(n: Int, time: String, addr: String, desc: String) = """
        <tr class='closedCall'>
            <td><span id="CPH_lstCallsForSvc_lblIncidentNbr_$n">20260072442$n</span></td>
            <td><time datetime='$time' />x</time></td>
            <td><a id="CPH_lstCallsForSvc_lnkAddress_$n" title="View" href="https://maps.google.com/?q=x" target="_blank" style="text-decoration:underline;">$addr</a></td>
            <td><span id="CPH_lstCallsForSvc_lblSignal_$n">4 25</span></td>
            <td><span id="CPH_lstCallsForSvc_lblDescription_$n">$desc </span></td>
            <td><span id="CPH_lstCallsForSvc_lblComments_$n"></span></td>
        </tr>"""

    @Test
    fun `reads recent rows and skips old ones`() {
        val html = "<table>" + row(1, "2026-12-06 13:09", "I295 S OFF RP / COLLINS RD", "CRASH W/FIRE") +
            row(2, "2026-12-06 13:30", "1000 BLOCK OF A &amp; B ST", "DISPUTE") +
            row(3, "2026-12-06 08:00", "OLD RD", "THEFT") + "</table>"
        val now = ZonedDateTime.of(2026, 12, 6, 14, 20, 0, 0, ZoneId.of("America/New_York"))
        val a = PoliceData.jaxCalls(html, now)
        assertEquals(2, a.length())
        assertEquals("I295 S OFF RP / COLLINS RD", a.getJSONObject(0).getString("block"))
        assertEquals("CRASH W/FIRE", a.getJSONObject(0).getString("type"))
        assertEquals("13:09", a.getJSONObject(0).getString("time"))
        assertEquals("1000 BLOCK OF A & B ST", a.getJSONObject(1).getString("block"))
    }
}
