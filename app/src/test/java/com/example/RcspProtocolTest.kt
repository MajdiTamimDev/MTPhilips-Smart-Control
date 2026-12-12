package com.example

import com.example.ble.RcspProtocol
import com.example.ble.RcspStreamReassembler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
      )

    for (cmd in commands) {
      val parsed = RcspProtocol.parseSingleFrame(cmd)
      assertNotNull("Failed to parse verified command", parsed)
      assertEquals(0xC0, parsed!!.flag)
    }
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
  fun `battery TLV 0x0A parses defensively and rejects out-of-range bytes`() {
    // Valid TLV: len=0x04, tag=0x0A, case=0x50 (80%), left=0x80|45 (45% charging), right=0xFF (absent)
    val validPayload = byteArrayOf(0x04, 0x0A, 0x50, (0x80 or 45).toByte(), 0xFF.toByte())
    val validFrame = RcspProtocol.buildFrame(0x80, 0x07, validPayload)
    val parsed = RcspProtocol.inspectFrame(RcspProtocol.parseSingleFrame(validFrame)!!)
    assertTrue(parsed.batteryParsed)
    assertEquals(80, parsed.battery?.casePercent)
    assertFalse(parsed.battery!!.caseCharging)
    assertEquals(45, parsed.battery.leftPercent)
    assertTrue(parsed.battery.leftCharging)
    assertNull(parsed.battery.rightPercent)

    // Invalid TLV: battery byte 120 (>100) must be rejected
    val invalidPayload = byteArrayOf(0x04, 0x0A, 120.toByte(), 50, 50)
    val invalidFrame = RcspProtocol.buildFrame(0x80, 0x07, invalidPayload)
    val parsedInvalid = RcspProtocol.inspectFrame(RcspProtocol.parseSingleFrame(invalidFrame)!!)
    assertFalse(parsedInvalid.batteryParsed)
    assertNull(parsedInvalid.battery)
  }
}
