package de.frozican.smweditor

/** Original SMW level-data editor core (clean-room, format documented publicly).
 *  Level object data: 5-byte header, then 3-byte objects
 *  [newScreen|objHigh2|y5][objLow4|x4][settings], 0xFF terminated.
 *  Extended object 0x00/0x01 = screen jump (y = target screen).
 *  Sprite data: 1 header byte, then 3-byte sprites, 0xFF terminated.
 *  Pointers: Layer1 table SNES $05E000 (3 bytes/level),
 *            sprite table SNES $05EC00 (2 bytes, bank $07),
 *            midway/entrance byte table $05F400.
 */
data class Obj(var x: Int, var y: Int, val id: Int, var settings: Int, var extra: Int = 0) {
    val w: Int get() = when (id) {
        0x00 -> 1
        0x0F -> 2                       // pipe
        0x11 -> 1                       // bullet shooter
        0x15 -> 2                       // midway / goal
        else -> (settings and 0x0F) + 1
    }
    val h: Int get() = when (id) {
        0x00 -> 1
        0x0F, 0x11 -> ((settings shr 4) and 0x0F) + 1
        0x15 -> if (settings == 0x91) 9 else 4
        else -> ((settings shr 4) and 0x0F) + 1
    }
    fun copy() = Obj(x, y, id, settings, extra)
}

data class Spr(var x: Int, var y: Int, val id: Int) { fun copy() = Spr(x, y, id) }

class LevelData(
    val level: Int,
    var header: ByteArray,          // 5 bytes
    var spriteHeader: Int,
    val objects: MutableList<Obj>,
    val sprites: MutableList<Spr>,
    val layer2: MutableList<Obj> = mutableListOf(),
    var layer2IsBg: Boolean = false,
    var secondary: ByteArray = ByteArray(4), // $05F000/$05F200/$05F400/$05F600 bytes
) {
    // Primary header fields: BBBLLLLL CCCOOOOO 3MMMSSSS TTPPPFFF IIVVZZZZ
    var bgPalette: Int get() = (header[0].toInt() shr 5) and 7
        set(v) { header[0] = ((v shl 5) or (header[0].toInt() and 0x1F)).toByte() }
    var backColor: Int get() = (header[1].toInt() shr 5) and 7
        set(v) { header[1] = ((v shl 5) or (header[1].toInt() and 0x1F)).toByte() }
    var levelMode: Int get() = header[1].toInt() and 0x1F
        set(v) { header[1] = ((header[1].toInt() and 0xE0) or (v and 0x1F)).toByte() }
    var music: Int get() = (header[2].toInt() shr 4) and 7
        set(v) { header[2] = ((header[2].toInt() and 0x8F) or ((v and 7) shl 4)).toByte() }
    var spriteGfx: Int get() = header[2].toInt() and 0xF
        set(v) { header[2] = ((header[2].toInt() and 0xF0) or (v and 0xF)).toByte() }
    var timer: Int get() = (header[3].toInt() shr 6) and 3
        set(v) { header[3] = ((header[3].toInt() and 0x3F) or ((v and 3) shl 6)).toByte() }
    var spritePalette: Int get() = (header[3].toInt() shr 3) and 7
        set(v) { header[3] = ((header[3].toInt() and 0xC7) or ((v and 7) shl 3)).toByte() }
    var fgPalette: Int get() = header[3].toInt() and 7
        set(v) { header[3] = ((header[3].toInt() and 0xF8) or (v and 7)).toByte() }
    var itemMemory: Int get() = (header[4].toInt() shr 6) and 3
        set(v) { header[4] = ((header[4].toInt() and 0x3F) or ((v and 3) shl 6)).toByte() }
    var vertScroll: Int get() = (header[4].toInt() shr 4) and 3
        set(v) { header[4] = ((header[4].toInt() and 0xCF) or ((v and 3) shl 4)).toByte() }
    var fgBgGfx: Int get() = header[4].toInt() and 0xF
        set(v) { header[4] = ((header[4].toInt() and 0xF0) or (v and 0xF)).toByte() }
    var spriteMemory: Int get() = spriteHeader and 0x1F
        set(v) { spriteHeader = (spriteHeader and 0xE0) or (v and 0x1F) }

    val screens: Int get() = maxOf((header[0].toInt() and 0x1F) + 1,
        (objects.maxOfOrNull { it.x } ?: 0) / 16 + 1,
        (sprites.maxOfOrNull { it.x } ?: 0) / 16 + 1).coerceAtMost(32)
    fun snapshot() = LevelData(level, header.copyOf(), spriteHeader,
        objects.map { it.copy() }.toMutableList(), sprites.map { it.copy() }.toMutableList(),
        layer2.map { it.copy() }.toMutableList(), layer2IsBg, secondary.copyOf())
    fun restoreFrom(o: LevelData) {
        header = o.header.copyOf(); spriteHeader = o.spriteHeader
        objects.clear(); objects.addAll(o.objects.map { it.copy() })
        sprites.clear(); sprites.addAll(o.sprites.map { it.copy() })
        layer2.clear(); layer2.addAll(o.layer2.map { it.copy() })
        layer2IsBg = o.layer2IsBg; secondary = o.secondary.copyOf()
    }
}

object ObjNames {
    val objects = mapOf(
        0x00 to "Extended", 0x01 to "Water", 0x05 to "Coin", 0x08 to "Note Block",
        0x09 to "Turn Block", 0x0A to "Coin Block", 0x0B to "Throw Block",
        0x0C to "Muncher", 0x0D to "Cement", 0x0F to "Pipe", 0x11 to "Bullet Shooter",
        0x13 to "Ledge", 0x14 to "Ground", 0x15 to "Midway/Goal", 0x21 to "Ground (grass)",
        0x3F to "Slope/Edge",
    )
    val sprites = mapOf(
        0x00 to "Koopa (no shell)", 0x04 to "Koopa", 0x05 to "Red Koopa",
        0x06 to "Blue Koopa", 0x07 to "Yellow Koopa", 0x09 to "Paratroopa",
        0x0F to "Goomba", 0x10 to "Winged Goomba", 0x13 to "Spiny",
        0x1A to "Piranha", 0x1B to "Football", 0x1C to "Bullet Bill",
        0x2D to "Yoshi", 0x74 to "Mushroom", 0x75 to "Flower", 0x76 to "Star",
        0x7B to "Goal Tape", 0x80 to "Key", 0x83 to "P-Switch", 0x9D to "Bubble",
        0xAB to "Rex", 0xB9 to "Info Box", 0xC7 to "Pokey",
    )
    fun obj(id: Int) = ObjectNames.name(id)
    fun spr(id: Int) = SpriteNames.name(id)
}

class SmwRom(val original: ByteArray) {
    val title: String = run {
        val off = if (original.size % 0x8000 == 512) 512 else 0
        String(original, off + 0x7FC0, 21, Charsets.US_ASCII).trim()
    }
    private val base: Int = if (original.size % 0x8000 == 512) 512 else 0
    val isSmw: Boolean get() = title.contains("MARIO") || original.size >= 0x80000

    private fun pc(snes: Int) = base + (snes shr 16) * 0x8000 + ((snes and 0xFFFF) - 0x8000)
    private fun snes(pcOff: Int): Int {
        val p = pcOff - base
        return ((p / 0x8000) shl 16) or (0x8000 or (p % 0x8000))
    }
    private fun u8(rom: ByteArray, i: Int) = rom[i].toInt() and 0xFF

    fun levelPointer(level: Int): Int {
        val o = pc(0x05E000) + level * 3
        return u8(original, o) or (u8(original, o + 1) shl 8) or (u8(original, o + 2) shl 16)
    }
    fun spritePointer(level: Int): Int {
        val o = pc(0x05EC00) + level * 2
        return 0x070000 or (u8(original, o) or (u8(original, o + 1) shl 8))
    }

    fun layer2Pointer(level: Int): Int {
        val o = pc(0x05E600) + level * 3
        return u8(original, o) or (u8(original, o + 1) shl 8) or (u8(original, o + 2) shl 16)
    }
    private fun loadObjectsAt(ptr: Int, hdrScreens: Int): MutableList<Obj> {
        val objs = mutableListOf<Obj>()
        var i = pc(ptr) + 5; var screen = 0
        if (i < base || i >= original.size) return objs
        while (i + 2 < original.size && objs.size <= 4000) {
            val b0 = u8(original, i); if (b0 == 0xFF) break
            val b1 = u8(original, i + 1); val b2 = u8(original, i + 2); i += 3
            val id = (((b0 shr 5) and 3) shl 4) or (b1 shr 4)
            var extra = 0
            if (id == 0x22 || id == 0x23) { extra = u8(original, i); i += 1 }
            if (id == 0x27 || id == 0x29) {
                val page = u8(original, i); extra = (page shl 8) or u8(original, i + 1); i += 2
                if (page and 0x80 != 0) i += 1
                if (page and 0xC0 == 0xC0) i += 1
            }
            val y = b0 and 0x1F
            if (id == 0x00 && b2 == 0x01) { screen = y; continue }
            if (b0 and 0x80 != 0) screen++
            if (screen >= hdrScreens) break
            objs.add(Obj(screen * 16 + (b1 and 0x0F), y, id, b2, extra))
        }
        return objs
    }
    /** Secondary entrances: 4 tables $05F800/$05FA00/$05FC00/$05FE00, 512 entries. */
    fun secondaryEntrance(id: Int): IntArray = intArrayOf(
        u8(original, pc(0x05F800) + id), u8(original, pc(0x05FA00) + id),
        u8(original, pc(0x05FC00) + id), u8(original, pc(0x05FE00) + id))
    /** Overworld initial level flags table $05DDA0 (vanilla). */
    fun overworldFlag(level: Int): Int {
        val o = pc(0x05DDA0) + level
        return if (o in original.indices) u8(original, o) else 0
    }

    /** Returns null if the level slot does not parse cleanly. */
    fun loadLevel(level: Int): LevelData? = try {
        val p = pc(levelPointer(level))
        if (p < base || p + 6 > original.size) null else {
            val header = original.copyOfRange(p, p + 5)
            val objs = mutableListOf<Obj>()
            val hdrScreens = (header[0].toInt() and 0x1F) + 1
            var i = p + 5; var screen = 0; var ok = true
            while (true) {
                if (i >= original.size || objs.size > 4000) { ok = false; break }
                val b0 = u8(original, i)
                if (b0 == 0xFF) break
                val b1 = u8(original, i + 1); val b2 = u8(original, i + 2); i += 3
                val id = (((b0 shr 5) and 3) shl 4) or (b1 shr 4)
                var extra = 0
                if (id == 0x22 || id == 0x23) { extra = u8(original, i); i += 1 }
                if (id == 0x27 || id == 0x29) {
                    val page = u8(original, i); val low = u8(original, i + 1); i += 2
                    extra = (page shl 8) or low
                    if (page and 0x80 != 0) i += 1
                    if (page and 0xC0 == 0xC0) i += 1
                }
                if (id == 0x00 && b2 == 0x02) i += 2 // LM secondary exit word
                val y = b0 and 0x1F
                if (id == 0x00 && b2 == 0x01) { screen = y; continue } // screen jump
                if (b0 and 0x80 != 0) screen++
                // Original ROMs store BG data right after Layer 1 objects;
                // objects past the header screen count are that BG data.
                if (screen >= hdrScreens) break
                objs.add(Obj(screen * 16 + (b1 and 0x0F), y, id, b2, extra))
            }
            if (!ok) null else {
                val sp = pc(spritePointer(level))
                if (sp < base || sp + 2 > original.size) null else {
                    val sprs = mutableListOf<Spr>()
                    var j = sp + 1; var sok = true
                    while (true) {
                        if (j >= original.size || sprs.size > 2000) { sok = false; break }
                        val b0 = u8(original, j)
                        if (b0 == 0xFF) break
                        val b1 = u8(original, j + 1); val sid = u8(original, j + 2); j += 3
                        val y = ((b0 shr 4) and 0x0F) or ((b0 and 1) shl 4)
                        val scr = (((b0 shr 1) and 1) shl 4) or (b1 and 0x0F)
                        sprs.add(Spr(scr * 16 + (b1 shr 4), y, sid))
                    }
                    if (!sok) null else {
                        val l2ptr = layer2Pointer(level)
                        val isBg = (l2ptr shr 16) == 0xFF
                        val l2 = if (isBg) mutableListOf() else loadObjectsAt(l2ptr, hdrScreens)
                        val sec = ByteArray(4) { k ->
                            val t = intArrayOf(0x05F000, 0x05F200, 0x05F400, 0x05F600)[k]
                            val o2 = pc(t) + level
                            if (o2 in original.indices) original[o2] else 0
                        }
                        LevelData(level, header, u8(original, sp), objs, sprs, l2, isBg, sec)
                    }
                }
            }
        }
    } catch (e: Exception) { null }

    fun validLevels(): List<Int> = (0..0x1FF).filter { loadLevel(it) != null }

    fun encodeObjects(lv: LevelData, objs: List<Obj> = lv.objects): ByteArray {
        val out = mutableListOf<Byte>()
        val hdr = lv.header.copyOf()
        hdr[0] = ((hdr[0].toInt() and 0xE0) or (lv.screens - 1)).toByte()
        hdr.forEach { out.add(it) }
        val sorted = objs.withIndex()
            .sortedWith(compareBy({ it.value.x / 16 }, { it.index })).map { it.value }
        var screen = 0; var first = true
        for (o in sorted) {
            val scr = (o.x / 16).coerceAtMost(31)
            var newScreen = false
            if (first && scr > 0) {
                // screen jump to scr
                out.add(scr.toByte()); out.add(0); out.add(1); screen = scr
            } else if (scr == screen + 1) {
                newScreen = true; screen = scr
            } else if (scr > screen + 1 || scr < screen) {
                out.add(scr.toByte()); out.add(0); out.add(1); screen = scr
            }
            first = false
            val b0 = (if (newScreen) 0x80 else 0) or ((o.id shr 4) shl 5) or (o.y and 0x1F)
            val b1 = ((o.id and 0x0F) shl 4) or (o.x and 0x0F)
            out.add(b0.toByte()); out.add(b1.toByte()); out.add(o.settings.toByte())
            if (o.id == 0x22 || o.id == 0x23) out.add((o.extra and 0xFF).toByte())
            if (o.id == 0x27 || o.id == 0x29) {
                out.add(((o.extra shr 8) and 0x3F).toByte()); out.add((o.extra and 0xFF).toByte())
            }
        }
        out.add(0xFF.toByte())
        return out.toByteArray()
    }

    fun encodeSprites(lv: LevelData): ByteArray {
        val out = mutableListOf<Byte>()
        out.add(lv.spriteHeader.toByte())
        for (s in lv.sprites.sortedBy { it.x }) {
            val scr = (s.x / 16).coerceAtMost(31)
            val b0 = ((s.y and 0x0F) shl 4) or (((scr shr 4) and 1) shl 1) or ((s.y shr 4) and 1)
            val b1 = ((s.x and 0x0F) shl 4) or (scr and 0x0F)
            out.add(b0.toByte()); out.add(b1.toByte()); out.add(s.id.toByte())
        }
        out.add(0xFF.toByte())
        return out.toByteArray()
    }

    /** Find a run of 0xFF free space. Prefers later banks (level data area). */
    private fun findFree(rom: ByteArray, size: Int, used: MutableList<IntRange>): Int {
        var best = -1
        var i = base + 0x10000
        while (i + size <= rom.size) {
            if (rom[i] != 0xFF.toByte()) { i++; continue }
            var j = i
            while (j < rom.size && rom[j] == 0xFF.toByte()) j++
            if (j - i >= size && used.none { i <= it.last && j - 1 >= it.first }) {
                best = i
                if (i >= base + 0x30000) return i   // good enough, bank 6+
            }
            i = j
        }
        return best
    }

    /** Build patched ROM with all edited levels written to free space. */
    fun buildPatched(edited: Collection<LevelData>,
                     map16Edits: Map<Int, IntArray> = emptyMap(),
                     secondaryEdits: Map<Int, IntArray> = emptyMap(),
                     owFlagEdits: Map<Int, Int> = emptyMap(),
                     exgfx: Map<Int, ByteArray> = emptyMap(),
                     paletteEdits: Map<Int, Int> = emptyMap()): ByteArray {
        val rom = original.copyOf()
        val used = mutableListOf<IntRange>()
        for (lv in edited) {
            val objData = encodeObjects(lv)
            val at = findFree(rom, objData.size, used)
            require(at >= 0) { "No free space for level %03X objects".format(lv.level) }
            objData.copyInto(rom, at); used.add(at until at + objData.size)
            val ptr = snes(at); val o = pc(0x05E000) + lv.level * 3
            rom[o] = (ptr and 0xFF).toByte(); rom[o + 1] = ((ptr shr 8) and 0xFF).toByte()
            rom[o + 2] = ((ptr shr 16) and 0xFF).toByte()

            val sprData = encodeSprites(lv)
            // sprite pointer is 16-bit in bank $07 -> data must live in bank 7
            val bank7Start = base + 7 * 0x8000; val bank7End = bank7Start + 0x8000
            var sat = -1; var i = bank7Start
            while (i + sprData.size <= bank7End) {
                if (rom[i] != 0xFF.toByte()) { i++; continue }
                var j = i; while (j < bank7End && rom[j] == 0xFF.toByte()) j++
                if (j - i >= sprData.size && used.none { i <= it.last && j - 1 >= it.first }) { sat = i; break }
                i = j
            }
            require(sat >= 0) { "No free space in bank 7 for level %03X sprites".format(lv.level) }
            sprData.copyInto(rom, sat); used.add(sat until sat + sprData.size)
            val sptr = snes(sat) and 0xFFFF; val so = pc(0x05EC00) + lv.level * 2
            rom[so] = (sptr and 0xFF).toByte(); rom[so + 1] = ((sptr shr 8) and 0xFF).toByte()
            // secondary header bytes
            val secTables = intArrayOf(0x05F000, 0x05F200, 0x05F400, 0x05F600)
            for (k in 0..3) {
                val o3 = pc(secTables[k]) + lv.level
                if (o3 in rom.indices) rom[o3] = lv.secondary[k]
            }
            // layer 2 objects (only when not a BG tilemap)
            if (!lv.layer2IsBg && lv.layer2.isNotEmpty()) {
                val l2Data = encodeObjects(lv, lv.layer2)
                val at2 = findFree(rom, l2Data.size, used)
                require(at2 >= 0) { "No free space for level %03X layer 2".format(lv.level) }
                l2Data.copyInto(rom, at2); used.add(at2 until at2 + l2Data.size)
                val ptr2 = snes(at2); val o4 = pc(0x05E600) + lv.level * 3
                rom[o4] = (ptr2 and 0xFF).toByte(); rom[o4 + 1] = ((ptr2 shr 8) and 0xFF).toByte()
                rom[o4 + 2] = ((ptr2 shr 16) and 0xFF).toByte()
            }
        }
        // Map16 definition edits (vanilla tiles written back in place)
        for ((tile, def) in map16Edits) {
            if (tile < 0x200) {
                val o5 = pc(0x0D8000 + tile * 8)
                for (j in 0..3) {
                    rom[o5 + j * 2] = (def[j] and 0xFF).toByte()
                    rom[o5 + j * 2 + 1] = ((def[j] shr 8) and 0xFF).toByte()
                }
            }
        }
        // secondary entrance edits
        val seTables = intArrayOf(0x05F800, 0x05FA00, 0x05FC00, 0x05FE00)
        for ((id, bytes) in secondaryEdits) for (k in 0..3) {
            val o6 = pc(seTables[k]) + id
            if (o6 in rom.indices) rom[o6] = bytes[k].toByte()
        }
        for ((level, flag) in owFlagEdits) {
            val o7 = pc(0x05DDA0) + level
            if (o7 in rom.indices) rom[o7] = flag.toByte()
        }
        // vanilla palette color edits: key = SNES address, value = BGR555
        for ((addr, v) in paletteEdits) {
            val o8 = pc(addr)
            if (o8 + 1 in rom.indices) {
                rom[o8] = (v and 0xFF).toByte(); rom[o8 + 1] = ((v shr 8) and 0xFF).toByte()
            }
        }
        // ExGFX insertion (LM pointer table $0FF600, files 0x80-0xFF):
        // data is LC_LZ2-compressed by caller, written to free space.
        for ((file, comp) in exgfx) {
            if (file !in 0x80..0xFF) continue
            val at3 = findFree(rom, comp.size, used)
            require(at3 >= 0) { "No free space for ExGFX %02X (expand ROM first)".format(file) }
            comp.copyInto(rom, at3); used.add(at3 until at3 + comp.size)
            val ptr3 = snes(at3); val o9 = pc(0x0FF600 + (file - 0x80) * 3)
            if (o9 + 2 in rom.indices) {
                rom[o9] = (ptr3 and 0xFF).toByte(); rom[o9 + 1] = ((ptr3 shr 8) and 0xFF).toByte()
                rom[o9 + 2] = ((ptr3 shr 16) and 0xFF).toByte()
            }
        }
        // checksum (LoROM header at $7FDC, +512 if copier header)
        val h = base + 0x7FDC
        rom[h] = 0; rom[h + 1] = 0; rom[h + 2] = 0xFF.toByte(); rom[h + 3] = 0xFF.toByte()
        var cs = 0; for (b in rom) cs += b.toInt() and 0xFF
        cs = cs and 0xFFFF
        rom[h + 2] = (cs and 0xFF).toByte(); rom[h + 3] = ((cs shr 8) and 0xFF).toByte()
        rom[h] = ((cs xor 0xFFFF) and 0xFF).toByte(); rom[h + 1] = (((cs xor 0xFFFF) shr 8) and 0xFF).toByte()
        return rom
    }

    fun makeIps(patched: ByteArray): ByteArray {
        val out = mutableListOf<Byte>()
        "PATCH".forEach { out.add(it.code.toByte()) }
        var i = 0
        val n = minOf(original.size, patched.size)
        while (i < n) {
            if (original[i] == patched[i]) { i++; continue }
            var j = i
            while (j < n && original[j] != patched[j] && j - i < 0xFFFF) j++
            val len = j - i
            out.add((i shr 16).toByte()); out.add((i shr 8).toByte()); out.add(i.toByte())
            out.add((len shr 8).toByte()); out.add(len.toByte())
            for (k in i until j) out.add(patched[k])
            i = j
        }
        "EOF".forEach { out.add(it.code.toByte()) }
        return out.toByteArray()
    }

    /** BPS patch (source = original, target = patched), delta encoding. */
    fun makeBps(patched: ByteArray): ByteArray {
        val out = mutableListOf<Byte>()
        fun varint(vIn: Long) {
            var v = vIn
            while (true) {
                val x = (v and 0x7F).toInt(); v = v shr 7
                if (v == 0L) { out.add((x or 0x80).toByte()); break }
                out.add(x.toByte()); v--
            }
        }
        fun crc(data: ByteArray): Int {
            var c = -1
            for (b in data) {
                c = c xor (b.toInt() and 0xFF)
                repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
            }
            return c xor -1
        }
        "BPS1".forEach { out.add(it.code.toByte()) }
        varint(original.size.toLong()); varint(patched.size.toLong()); varint(0)
        var i = 0
        while (i < patched.size) {
            if (i < original.size && original[i] == patched[i]) {
                var j = i
                while (j < patched.size && j < original.size && original[j] == patched[j]) j++
                val len = j - i
                varint(((len - 1).toLong() shl 2) or 0) // SourceRead
                i = j
            } else {
                var j = i
                while (j < patched.size && !(j < original.size && original[j] == patched[j] &&
                        j + 1 < patched.size && j + 1 < original.size && original[j + 1] == patched[j + 1])) j++
                val len = j - i
                varint(((len - 1).toLong() shl 2) or 1) // TargetRead
                for (k in i until j) out.add(patched[k])
                i = j
            }
        }
        for (c in intArrayOf(crc(original), crc(patched))) {
            out.add((c and 0xFF).toByte()); out.add(((c shr 8) and 0xFF).toByte())
            out.add(((c shr 16) and 0xFF).toByte()); out.add(((c shr 24) and 0xFF).toByte())
        }
        val body = out.toByteArray()
        val pcrc = crc(body)
        return body + byteArrayOf((pcrc and 0xFF).toByte(), ((pcrc shr 8) and 0xFF).toByte(),
            ((pcrc shr 16) and 0xFF).toByte(), ((pcrc shr 24) and 0xFF).toByte())
    }
}

val LEVEL_NAMES = mapOf(
    0x106 to "Yoshi's Island 1", 0x105 to "Yoshi's Island 2",
    0x103 to "Yoshi's Island 3", 0x102 to "Yoshi's Island 4",
    0x101 to "Yoshi's House", 0x104 to "Yellow Switch Palace",
    0x015 to "Donut Plains 1", 0x009 to "Donut Plains 2",
    0x005 to "Donut Plains 3", 0x006 to "Donut Plains 4",
    0x007 to "Donut Secret 1", 0x008 to "Donut Secret 2",
    0x00A to "Vanilla Dome 1", 0x00B to "Vanilla Dome 2",
    0x00C to "Vanilla Dome 3", 0x00D to "Vanilla Dome 4",
    0x011 to "Cheese Bridge", 0x00F to "Cookie Mountain",
    0x022 to "Butter Bridge 1", 0x021 to "Butter Bridge 2",
    0x01D to "Forest of Illusion 1", 0x01E to "Forest of Illusion 2",
    0x01F to "Forest of Illusion 3", 0x020 to "Forest of Illusion 4",
    0x11B to "Star World 1", 0x11C to "Star World 2", 0x11D to "Star World 3",
    0x11E to "Star World 4", 0x11F to "Star World 5",
    0x125 to "Special 1 (Gnarly)", 0x126 to "Special 2 (Tubular)",
)
fun levelLabel(level: Int) = "%03X".format(level) + (LEVEL_NAMES[level]?.let { " – $it" } ?: "")
