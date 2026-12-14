package com.example

import com.example.ble.RcspProtocol
import com.example.ble.RcspStreamReassembler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RcspProtocolTest {

  @Test
  fun `verified commands match expected frame length and header-trailer`() {
    val commands =
      listOf(
        RcspProtocol.CMD_STATUS_QUERY,
        RcspProtocol.CMD_SYSTEM_INFO,
        RcspProtocol.CMD_ANC_ON,
        RcspProtocol.CMD_ANC_TRANSPARENCY,
        RcspProtocol.CMD_ANC_OFF,
        RcspProtocol.CMD_GAME_MODE_ON,
        RcspProtocol.CMD_GAME_MODE_OFF,
        RcspProtocol.CMD_RING_ON,
        RcspProtocol.CMD_RING_OFF,
        RcspProtocol.DEFAULT_LEFT_TOUCH_ON,
        RcspProtocol.DEFAULT_LEFT_TOUCH_OFF,
        RcspProtocol.DEFAULT_RIGHT_TOUCH_ON,
        RcspProtocol.DEFAULT_RIGHT_TOUCH_OFF,
      )

    for (cmd in commands) {
      val parsed = RcspProtocol.parseSingleFrame(cmd)
      assertNotNull("Failed to parse RCSP command", parsed)
      assertEquals(0xC0, parsed!!.flag)
    }
    assertEquals("00001101-0000-1000-8000-00805f9b34fb", RcspProtocol.SPP_UUID.toString().lowercase())
  }

  @Test
  fun `stream reassembler handles fragmented chunks and noise`() {
    val reassembler = RcspStreamReassembler()
    val sampleHex = "0011FEDCBA8009000502FF020F00EF"
    val full = RcspProtocol.hexToBytes(sampleHex)!!
    val part1 = full.copyOfRange(0, 7)
    val part2 = full.copyOfRange(7, full.size)

    assertTrue(reassembler.appendAndExtract(part1).isEmpty())
    val frames = reassembler.appendAndExtract(part2)
    assertEquals(1, frames.size)
    assertEquals(0x80, frames[0].flag)
    assertEquals(0x09, frames[0].opcode)
    assertArrayEquals(RcspProtocol.hexToBytes("02FF020F00"), frames[0].payload)
  }

  @Test
  fun `inspectFrame marks ANC status opcode 0x09 frames`() {
    val ancHex = "FEDCBA8009000502FF020F00EF"
    val parsed = RcspProtocol.parseSingleFrame(RcspProtocol.hexToBytes(ancHex)!!)
    assertNotNull(parsed)
    val inspection = RcspProtocol.inspectFrame(parsed!!)
    assertTrue(inspection.ancResponseSeen)
  }

  @Test
  fun `normalizeHexString strips prefixes punctuation uppercases pairs and rejects invalid input`() {
    assertEquals(
      "FE DC BA C0 08 00 04 01 03 01 01 EF",
      RcspProtocol.normalizeHexString("0xfe, dc:ba-c0_08 00 04 01 03 01 01 0Xef"),
    )
    assertNotNull(RcspProtocol.hexToBytes("0xFE:0xDC,0xBA-0xEF"))
    assertNull(RcspProtocol.normalizeHexString(""))
    assertNull(RcspProtocol.normalizeHexString("   "))
    assertNull(RcspProtocol.normalizeHexString("FED"))
    assertNull(RcspProtocol.normalizeHexString("FE G1 BA"))
    assertNull(RcspProtocol.hexToBytes("FE DC B"))
  }
}
