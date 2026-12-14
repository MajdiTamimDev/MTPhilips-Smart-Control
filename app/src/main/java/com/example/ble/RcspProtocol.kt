package com.example.ble

import com.example.model.AncMode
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

  val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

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

  // Pre-configured default Jieli RCSP 0x08 touch-key control frames (user-overridable in Advanced RCSP Console).
  const val DEFAULT_LEFT_TOUCH_ON_HEX = "FEDCBAC008000401030101EF"
  const val DEFAULT_LEFT_TOUCH_OFF_HEX = "FEDCBAC008000401030001EF"
  const val DEFAULT_RIGHT_TOUCH_ON_HEX = "FEDCBAC008000401040101EF"
  const val DEFAULT_RIGHT_TOUCH_OFF_HEX = "FEDCBAC008000401040001EF"

  val CMD_STATUS_QUERY: ByteArray = hexToBytes(CMD_STATUS_QUERY_HEX)!!
  val CMD_SYSTEM_INFO: ByteArray = hexToBytes(CMD_SYSTEM_INFO_HEX)!!
  val CMD_ANC_ON: ByteArray = hexToBytes(CMD_ANC_ON_HEX)!!
  val CMD_ANC_TRANSPARENCY: ByteArray = hexToBytes(CMD_ANC_TRANSPARENCY_HEX)!!
  val CMD_ANC_OFF: ByteArray = hexToBytes(CMD_ANC_OFF_HEX)!!
  val CMD_GAME_MODE_ON: ByteArray = hexToBytes(CMD_GAME_MODE_ON_HEX)!!
  val CMD_GAME_MODE_OFF: ByteArray = hexToBytes(CMD_GAME_MODE_OFF_HEX)!!
  val CMD_RING_ON: ByteArray = hexToBytes(CMD_RING_ON_HEX)!!
  val CMD_RING_OFF: ByteArray = hexToBytes(CMD_RING_OFF_HEX)!!
  val DEFAULT_LEFT_TOUCH_ON: ByteArray = hexToBytes(DEFAULT_LEFT_TOUCH_ON_HEX)!!
  val DEFAULT_LEFT_TOUCH_OFF: ByteArray = hexToBytes(DEFAULT_LEFT_TOUCH_OFF_HEX)!!
  val DEFAULT_RIGHT_TOUCH_ON: ByteArray = hexToBytes(DEFAULT_RIGHT_TOUCH_ON_HEX)!!
  val DEFAULT_RIGHT_TOUCH_OFF: ByteArray = hexToBytes(DEFAULT_RIGHT_TOUCH_OFF_HEX)!!

  data class RcspFrame(
    val flag: Int,
    val opcode: Int,
    val payload: ByteArray,
    val rawBytes: ByteArray,
  )

  data class ParsedEffect(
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

  fun inspectFrame(frame: RcspFrame): ParsedEffect {
    val ancSeen = frame.opcode == 0x08 || frame.opcode == 0x09
    return ParsedEffect(
      ancResponseSeen = ancSeen,
      detectedAncMode = null,
    )
  }

  /**
   * Normalizes a user-provided hex string by stripping whitespace, 0x/0X prefixes, and common
   * separators (colons, dashes, commas, underscores, slashes, brackets), then uppercasing and
   * formatting as space-separated hex byte pairs ("FE DC BA ...").
   * Returns null if empty or invalid (non-hex characters or odd nibble count).
   */
  fun normalizeHexString(raw: String): String? {
    val clean =
      raw
        .replace(Regex("(?i)0x"), "")
        .replace(Regex("[\\s,:;._\\-/|\\\\\\[\\]()]+"), "")
        .trim()
        .uppercase(java.util.Locale.US)
    if (clean.isEmpty() || clean.length % 2 != 0) return null
    for (ch in clean) {
      if (ch !in '0'..'9' && ch !in 'A'..'F') return null
    }
    return buildString(clean.length + clean.length / 2) {
      for (i in clean.indices step 2) {
        if (i > 0) append(' ')
        append(clean[i])
        append(clean[i + 1])
      }
    }
  }

  fun hexToBytes(hex: String): ByteArray? {
    val normalized = normalizeHexString(hex) ?: return null
    val clean = normalized.replace(" ", "")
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
