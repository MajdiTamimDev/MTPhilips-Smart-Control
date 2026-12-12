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
  fun `battery TLV 0x0A parses defensively across LTV, TLV, and prefixed payloads`() {
    // LTV with leading status byte 0x00: [0x00, 0x04, 0x0A, case=80, left=45 charging, right=absent]
    val ltvPrefixed = byteArrayOf(0x00, 0x04, 0x0A, 0x50, (0x80 or 45).toByte(), 0xFF.toByte())
    val ltvFrame = RcspProtocol.buildFrame(0x80, 0x07, ltvPrefixed)
    val parsedLtv = RcspProtocol.inspectFrame(RcspProtocol.parseSingleFrame(ltvFrame)!!)
    assertTrue(parsedLtv.batteryParsed)
    assertEquals(80, parsedLtv.battery?.casePercent)
    assertFalse(parsedLtv.battery!!.caseCharging)
    assertEquals(45, parsedLtv.battery.leftPercent)
    assertTrue(parsedLtv.battery.leftCharging)
    assertNull(parsedLtv.battery.rightPercent)

    // Alternative TLV order: [0x0A, 0x03, case=60, left=70, right=75]
    val tlvPayload = byteArrayOf(0x0A, 0x03, 60, 70, 75)
    val tlvFrame = RcspProtocol.buildFrame(0x80, 0x03, tlvPayload)
    val parsedTlv = RcspProtocol.inspectFrame(RcspProtocol.parseSingleFrame(tlvFrame)!!)
    assertTrue(parsedTlv.batteryParsed)
    assertEquals(60, parsedTlv.battery?.casePercent)
    assertEquals(70, parsedTlv.battery?.leftPercent)
    assertEquals(75, parsedTlv.battery?.rightPercent)

    // Invalid TLV: battery byte 120 (>100) must be rejected
    val invalidPayload = byteArrayOf(0x04, 0x0A, 120.toByte(), 50, 50)
    val invalidFrame = RcspProtocol.buildFrame(0x80, 0x07, invalidPayload)
    val parsedInvalid = RcspProtocol.inspectFrame(RcspProtocol.parseSingleFrame(invalidFrame)!!)
    assertFalse(parsedInvalid.batteryParsed)
    assertNull(parsedInvalid.battery)
  }
}
