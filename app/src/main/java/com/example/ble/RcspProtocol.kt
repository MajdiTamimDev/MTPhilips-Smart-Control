package com.example.ble

import com.example.model.AncMode
import com.example.model.BatteryState
import java.util.UUID

/**
 * Verified Jieli (JL) RCSP protocol constants and defensive frame parser for Philips TAT3020.
 *
 * Frame layout:
 * [0..2] FE DC BA
 * [3]    flag (e.g. 0xC0 command, 0x80 response, 0x00 push)
 * [4]    opcode
 * [5..6] 2-byte big-endian payload length (N)
 * [7..7+N-1] payload (N bytes)
 * [7+N]  EF
 * Total frame length = 8 + N.
 */
object RcspProtocol {
  const val MANUFACTURER_ID = 0x05D6
  const val TARGET_NAME_KEYWORD = "TAT3020"
  const val DEFAULT_DEVICE_NAME = "Philips TAT3020"

  val SERVICE_GENERIC_ACCESS: UUID = UUID.fromString("00001800-0000-1000-8000-00805f9b34fb")
  val CHAR_DEVICE_NAME: UUID = UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb")

  val SERVICE_CONTROL: UUID = UUID.fromString("0000ae00-0000-1000-8000-00805f9b34fb")
  val CHAR_TX_WRITE: UUID = UUID.fromString("0000ae01-0000-1000-8000-00805f9b34fb")
  val CHAR_RX_NOTIFY: UUID = UUID.fromString("0000ae02-0000-1000-8000-00805f9b34fb")
  val DESC_CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

  // Verified commands from nRF Connect captures
  const val CMD_STATUS_QUERY_HEX = "FEDCBAC003000501FFFFFFFFEF"
  const val CMD_SYSTEM_INFO_HEX = "FEDCBAC007000501FFFFFFFFEF"
  const val CMD_ANC_ON_HEX = "FEDCBAC008000401010101EF"
  const val CMD_ANC_TRANSPARENCY_HEX = "FEDCBAC008000401010201EF"
  const val CMD_ANC_OFF_HEX = "FEDCBAC008000401010001EF"
  const val CMD_GAME_MODE_ON_HEX = "FEDCBAC008000402040101EF"
  const val CMD_GAME_MODE_OFF_HEX = "FEDCBAC008000402040001EF"
  const val CMD_RING_ON_HEX = "FEDCBAC0190003010101EF"
  const val CMD_RING_OFF_HEX = "FEDCBAC0190003020000EF"

  val CMD_STATUS_QUERY: ByteArray = hexToBytes(CMD_STATUS_QUERY_HEX)!!
  val CMD_SYSTEM_INFO: ByteArray = hexToBytes(CMD_SYSTEM_INFO_HEX)!!
  val CMD_ANC_ON: ByteArray = hexToBytes(CMD_ANC_ON_HEX)!!
  val CMD_ANC_TRANSPARENCY: ByteArray = hexToBytes(CMD_ANC_TRANSPARENCY_HEX)!!
  val CMD_ANC_OFF: ByteArray = hexToBytes(CMD_ANC_OFF_HEX)!!
  val CMD_GAME_MODE_ON: ByteArray = hexToBytes(CMD_GAME_MODE_ON_HEX)!!
  val CMD_GAME_MODE_OFF: ByteArray = hexToBytes(CMD_GAME_MODE_OFF_HEX)!!
  val CMD_RING_ON: ByteArray = hexToBytes(CMD_RING_ON_HEX)!!
  val CMD_RING_OFF: ByteArray = hexToBytes(CMD_RING_OFF_HEX)!!

  data class RcspFrame(
    val flag: Int,
    val opcode: Int,
    val payload: ByteArray,
    val rawBytes: ByteArray,
  )

  data class ParsedEffect(
    val battery: BatteryState? = null,
    val batteryParsed: Boolean = false,
    val ancResponseSeen: Boolean = false,
    val detectedAncMode: AncMode? = null,
  )

  fun buildFrame(flag: Int, opcode: Int, payload: ByteArray): ByteArray {
    val len = payload.size
    val out = ByteArray(8 + len)
    out[0] = 0xFE.toByte()
    out[1] = 0xDC.toByte()
    out[2] = 0xBA.toByte()
    out[3] = (flag and 0xFF).toByte()
    out[4] = (opcode and 0xFF).toByte()
    out[5] = ((len ushr 8) and 0xFF).toByte()
    out[6] = (len and 0xFF).toByte()
    System.arraycopy(payload, 0, out, 7, len)
    out[7 + len] = 0xEF.toByte()
    return out
  }

  fun parseSingleFrame(raw: ByteArray): RcspFrame? {
    if (raw.size < 8) return null
    if (raw[0] != 0xFE.toByte() || raw[1] != 0xDC.toByte() || raw[2] != 0xBA.toByte()) {
      return null
    }
    val len = ((raw[5].toInt() and 0xFF) shl 8) or (raw[6].toInt() and 0xFF)
    if (raw.size != 8 + len) return null
    if (raw[7 + len] != 0xEF.toByte()) return null
    val payload = raw.copyOfRange(7, 7 + len)
    return RcspFrame(
      flag = raw[3].toInt() and 0xFF,
      opcode = raw[4].toInt() and 0xFF,
      payload = payload,
      rawBytes = raw.copyOf(),
    )
  }

  /**
   * Defensively extracts only what can be verified without inventing protocol semantics.
   * Battery TLV (tag 0x0A: case, left, right) is marked unverified in spec and only applied
   * when strictly matching TLV bounds and valid percentages (0..100 or 0xFF absent).
   */
  fun inspectFrame(frame: RcspFrame): ParsedEffect {
    var ancSeen = false
    if (frame.opcode == 0x08 || frame.opcode == 0x09) {
      ancSeen = true
    }

    // Attempt defensive TLV scan for tag 0x0A inside status/info/notify payloads
    var parsedBattery: BatteryState? = null
    var batteryOk = false
    val p = frame.payload
    if (frame.opcode == 0x03 || frame.opcode == 0x07 || frame.opcode == 0x09 || frame.opcode == 0x02) {
      // Try scanning TLV starting at index 0 or 1 (some JL responses lead with status byte)
      for (startIdx in listOf(0, 1)) {
        if (parsedBattery != null) break
        var idx = startIdx
        while (idx + 2 <= p.size) {
          val tlvLen = p[idx].toInt() and 0xFF
          if (tlvLen < 2 || idx + 1 + tlvLen > p.size) {
            break
          }
          val tag = p[idx + 1].toInt() and 0xFF
          val valueLen = tlvLen - 1
          if (tag == 0x0A && valueLen >= 3) {
            val caseRaw = p[idx + 2].toInt() and 0xFF
            val leftRaw = p[idx + 3].toInt() and 0xFF
            val rightRaw = p[idx + 4].toInt() and 0xFF
            if (isValidBatteryByte(caseRaw) && isValidBatteryByte(leftRaw) && isValidBatteryByte(rightRaw)) {
              parsedBattery =
                BatteryState(
                  casePercent = decodeBatteryPercent(caseRaw),
                  leftPercent = decodeBatteryPercent(leftRaw),
                  rightPercent = decodeBatteryPercent(rightRaw),
                  caseCharging = isChargingByte(caseRaw),
                  leftCharging = isChargingByte(leftRaw),
                  rightCharging = isChargingByte(rightRaw),
                )
              batteryOk = true
              break
            }
          }
          idx += 1 + tlvLen
        }
      }
    }

    return ParsedEffect(
      battery = parsedBattery,
      batteryParsed = batteryOk,
      ancResponseSeen = ancSeen,
      detectedAncMode = null,
    )
  }

  private fun isValidBatteryByte(raw: Int): Boolean {
    if (raw == 0xFF) return true
    val level = raw and 0x7F
    return level in 0..100
  }

  private fun decodeBatteryPercent(raw: Int): Int? {
    if (raw == 0xFF) return null
    val level = raw and 0x7F
    return if (level in 0..100) level else null
  }

  private fun isChargingByte(raw: Int): Boolean {
    if (raw == 0xFF) return false
    return (raw and 0x80) != 0
  }

  fun hexToBytes(hex: String): ByteArray? {
    val clean = hex.replace(" ", "").replace(":", "").replace("-", "").trim()
    if (clean.isEmpty() || clean.length % 2 != 0) return null
    val result = ByteArray(clean.length / 2)
    for (i in result.indices) {
      val hi = clean[i * 2].digitToIntOrNull(16) ?: return null
      val lo = clean[i * 2 + 1].digitToIntOrNull(16) ?: return null
      result[i] = ((hi shl 4) or lo).toByte()
    }
    return result
  }

  fun bytesToHex(bytes: ByteArray, spaced: Boolean = true): String {
    if (bytes.isEmpty()) return ""
    val sb = StringBuilder(bytes.size * if (spaced) 3 else 2)
    for (i in bytes.indices) {
      if (spaced && i > 0) sb.append(' ')
      val v = bytes[i].toInt() and 0xFF
      sb.append(HEX_CHARS[v ushr 4])
      sb.append(HEX_CHARS[v and 0x0F])
    }
    return sb.toString()
  }

  private val HEX_CHARS = "0123456789ABCDEF".toCharArray()
}

/**
 * Reassembles fragmented BLE notifications into validated RCSP frames (FE DC BA ... EF).
 */
class RcspStreamReassembler {
  private val buffer = ArrayList<Byte>(256)

  @Synchronized
  fun appendAndExtract(chunk: ByteArray): List<RcspProtocol.RcspFrame> {
    for (b in chunk) {
      buffer.add(b)
    }
    if (buffer.size > 4096) {
      val drop = buffer.size - 1024
      repeat(drop) { buffer.removeAt(0) }
    }

    val frames = mutableListOf<RcspProtocol.RcspFrame>()
    while (true) {
      val headerIndex = findHeaderIndex()
      if (headerIndex < 0) {
        // Keep up to 2 trailing bytes in case FE or FE DC split across chunks
        val keep =
          when {
            buffer.size >= 2 &&
              buffer[buffer.size - 2] == 0xFE.toByte() &&
              buffer[buffer.size - 1] == 0xDC.toByte() -> 2
            buffer.isNotEmpty() && buffer[buffer.size - 1] == 0xFE.toByte() -> 1
            else -> 0
          }
        val toRemove = buffer.size - keep
        if (toRemove > 0) {
          buffer.subList(0, toRemove).clear()
        }
        break
      }

      if (headerIndex > 0) {
        buffer.subList(0, headerIndex).clear()
      }

      if (buffer.size < 8) {
        break
      }

      val payloadLen = ((buffer[5].toInt() and 0xFF) shl 8) or (buffer[6].toInt() and 0xFF)
      if (payloadLen > 1024) {
        // Implausible length; discard header to resynchronize
        buffer.subList(0, 3).clear()
        continue
      }

      val totalLen = 8 + payloadLen
      if (buffer.size < totalLen) {
        break
      }

      if (buffer[7 + payloadLen] == 0xEF.toByte()) {
        val frameBytes = ByteArray(totalLen) { idx -> buffer[idx] }
        buffer.subList(0, totalLen).clear()
        RcspProtocol.parseSingleFrame(frameBytes)?.let { frames.add(it) }
      } else {
        // Invalid terminator; discard 3-byte sync header and continue scanning
        buffer.subList(0, 3).clear()
      }
    }
    return frames
  }

  @Synchronized
  fun clear() {
    buffer.clear()
  }

  private fun findHeaderIndex(): Int {
    val limit = buffer.size - 3
    for (i in 0..limit) {
      if (
        buffer[i] == 0xFE.toByte() &&
          buffer[i + 1] == 0xDC.toByte() &&
          buffer[i + 2] == 0xBA.toByte()
      ) {
        return i
      }
    }
    return -1
  }
}
