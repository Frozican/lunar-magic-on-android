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
                    edited.clear(); undoStack.clear(); redoStack.clear()
                    openLevel(0x106)
                    toast(t("ROM geladen: ", "ROM loaded: ") + romName)
                }
                REQ_SAVE_ROM, REQ_SAVE_IPS -> {
                    val patched = rom!!.buildPatched(edited.values)
                    val out = if (req == REQ_SAVE_ROM) patched else rom!!.makeIps(patched)
                    contentResolver.openOutputStream(uri)!!.use { it.write(out) }
                    toast(t("Gespeichert ✓", "Saved ✓"))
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
            val patched = r.buildPatched(edited.values)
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
    }
}
