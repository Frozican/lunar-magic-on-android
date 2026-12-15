package de.frozican.smweditor

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Real tile rendering from the ROM: LC_LZ1/LZ2 GFX decompression, 3bpp/4bpp
 * tile decode, vanilla palette assembly (decoded from LoadPalette), Map16
 * definitions at $0D8000 (vanilla) and LM's extended-Map16 ladder, and
 * object -> Map16 expansion for the common object families.
 * Region differences: JP ROMs use LC_LZ1 (little-endian absolute repeat
 * offset) and shifted bank-$00 tables; US/LM ROMs use LC_LZ2 (big-endian).
 */
class Graphics(private val rom: SmwRom) {
    private val data = rom.original
    private val base = if (data.size % 0x8000 == 512) 512 else 0
    val isJp = data.size > 0x7FD9 && (data[base + 0x7FD9].toInt() and 0xFF) == 0
    private fun pc(snes: Int) = base + ((snes shr 16) and 0x7F) * 0x8000 + ((snes and 0xFFFF) - 0x8000)
    private fun u8(snes: Int): Int { val p = pc(snes); return if (p in data.indices) data[p].toInt() and 0xFF else 0 }
    private fun u16(snes: Int) = u8(snes) or (u8(snes + 1) shl 8)

    // ---- LC_LZ decompression ----
    fun decompress(startPc: Int, maxOut: Int = 0x8000): ByteArray {
        val out = mutableListOf<Byte>()
        var i = startPc
        while (i < data.size && out.size < maxOut) {
            val b = data[i].toInt() and 0xFF; i++
            if (b == 0xFF) break
            val cmd: Int; val len: Int
            if (b shr 5 == 7) {
                cmd = (b shr 2) and 7
                len = ((b and 3) shl 8) + (data[i].toInt() and 0xFF) + 1; i++
            } else { cmd = b shr 5; len = (b and 0x1F) + 1 }
            when (cmd) {
                0 -> { for (k in 0 until len) out.add(data[i + k]); i += len }
                1 -> { val v = data[i]; i++; repeat(len) { out.add(v) } }
                2 -> { val a = data[i]; val c = data[i + 1]; i += 2
                       for (k in 0 until len) out.add(if (k % 2 == 0) a else c) }
                3 -> { var v = data[i].toInt() and 0xFF; i++
                       repeat(len) { out.add(v.toByte()); v = (v + 1) and 0xFF } }
                else -> {
                    val off = if (isJp) (data[i].toInt() and 0xFF) or ((data[i + 1].toInt() and 0xFF) shl 8)
                              else ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
                    i += 2
                    for (k in 0 until len) {
                        var v = if (off + k < out.size) out[off + k].toInt() and 0xFF else 0
                        if (cmd == 5) v = Integer.reverse(v) ushr 24
                        if (cmd == 6) v = v xor 0xFF
                        out.add(v.toByte())
                    }
                }
            }
        }
        return out.toByteArray()
    }

    /** Simple valid LC_LZ2 compressor (direct-copy chunks) for ExGFX insertion. */
    fun compressLz2(raw: ByteArray): ByteArray {
        val out = mutableListOf<Byte>()
        var i = 0
        while (i < raw.size) {
            val chunk = minOf(0x3FF, raw.size - i)
            if (chunk <= 0x20) out.add((chunk - 1).toByte())
            else {
                val v = chunk - 1
                out.add((0xE0 or ((v shr 8) and 3)).toByte()); out.add((v and 0xFF).toByte())
            }
            for (k in 0 until chunk) out.add(raw[i + k])
            i += chunk
        }
        out.add(0xFF.toByte())
        return out.toByteArray()
    }

    private val gfxCache = mutableMapOf<Int, ByteArray>()
    fun gfxFile(n: Int): ByteArray = gfxCache.getOrPut(n) {
        val tablePc = base + if (isJp) 0x3933 else 0x3992
        if (n in 0..0x31 && tablePc + 0x64 + n < data.size) {
            val ptr = ((data[tablePc + 0x64 + n].toInt() and 0xFF) shl 16) or
                      ((data[tablePc + 0x32 + n].toInt() and 0xFF) shl 8) or
                      (data[tablePc + n].toInt() and 0xFF)
            val p = pc(ptr)
            if (p in data.indices) decompress(p) else ByteArray(0)
        } else if (n in 0x80..0xFF) {
            // LM ExGFX pointer table $0FF600
            val p = pc(0x0FF600 + (n - 0x80) * 3)
            if (p + 2 < data.size) {
                val ptr = (data[p].toInt() and 0xFF) or ((data[p + 1].toInt() and 0xFF) shl 8) or
                          ((data[p + 2].toInt() and 0xFF) shl 16)
                if (ptr != 0 && ptr != 0xFFFFFF) decompress(pc(ptr)) else ByteArray(0)
            } else ByteArray(0)
        } else ByteArray(0)
    }
    val is4bpp: Boolean get() = gfxFile(0).size >= 0x1000

    // GFX lists (US $00A8C3 sprite / $00A92B FG-BG; JP shifted by -$62)
    private fun gfxList(sprite: Boolean, set: Int): IntArray {
        val basePc = base + (if (sprite) 0x28C3 else 0x292B) - if (isJp) 0x62 else 0
        val o = basePc + (set and 0xF) * 4
        return IntArray(4) { if (o + it in data.indices) data[o + it].toInt() and 0xFF else 0 }
    }

    // ---- Palette assembly (from LoadPalette at $00ABED) ----
    fun palette(header: ByteArray, custom: IntArray? = null): IntArray {
        if (custom != null && custom.size >= 256) return custom.copyOf(256)
        val pal = IntArray(256) { Color.BLACK }
        fun col(snes: Int): Int {
            val v = u16(snes)
            val r = (v and 0x1F) shl 3; val g = ((v shr 5) and 0x1F) shl 3; val b = ((v shr 10) and 0x1F) shl 3
            return Color.rgb(r, g, b)
        }
        fun load(src: Int, destColor: Int, colors: Int, rows: Int) {
            for (r in 0 until rows) for (c in 0 until colors) {
                val idx = destColor + r * 16 + c
                if (idx in 0..255) pal[idx] = col(src + (r * colors + c) * 2)
            }
        }
        val bgPal = (header[0].toInt() shr 5) and 7
        val back = (header[1].toInt() shr 5) and 7
        val spPal = (header[3].toInt() shr 3) and 7
        val fgPal = header[3].toInt() and 7
        load(0x00B170, 8, 8, 2)                       // layer 3 / rows 0-1 colors 8-15
        load(0x00B250, 4 * 16 + 2, 6, 10)             // fixed rows 4-13 colors 2-7
        load(0x00B190 + fgPal * 0x18, 2 * 16 + 2, 6, 2)
        load(0x00B318 + spPal * 0x18, 14 * 16 + 2, 6, 2)
        load(0x00B0B0 + bgPal * 0x18, 2, 6, 2)
        load(0x00B674, 2 * 16 + 9, 7, 3)              // shared colors 9-15
        load(0x00B674, 9 * 16 + 9, 7, 3)
        pal[0] = col(0x00B0A0 + back * 2)
        return pal
    }

    /** LM custom palette for a level, if the ROM has one ($0EF600 table). */
    fun customPalette(level: Int): IntArray? {
        val p = pc(0x0EF600 + level * 3)
        if (p + 2 >= data.size) return null
        val ptr = (data[p].toInt() and 0xFF) or ((data[p + 1].toInt() and 0xFF) shl 8) or
                  ((data[p + 2].toInt() and 0xFF) shl 16)
        if (ptr == 0 || ptr == 0xFFFFFF) return null
        var q = pc(ptr)
        if (q + 8 + 0x202 > data.size) return null
        if (String(data, q, 4, Charsets.US_ASCII) == "STAR") q += 8
        val out = IntArray(256)
        for (i in 0..255) {
            val v = (data[q + 2 + i * 2].toInt() and 0xFF) or ((data[q + 3 + i * 2].toInt() and 0xFF) shl 8)
            out[i] = Color.rgb((v and 0x1F) shl 3, ((v shr 5) and 0x1F) shl 3, ((v shr 10) and 0x1F) shl 3)
        }
        return out
    }

    // ---- Map16 definitions ----
    /** 4 tilemap words (TL, BL, TR, BR) for a Map16 tile, or null. */
    fun map16Def(tile: Int, edits: Map<Int, IntArray>): IntArray? {
        edits[tile]?.let { return it }
        if (tile < 0x200) {
            val addr = 0x0D8000 + tile * 8
            return IntArray(4) { u16(addr + it * 2) }
        }
        // LM extended Map16 ladder at $06F540: slots per 0x1000 tiles
        val slotAddrs = intArrayOf(0x06F552, 0x06F55B, 0x06F566, 0x06F56F,
                                   0x06F593, 0x06F59C, 0x06F5A7, 0x06F5B0)
        val range = (tile - 0x200) / 0x1000
        if (range !in slotAddrs.indices) return null
        val slot = slotAddrs[range]
        if (u8(slot) != 0x69) return null
        val imm = u16(slot + 1)
        val bank = u8(slot + 4) // LDY #bank<<8 operand high byte
        if (bank == 0) return null
        val carry = if (range == 2 || range == 3 || range == 6 || range == 7) 1 else 0
        val addr16 = (imm + tile * 8 + carry) and 0xFFFF
        val addr = (bank shl 16) or addr16
        if (pc(addr) + 8 > data.size) return null
        return IntArray(4) { u16(addr + it * 2) }
    }
    fun actsLike(tile: Int): Int {
        val p = pc(0x118000 + tile * 2)
        return if (tile >= 0x200 && p + 1 < data.size)
            (data[p].toInt() and 0xFF) or ((data[p + 1].toInt() and 0xFF) shl 8) else tile
    }

    // ---- Tile rendering ----
    private val bitmapCache = mutableMapOf<Long, Bitmap>()
    fun clearCache() = bitmapCache.clear()

    private fun tile8Bitmap(fileData: ByteArray, tileInFile: Int, pal: IntArray, palRow: Int,
                            flipX: Boolean, flipY: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val bpp4 = fileData.size >= 0x1000
        val bytesPerTile = if (bpp4) 32 else 24
        val baseOff = tileInFile * bytesPerTile
        if (baseOff + bytesPerTile > fileData.size) return bmp
        for (y in 0..7) {
            val p0 = fileData[baseOff + y * 2].toInt() and 0xFF
            val p1 = fileData[baseOff + y * 2 + 1].toInt() and 0xFF
            val p2 = fileData[baseOff + 16 + y].toInt() and 0xFF
            val p3 = if (bpp4) fileData[baseOff + 24 + y].toInt() and 0xFF else 0
            for (x in 0..7) {
                val bit = 7 - x
                val v = ((p0 shr bit) and 1) or (((p1 shr bit) and 1) shl 1) or
                        (((p2 shr bit) and 1) shl 2) or (((p3 shr bit) and 1) shl 3)
                if (v != 0) bmp.setPixel(if (flipX) 7 - x else x, if (flipY) 7 - y else y,
                                         pal[(palRow * 16 + v) and 0xFF])
            }
        }
        return bmp
    }

    /** Render a Map16 tile (16x16 bitmap) for a level header. */
    fun map16Bitmap(tile: Int, header: ByteArray, edits: Map<Int, IntArray>,
                    customPal: IntArray? = null): Bitmap? {
        val def = map16Def(tile, edits) ?: return null
        val key = (tile.toLong() shl 32) or (header.contentHashCode().toLong() and 0xFFFFFFFFL) or
                  (edits.hashCode().toLong() shl 8)
        bitmapCache[key]?.let { return it }
        val fgSet = header[4].toInt() and 0xF
        val files = gfxList(false, fgSet) // FG1, FG2, BG1, FG3 -> pages 0,1,2,3
        val pal = palette(header, customPal)
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        for (j in 0..3) {
            val w = def[j]
            val tnum = w and 0x3FF
            val page = (tnum / 0x80).coerceAtMost(3)
            val sub = tile8Bitmap(gfxFile(files[page]), tnum % 0x80, pal,
                                  (w shr 10) and 7, w and 0x4000 != 0, w and 0x8000 != 0)
            canvas.drawBitmap(sub, (j / 2) * 8f, (j % 2) * 8f, null)
        }
        if (bitmapCache.size > 600) bitmapCache.clear()
        bitmapCache[key] = bmp
        return bmp
    }

    /** Sprite preview: first tile of SP1/SP2 area approximation (marker fallback in UI). */
    fun spriteBitmap(header: ByteArray): Bitmap? {
        val spSet = header[2].toInt() and 0xF
        val files = gfxList(true, spSet)
        val pal = palette(header)
        return tile8Bitmap(gfxFile(files[1]), 0, pal, 8, false, false)
    }

    // ---- Object -> Map16 expansion (common families) ----
    private fun rectTile(objId: Int): Int {
        // DATA_0DA8B4 (JP table shifted by -1), page 0 for index < 7 else page 1
        val addr = 0x0DA8B4 + (objId - 1) - if (isJp) 1 else 0
        val low = u8(addr)
        return low or if (objId - 1 >= 7) 0x100 else 0
    }
    /** Tiles an object stamps: list of (dx, dy, map16tile). */
    fun objectTiles(o: Obj): List<Triple<Int, Int, Int>> {
        val out = mutableListOf<Triple<Int, Int, Int>>()
        fun fill(tile: Int, w: Int, h: Int, dx0: Int = 0, dy0: Int = 0) {
            for (dy in 0 until h) for (dx in 0 until w) out.add(Triple(dx0 + dx, dy0 + dy, tile))
        }
        when (o.id) {
            0x00 -> { // extended: single tiles 0x10-0x1F etc.
                if (o.settings in 0x10..0x2F) out.add(Triple(0, 0, 0x100 + (o.settings - 0x10)))
            }
            0x22, 0x23 -> fill((if (o.id == 0x23) 0x100 else 0) + (o.extra and 0xFF), o.w, o.h)
            0x27, 0x29 -> fill(((o.extra shr 8) and 0xFF) * 0x100 + (o.extra and 0xFF), o.w, o.h)
            0x0F, 0x10 -> { // pipe: 2 wide, top + body
                val top = if (o.id == 0x0F) 0x137 else 0x13B
                out.add(Triple(0, 0, top)); out.add(Triple(1, 0, top + 1))
                for (dy in 1 until o.h) { out.add(Triple(0, dy, top + 2)); out.add(Triple(1, dy, top + 3)) }
            }
            0x11, 0x12 -> fill(0x13D, 1, o.h)
            0x13 -> { // ledge: top row + dirt below
                for (dx in 0 until o.w) { out.add(Triple(dx, 0, 0x100)); 
                    for (dy in 1 until o.h) out.add(Triple(dx, dy, 0x13F)) }
            }
            0x14, 0x21 -> { // ground: grass top row, dirt fill
                for (dx in 0 until o.w) { out.add(Triple(dx, 0, 0x101))
                    for (dy in 1 until o.h) out.add(Triple(dx, dy, 0x13F)) }
            }
            0x15 -> { // midway / goal
                val tile = if (o.settings == 0x91) 0x38 else 0x35
                for (dy in 0 until o.h) { out.add(Triple(0, dy, tile)); out.add(Triple(1, dy, tile + 1)) }
            }
            in 0x01..0x0E, in 0x16..0x21 -> fill(rectTile(o.id), o.w, o.h)
            else -> fill(0x130, o.w, o.h) // tileset-specific: cement placeholder tile
        }
        return out
    }
}
