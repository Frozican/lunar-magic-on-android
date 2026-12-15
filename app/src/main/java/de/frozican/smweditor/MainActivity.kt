package de.frozican.smweditor

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import java.io.File

class MainActivity : Activity() {
    private var rom: SmwRom? = null
    private var romName = ""
    private val edited = mutableMapOf<Int, LevelData>()
    private var current: LevelData? = null
    private val undoStack = ArrayDeque<LevelData>()
    private val redoStack = ArrayDeque<LevelData>()
    private var langDe = true
    private var graphics: Graphics? = null
    private val map16Edits = mutableMapOf<Int, IntArray>()
    private val secondaryEdits = mutableMapOf<Int, IntArray>()
    private val owFlagEdits = mutableMapOf<Int, Int>()
    private val exgfxData = mutableMapOf<Int, ByteArray>()
    private val paletteEdits = mutableMapOf<Int, Int>()

    private lateinit var editor: EditorView
    private lateinit var titleView: TextView
    private lateinit var statusView: TextView
    private lateinit var paletteBar: LinearLayout
    private lateinit var toolBar: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var scrim: View
    private lateinit var root: FrameLayout
    private lateinit var playLayout: LinearLayout
    private lateinit var gameView: ImageView

    private var playing = false
    private var buttons = 0
    private val handler = Handler(Looper.getMainLooper())
    private var audioTrack: AudioTrack? = null

    private fun t(de: String, en: String) = if (langDe) de else en

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        langDe = getSharedPreferences("smw", MODE_PRIVATE).getBoolean("de", true)
        buildUi()
    }

    private fun btn(label: String, onClick: () -> Unit): Button =
        Button(this).apply { text = label; setOnClickListener { onClick() } }

    private fun buildUi() {
        root = FrameLayout(this)
        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(0xFF263238.toInt())
        }
        top.addView(btn("☰") { toggleDrawer(true) })
        titleView = TextView(this).apply {
            text = "SMW Editor"; setTextColor(Color.WHITE); textSize = 17f
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        top.addView(titleView)
        top.addView(btn("▶") { startPlay() })
        main.addView(top)

        statusView = TextView(this).apply { textSize = 13f; setPadding(12, 4, 12, 4) }
        main.addView(statusView)

        editor = EditorView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            onEdit = { pushUndo() }
            onChanged = { current?.let { edited[it.level] = it }; updateStatus() }
        }
        main.addView(editor)

        toolBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        main.addView(toolBar)
        buildToolBar()

        val paletteScroll = HorizontalScrollView(this)
        paletteBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        paletteScroll.addView(paletteBar)
        main.addView(paletteScroll)
        buildPalette()

        root.addView(main)

        // play layout (hidden)
        playLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setBackgroundColor(Color.BLACK)
        }
        gameView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        playLayout.addView(gameView)
        playLayout.addView(buildGamepad())
        playLayout.addView(btn("✕ " + t("Zurück zum Editor", "Back to editor")) { stopPlay() })
        root.addView(playLayout)

        // drawer
        scrim = View(this).apply {
            setBackgroundColor(0x88000000.toInt()); visibility = View.GONE
            setOnClickListener { toggleDrawer(false) }
        }
        root.addView(scrim)
        drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(720, -1, Gravity.START)
        }
        root.addView(drawer)
        buildDrawer()

        setContentView(root)
        updateStatus()
    }

    private fun buildToolBar() {
        toolBar.removeAllViews()
        fun toolBtn(label: String, tool: Tool) = btn(label) {
            editor.tool = tool; buildToolBar()
        }.apply {
            if (editor.tool == tool) setBackgroundColor(0xFFB3E5FC.toInt())
        }
        toolBar.addView(toolBtn("✏ " + t("Setzen", "Place"), Tool.PLACE))
        toolBar.addView(toolBtn("🧽 " + t("Löschen", "Erase"), Tool.ERASE))
        toolBar.addView(toolBtn("✋ Scroll", Tool.SCROLL))
        toolBar.addView(btn("↩") { undo() })
        toolBar.addView(btn("↪") { redo() })
        toolBar.addView(btn("－") { editor.zoom(0.8f) })
        toolBar.addView(btn("＋") { editor.zoom(1.25f) })
        toolBar.addView(btn(t("Level", "Level")) { chooseLevel() })
    }

    private fun buildPalette() {
        paletteBar.removeAllViews()
        for (item in PALETTE) {
            val b = btn(item.label) { editor.palette = item; editor.tool = Tool.PLACE; buildToolBar(); buildPalette() }
            b.setBackgroundColor(item.color)
            b.setTextColor(Color.WHITE)
            if (editor.palette == item) b.text = "● " + item.label
            paletteBar.addView(b)
        }
    }

    private fun drawerItem(label: String, action: () -> Unit) {
        drawer.addView(btn(label) { toggleDrawer(false); action() }.apply {
            gravity = Gravity.START
        })
    }

    private fun buildDrawer() {
        drawer.removeAllViews()
        drawer.addView(TextView(this).apply {
            text = "🍄 SMW Editor"; textSize = 20f; setPadding(24, 32, 24, 16)
        })
        drawerItem("📂 " + t("ROM laden (.smc/.sfc)", "Load ROM (.smc/.sfc)")) { pickFile(REQ_ROM) }
        drawerItem("🗺 " + t("Level wählen", "Choose level")) { chooseLevel() }
        drawerItem("▶ " + t("Test spielen", "Test play")) { startPlay() }
        drawerItem("💾 " + t("ROM speichern (.smc)", "Save ROM (.smc)")) { saveFile(REQ_SAVE_ROM, "smw-edit.smc") }
        drawerItem("🩹 " + t("IPS-Patch exportieren", "Export IPS patch")) { saveFile(REQ_SAVE_IPS, "smw-edit.ips") }
        drawerItem("🧱 " + t("Alle Objekte…", "All objects…")) { chooseObject() }
        drawerItem("👾 " + t("Alle Sprites…", "All sprites…")) { chooseSprite() }
        drawerItem("🔀 " + t("Layer 1/2 wechseln", "Toggle Layer 1/2")) {
            editor.editLayer2 = !editor.editLayer2; editor.invalidate()
            toast(if (editor.editLayer2) "Layer 2" else "Layer 1")
        }
        drawerItem("⚙ " + t("Level-Header…", "Level header…")) { editHeader() }
        drawerItem("🎨 " + t("Palette…", "Palette…")) { editPalette() }
        drawerItem("🗺 " + t("Overworld…", "Overworld…")) { showOverworld() }
        drawerItem("▦ " + t("Map16-Editor…", "Map16 editor…")) { showMap16() }
        drawerItem("🚪 " + t("Secondary Entrances…", "Secondary entrances…")) { editSecondary() }
        drawerItem("🖼 " + t("ExGFX importieren (.bin)", "Import ExGFX (.bin)")) { pickFile(REQ_EXGFX) }
        drawerItem("🩹 " + t("BPS-Patch exportieren", "Export BPS patch")) { saveFile(REQ_SAVE_BPS, "smw-edit.bps") }
        drawerItem("↩ Undo") { undo() }
        drawerItem("🌐 " + if (langDe) "Language: Deutsch → English" else "Sprache: English → Deutsch") {
            langDe = !langDe
            getSharedPreferences("smw", MODE_PRIVATE).edit().putBoolean("de", langDe).apply()
            buildToolBar(); buildDrawer(); updateStatus()
        }
        drawerItem("❓ " + t("Hilfe", "Help")) { showHelp() }
        drawerItem("ℹ " + t("Über", "About")) {
            AlertDialog.Builder(this).setTitle("SMW Editor")
                .setMessage(t(
                    "Originaler Level-Editor im Lunar-Magic-Stil fürs Handy. Kein Lunar-Magic-Code/Assets. ROM musst du selbst laden.",
                    "Original Lunar-Magic-style level editor for your phone. No Lunar Magic code/assets. Supply your own ROM."))
                .setPositiveButton("OK", null).show()
        }
    }

    private fun toggleDrawer(open: Boolean) {
        drawer.visibility = if (open) View.VISIBLE else View.GONE
        scrim.visibility = if (open) View.VISIBLE else View.GONE
        if (open) drawer.bringToFront()
    }

    private fun updateStatus() {
        val lv = current
        titleView.text = if (lv != null) "SMW Editor – " + levelLabel(lv.level) else "SMW Editor"
        statusView.text = when {
            rom == null -> t("Keine ROM geladen. ☰ → ROM laden", "No ROM loaded. ☰ → Load ROM")
            lv == null -> romName
            else -> "$romName · ${lv.objects.size} Obj · ${lv.sprites.size} Spr · ${lv.screens} Screens" +
                if (edited.isNotEmpty()) " · ✏ ${edited.size}" else ""
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    // ---------- file picking ----------
    private fun pickFile(req: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
        }
        startActivityForResult(i, req)
    }
    private fun saveFile(req: Int, name: String) {
        if (rom == null) { toast(t("Erst ROM laden", "Load a ROM first")); return }
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, name)
        }
        startActivityForResult(i, req)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            when (req) {
                REQ_ROM -> {
                    val bytes = contentResolver.openInputStream(uri)!!.readBytes()
                    val r = SmwRom(bytes)
                    if (!r.isSmw) { toast(t("Keine SMW-ROM?", "Not an SMW ROM?")); return }
                    rom = r; romName = r.title.ifEmpty { "SMW" }
                    graphics = Graphics(r); editor.graphics = graphics
                    map16Edits.clear(); secondaryEdits.clear(); owFlagEdits.clear()
                    exgfxData.clear(); paletteEdits.clear()
                    edited.clear(); undoStack.clear(); redoStack.clear()
                    openLevel(0x106)
                    toast(t("ROM geladen: ", "ROM loaded: ") + romName)
                }
                REQ_SAVE_ROM, REQ_SAVE_IPS, REQ_SAVE_BPS -> {
                    val patched = buildPatchedRom()
                    val out = when (req) {
                        REQ_SAVE_ROM -> patched
                        REQ_SAVE_BPS -> rom!!.makeBps(patched)
                        else -> rom!!.makeIps(patched)
                    }
                    contentResolver.openOutputStream(uri)!!.use { it.write(out) }
                    toast(t("Gespeichert ✓", "Saved ✓"))
                }
                REQ_EXGFX -> {
                    val raw = contentResolver.openInputStream(uri)!!.readBytes()
                    val names = (0x80..0xFF).map { "ExGFX%02X".format(it) }.toTypedArray()
                    AlertDialog.Builder(this).setTitle("ExGFX slot")
                        .setItems(names) { _, which ->
                            val slot = 0x80 + which
                            exgfxData[slot] = graphics!!.compressLz2(raw)
                            toast("ExGFX%02X: %d bytes -> %d compressed".format(
                                slot, raw.size, exgfxData[slot]!!.size))
                        }.show()
                }
            }
        } catch (e: Exception) {
            toast(t("Fehler: ", "Error: ") + e.message)
        }
        updateStatus()
    }

    // ---------- levels ----------
    private fun openLevel(level: Int) {
        val r = rom ?: return
        val lv = edited[level] ?: r.loadLevel(level)
        if (lv == null) { toast(t("Level lädt nicht: ", "Level won't load: ") + levelLabel(level)); return }
        current = lv; editor.level = lv; editor.scrollToStart()
        editor.customPal = graphics?.customPalette(level)
        editor.map16Edits = map16Edits
        undoStack.clear(); redoStack.clear()
        updateStatus()
    }

    private fun chooseLevel() {
        val r = rom ?: run { toast(t("Erst ROM laden", "Load a ROM first")); return }
        val levels = r.validLevels()
        val labels = levels.map { levelLabel(it) + if (edited.containsKey(it)) " ✏" else "" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(t("Level wählen", "Choose level"))
            .setItems(labels) { _, which -> openLevel(levels[which]) }
            .show()
    }

    // ---------- undo ----------
    private fun pushUndo() {
        val lv = current ?: return
        undoStack.addLast(lv.snapshot())
        if (undoStack.size > 50) undoStack.removeFirst()
        redoStack.clear()
    }
    private fun undo() {
        val lv = current ?: return
        if (undoStack.isEmpty()) return
        redoStack.addLast(lv.snapshot())
        lv.restoreFrom(undoStack.removeLast())
        edited[lv.level] = lv; editor.invalidate(); updateStatus()
    }
    private fun redo() {
        val lv = current ?: return
        if (redoStack.isEmpty()) return
        undoStack.addLast(lv.snapshot())
        lv.restoreFrom(redoStack.removeLast())
        edited[lv.level] = lv; editor.invalidate(); updateStatus()
    }

    private fun showHelp() {
        AlertDialog.Builder(this).setTitle(t("Hilfe", "Help"))
            .setMessage(t(
                "✏ Setzen: Tippen = Objekt setzen, Ziehen = Größe aufziehen (Ground/Cement/Muncher).\n" +
                "🧽 Löschen: Tippen/Ziehen löscht Objekte & Sprites.\n" +
                "✋ Scroll: Ansicht ziehen. Pinch = Zoom.\n" +
                "Palette unten: Objekte & Sprites wählen.\n" +
                "▶ Test spielen: gepatchte ROM im snes9x-Core spielen.\n" +
                "💾 Speichern: ROM oder IPS-Patch exportieren.\n" +
                "Hinweis: Objekte werden als farbige Boxen mit Namen gezeigt (kein Map16-Rendering).",
                "✏ Place: tap = place, drag = size rectangle (ground/cement/muncher).\n" +
                "🧽 Erase: tap/drag deletes objects & sprites.\n" +
                "✋ Scroll: drag view. Pinch = zoom.\n" +
                "Palette below: choose objects & sprites.\n" +
                "▶ Test play: play patched ROM in snes9x core.\n" +
                "💾 Save: export ROM or IPS patch.\n" +
                "Note: objects shown as colored labeled boxes (no Map16 rendering)."))
            .setPositiveButton("OK", null).show()
    }

    private fun buildPatchedRom(): ByteArray = rom!!.buildPatched(
        edited.values, map16Edits, secondaryEdits, owFlagEdits, exgfxData, paletteEdits)

    // ---------- v0.2 editors ----------
    private fun chooseObject() {
        val cats = (0x01..0x3F).groupBy { ObjectNames.category(it) }
        val labels = mutableListOf<String>(); val ids = mutableListOf<Int>()
        for ((cat, list) in cats) for (id in list) {
            labels.add("$cat · %02X %s".format(id, ObjectNames.name(id))); ids.add(id)
        }
        // direct Map16 entries
        labels.add("Map16 · Direct tile page 0"); ids.add(0x22)
        labels.add("Map16 · Direct tile page 1"); ids.add(0x23)
        AlertDialog.Builder(this).setTitle(t("Objekt wählen", "Choose object"))
            .setItems(labels.toTypedArray()) { _, which ->
                val id = ids[which]
                if (id == 0x22 || id == 0x23) {
                    val input = EditText(this).apply { hint = "Tile (hex, e.g. 30)" }
                    AlertDialog.Builder(this).setTitle("Map16 tile").setView(input)
                        .setPositiveButton("OK") { _, _ ->
                            val tile = input.text.toString().toIntOrNull(16) ?: 0x30
                            editor.palette = PaletteItem("Map16 %02X".format(tile), objId = id,
                                settings = 0, extra = tile and 0xFF, color = 0xFF7E57C2.toInt())
                            editor.tool = Tool.PLACE; buildPalette()
                        }.setNegativeButton("Cancel", null).show()
                } else {
                    editor.palette = PaletteItem(ObjectNames.name(id).take(14), objId = id,
                        defW = 2, defH = 2, color = objColor(id))
                    editor.tool = Tool.PLACE; buildPalette()
                }
            }.show()
    }

    private fun chooseSprite() {
        val labels = (0..0xFF).map {
            "%s · %02X %s".format(SpriteNames.category(it), it, SpriteNames.name(it))
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle(t("Sprite wählen", "Choose sprite"))
            .setItems(labels) { _, which ->
                editor.palette = PaletteItem(SpriteNames.name(which).take(14), spriteId = which,
                    color = 0xFFFF5722.toInt())
                editor.tool = Tool.PLACE; buildPalette()
            }.show()
    }

    private fun editHeader() {
        val lv = current ?: run { toast(t("Erst ROM laden", "Load a ROM first")); return }
        val fields = listOf(
            "FG/BG GFX (tileset)" to lv.fgBgGfx, "Sprite GFX" to lv.spriteGfx,
            "FG palette" to lv.fgPalette, "BG palette" to lv.bgPalette,
            "Sprite palette" to lv.spritePalette, "Back color" to lv.backColor,
            "Music" to lv.music, "Timer (0=0,1=100,2=200,3=300)" to lv.timer,
            "Level mode" to lv.levelMode, "Item memory" to lv.itemMemory,
            "Vertical scroll" to lv.vertScroll, "Sprite memory" to lv.spriteMemory,
            "Entrance screen" to (lv.secondary[3].toInt() and 0x1F),
            "Midway screen" to ((lv.secondary[2].toInt() shr 4) and 0xF))
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val inputs = fields.map { (label, value) ->
            layout.addView(TextView(this).apply { text = label })
            EditText(this).apply { setText(value.toString()); inputType = 2 }
                .also { layout.addView(it) }
        }
        AlertDialog.Builder(this).setTitle(t("Level-Header", "Level header"))
            .setView(ScrollView(this).apply { addView(layout) })
            .setPositiveButton("OK") { _, _ ->
                pushUndo()
                val v = inputs.map { it.text.toString().toIntOrNull() ?: 0 }
                lv.fgBgGfx = v[0]; lv.spriteGfx = v[1]; lv.fgPalette = v[2]; lv.bgPalette = v[3]
                lv.spritePalette = v[4]; lv.backColor = v[5]; lv.music = v[6]; lv.timer = v[7]
                lv.levelMode = v[8]; lv.itemMemory = v[9]; lv.vertScroll = v[10]
                lv.spriteMemory = v[11]
                lv.secondary[3] = ((lv.secondary[3].toInt() and 0xE0) or (v[12] and 0x1F)).toByte()
                lv.secondary[2] = ((lv.secondary[2].toInt() and 0x0F) or ((v[13] and 0xF) shl 4)).toByte()
                edited[lv.level] = lv; graphics?.clearCache(); editor.invalidate(); updateStatus()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun editPalette() {
        val lv = current ?: run { toast(t("Erst ROM laden", "Load a ROM first")); return }
        val gfx = graphics ?: return
        val pal = gfx.palette(lv.header, editor.customPal)
        val labels = (0..255).map { i ->
            val c = pal[i]
            "Row %d color %X  #%02X%02X%02X".format(i / 16, i % 16,
                Color.red(c), Color.green(c), Color.blue(c))
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle(t("Palette (vanilla Tabellen)", "Palette (vanilla tables)"))
            .setItems(labels) { _, which ->
                val input = EditText(this).apply {
                    hint = "RRGGBB hex"
                    setText("%02X%02X%02X".format(Color.red(pal[which]),
                        Color.green(pal[which]), Color.blue(pal[which])))
                }
                AlertDialog.Builder(this).setTitle(labels[which]).setView(input)
                    .setPositiveButton("OK") { _, _ ->
                        val rgb = input.text.toString().toIntOrNull(16) ?: return@setPositiveButton
                        val bgr = ((rgb shr 16) and 0xF8) shr 3 or
                            (((rgb shr 8) and 0xF8) shr 3 shl 5) or ((rgb and 0xF8) shr 3 shl 10)
                        // map CGRAM index back to vanilla table address where known
                        val addr = paletteSourceAddr(lv, which)
                        if (addr == null) toast(t("Diese Farbe ist fest/shared", "Fixed/shared color"))
                        else { paletteEdits[addr] = bgr; toast("OK") }
                    }.setNegativeButton("Cancel", null).show()
            }.show()
    }
    private fun paletteSourceAddr(lv: LevelData, idx: Int): Int? {
        val row = idx / 16; val c = idx % 16
        if (c !in 2..7) return null
        return when (row) {
            0, 1 -> 0x00B0B0 + lv.bgPalette * 0x18 + (row * 6 + c - 2) * 2
            2, 3 -> 0x00B190 + lv.fgPalette * 0x18 + ((row - 2) * 6 + c - 2) * 2
            in 4..13 -> 0x00B250 + ((row - 4) * 6 + c - 2) * 2
            14, 15 -> 0x00B318 + lv.spritePalette * 0x18 + ((row - 14) * 6 + c - 2) * 2
            else -> null
        }
    }

    private fun showOverworld() {
        val r = rom ?: run { toast(t("Erst ROM laden", "Load a ROM first")); return }
        val levels = r.validLevels()
        val labels = levels.map {
            levelLabel(it) + "  flags=%02X".format(owFlagEdits[it] ?: r.overworldFlag(it))
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Overworld levels")
            .setItems(labels) { _, which ->
                val level = levels[which]
                val options = arrayOf(t("Level öffnen", "Open level"),
                    t("OW-Flags editieren", "Edit OW flags"))
                AlertDialog.Builder(this).setTitle(levelLabel(level)).setItems(options) { _, w ->
                    if (w == 0) openLevel(level) else {
                        val input = EditText(this).apply {
                            setText("%02X".format(owFlagEdits[level] ?: r.overworldFlag(level)))
                            hint = "hex byte"
                        }
                        AlertDialog.Builder(this).setTitle("OW flags").setView(input)
                            .setPositiveButton("OK") { _, _ ->
                                owFlagEdits[level] =
                                    input.text.toString().toIntOrNull(16) ?: 0
                            }.setNegativeButton("Cancel", null).show()
                    }
                }.show()
            }.show()
    }

    private fun showMap16() {
        val lv = current ?: run { toast(t("Erst ROM laden", "Load a ROM first")); return }
        val gfx = graphics ?: return
        val pageInput = EditText(this).apply { setText("1"); hint = "Page (hex 0-7F)" }
        AlertDialog.Builder(this).setTitle("Map16 page").setView(pageInput)
            .setPositiveButton("OK") { _, _ ->
                val page = pageInput.text.toString().toIntOrNull(16) ?: 1
                val labels = (0..0xFF).map { t ->
                    val tile = page * 0x100 + t
                    "%03X acts-like %03X".format(tile, gfx.actsLike(tile))
                }.toTypedArray()
                AlertDialog.Builder(this).setTitle("Map16 page %02X".format(page))
                    .setItems(labels) { _, which ->
                        val tile = page * 0x100 + which
                        editMap16Tile(tile, lv, gfx)
                    }.show()
            }.setNegativeButton("Cancel", null).show()
    }
    private fun editMap16Tile(tile: Int, lv: LevelData, gfx: Graphics) {
        val def = gfx.map16Def(tile, map16Edits) ?: intArrayOf(0, 0, 0, 0)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val names = arrayOf("TL", "BL", "TR", "BR")
        val inputs = def.mapIndexed { j, w ->
            layout.addView(TextView(this).apply {
                text = "${names[j]} tile/palette/flips (word hex)"
            })
            EditText(this).apply { setText("%04X".format(w)) }.also { layout.addView(it) }
        }
        AlertDialog.Builder(this).setTitle("Map16 %03X".format(tile))
            .setView(ScrollView(this).apply { addView(layout) })
            .setPositiveButton("OK") { _, _ ->
                map16Edits[tile] = IntArray(4) {
                    inputs[it].text.toString().toIntOrNull(16) ?: def[it]
                }
                editor.map16Edits = map16Edits; gfx.clearCache(); editor.invalidate()
                if (tile >= 0x200) toast(t(
                    "Hinweis: >=200 braucht LM-Map16-Tabelle in der ROM",
                    "Note: >=200 needs LM Map16 table in ROM"))
            }.setNegativeButton("Cancel", null).show()
    }

    private fun editSecondary() {
        val r = rom ?: run { toast(t("Erst ROM laden", "Load a ROM first")); return }
        val labels = (0..0x1FF).map { id ->
            val e = secondaryEdits[id] ?: r.secondaryEntrance(id)
            val dest = e[0] or ((e[3] shr 3 and 1) shl 8)
            "#%03X -> level %03X screen %d".format(id, dest, e[2] and 0x1F)
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Secondary entrances")
            .setItems(labels) { _, id ->
                val e = secondaryEdits[id] ?: r.secondaryEntrance(id)
                val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val fields = listOf("Destination level (hex)" to
                        (e[0] or ((e[3] shr 3 and 1) shl 8)),
                    "Screen" to (e[2] and 0x1F), "X index" to (e[2] shr 5),
                    "Y index" to (e[1] and 0xF), "Mario action" to (e[3] and 7))
                val inputs = fields.map { (label, value) ->
                    layout.addView(TextView(this).apply { text = label })
                    EditText(this).apply {
                        setText(if (label.contains("hex")) "%03X".format(value)
                                else value.toString())
                    }.also { layout.addView(it) }
                }
                AlertDialog.Builder(this).setTitle("Secondary #%03X".format(id))
                    .setView(ScrollView(this).apply { addView(layout) })
                    .setPositiveButton("OK") { _, _ ->
                        val dest = inputs[0].text.toString().toIntOrNull(16) ?: 0
                        val screen = inputs[1].text.toString().toIntOrNull() ?: 0
                        val x = inputs[2].text.toString().toIntOrNull() ?: 0
                        val y = inputs[3].text.toString().toIntOrNull() ?: 0
                        val act = inputs[4].text.toString().toIntOrNull() ?: 0
                        secondaryEdits[id] = intArrayOf(
                            dest and 0xFF,
                            (e[1] and 0xF0) or (y and 0xF),
                            ((x and 7) shl 5) or (screen and 0x1F),
                            (e[3] and 0xF0) or (((dest shr 8) and 1) shl 3) or (act and 7))
                    }.setNegativeButton("Cancel", null).show()
            }.show()
    }

    // ---------- test play ----------
    private fun buildGamepad(): LinearLayout {
        val pad = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun row(vararg items: Pair<String, Int>): LinearLayout {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            for ((label, id) in items) {
                val b = Button(this).apply { text = label; textSize = 18f }
                b.setOnTouchListener { _, e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> buttons = buttons or btnBit(id)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> buttons = buttons and btnBit(id).inv()
                    }
                    true
                }
                r.addView(b)
            }
            return r
        }
        // libretro ids: B0 Y1 Sel2 Sta3 Up4 Down5 Left6 Right7 A8 X9 L10 R11
        pad.addView(row("◀" to 6, "▲" to 4, "▼" to 5, "▶" to 7, "Y" to 1, "X" to 9))
        pad.addView(row("Sel" to 2, "Sta" to 3, "B" to 0, "A" to 8, "L" to 10, "R" to 11))
        return pad
    }

    private fun startPlay() {
        val r = rom ?: run { toast(t("Erst ROM laden", "Load a ROM first")); return }
        try {
            val patched = buildPatchedRom()
            val f = File(cacheDir, "test.smc"); f.writeBytes(patched)
            val core = File(applicationInfo.nativeLibraryDir, "libcore_snes9x.so").absolutePath
            if (!Native.init(core, f.absolutePath, cacheDir.absolutePath)) {
                toast(t("Core-Fehler: ", "Core error: ") + Native.lastError()); return
            }
        } catch (e: Exception) { toast(t("Fehler: ", "Error: ") + e.message); return }
        playLayout.visibility = View.VISIBLE; playLayout.bringToFront()
        playing = true; buttons = 0
        startAudio()
        handler.post(playLoop)
    }

    private val playLoop = object : Runnable {
        override fun run() {
            if (!playing) return
            Native.runFrame(buttons)
            val info = Native.frameInfo(); val px = Native.getFrame()
            if (info.size == 2 && px.size == info[0] * info[1] && info[0] > 0) {
                gameView.setImageBitmap(Bitmap.createBitmap(px, info[0], info[1], Bitmap.Config.ARGB_8888))
            }
            audioTrack?.let { at ->
                val s = Native.getAudio()
                if (s.isNotEmpty()) at.write(s, 0, s.size, AudioTrack.WRITE_NON_BLOCKING)
            }
            handler.postDelayed(this, 16)
        }
    }

    private fun startAudio() {
        try {
            val rate = Native.audioRate().coerceIn(8000, 48000)
            val buf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(buf, rate))
                .setTransferMode(AudioTrack.MODE_STREAM).build()
            audioTrack?.play()
        } catch (e: Exception) { audioTrack = null }
    }

    private fun stopPlay() {
        playing = false; handler.removeCallbacks(playLoop)
        audioTrack?.stop(); audioTrack?.release(); audioTrack = null
        playLayout.visibility = View.GONE
    }

    override fun onPause() { super.onPause(); if (playing) stopPlay() }
    override fun onBackPressed() {
        when {
            playing -> stopPlay()
            drawer.visibility == View.VISIBLE -> toggleDrawer(false)
            else -> super.onBackPressed()
        }
    }

    companion object {
        const val REQ_ROM = 1
        const val REQ_SAVE_ROM = 2
        const val REQ_SAVE_IPS = 3
        const val REQ_SAVE_BPS = 4
        const val REQ_EXGFX = 5
    }
}
