package de.frozican.smweditor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

enum class Tool { PLACE, ERASE, SCROLL }

/** Palette entry: object (id>=0) or sprite (spriteId>=0). */
data class PaletteItem(
    val label: String, val objId: Int = -1, val spriteId: Int = -1,
    val defW: Int = 1, val defH: Int = 1, val settings: Int = -1,
    val color: Int, val extra: Int = 0,
)

val PALETTE = listOf(
    PaletteItem("Ground", objId = 0x14, defW = 4, defH = 2, color = 0xFF4CAF50.toInt()),
    PaletteItem("Cement", objId = 0x0D, defW = 1, defH = 1, color = 0xFF9E9E9E.toInt()),
    PaletteItem("Muncher", objId = 0x0C, defW = 3, defH = 1, color = 0xFFE91E63.toInt()),
    PaletteItem("Note", objId = 0x08, defW = 1, defH = 1, color = 0xFFFFEB3B.toInt()),
    PaletteItem("Turn", objId = 0x09, defW = 1, defH = 1, color = 0xFFFF9800.toInt()),
    PaletteItem("Coin", objId = 0x05, defW = 1, defH = 1, color = 0xFFFFD54F.toInt()),
    PaletteItem("Pipe", objId = 0x0F, defW = 2, defH = 3, color = 0xFF2E7D32.toInt()),
    PaletteItem("BulletPipe", objId = 0x11, defW = 1, defH = 1, settings = 0, color = 0xFF37474F.toInt()),
    PaletteItem("Midway", objId = 0x15, defW = 2, defH = 4, settings = 0x40, color = 0xFF00BCD4.toInt()),
    PaletteItem("Goal", objId = 0x15, defW = 2, defH = 9, settings = 0x91, color = 0xFF8BC34A.toInt()),
    PaletteItem("Koopa", spriteId = 0x04, color = 0xFF66BB6A.toInt()),
    PaletteItem("RedKoopa", spriteId = 0x05, color = 0xFFEF5350.toInt()),
    PaletteItem("Goomba", spriteId = 0x0F, color = 0xFF8D6E63.toInt()),
    PaletteItem("Spiny", spriteId = 0x13, color = 0xFFAB47BC.toInt()),
    PaletteItem("Bullet", spriteId = 0x1C, color = 0xFF212121.toInt()),
    PaletteItem("Piranha", spriteId = 0x1A, color = 0xFFC62828.toInt()),
    PaletteItem("Mushroom", spriteId = 0x74, color = 0xFFFF7043.toInt()),
    PaletteItem("GoalTape", spriteId = 0x7B, color = 0xFF26A69A.toInt()),
)

fun objColor(id: Int): Int = when (id) {
    0x14, 0x13, 0x21 -> 0xFF4CAF50.toInt()
    0x0D -> 0xFF9E9E9E.toInt()
    0x0C -> 0xFFE91E63.toInt()
    0x08 -> 0xFFFFEB3B.toInt()
    0x09 -> 0xFFFF9800.toInt()
    0x05 -> 0xFFFFD54F.toInt()
    0x0F -> 0xFF2E7D32.toInt()
    0x11 -> 0xFF37474F.toInt()
    0x15 -> 0xFF00BCD4.toInt()
    0x00 -> 0xFF7E57C2.toInt()
    0x01 -> 0xFF2196F3.toInt()
    else -> 0xFF607D8B.toInt()
}

class EditorView(ctx: Context) : View(ctx) {
    var graphics: Graphics? = null
    var map16Edits: Map<Int, IntArray> = emptyMap()
    var customPal: IntArray? = null
    var editLayer2: Boolean = false
    var level: LevelData? = null
        set(v) { field = v; invalidate() }
    var tool: Tool = Tool.PLACE
    var palette: PaletteItem = PALETTE[0]
    var onEdit: (() -> Unit)? = null       // called before a mutation (undo snapshot)
    var onChanged: (() -> Unit)? = null

    var tile = 56f                          // px per tile (zoom)
    var offX = 0f; var offY = 0f            // scroll offset px
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private var dragStartTile: Pair<Int, Int>? = null
    private var dragCurTile: Pair<Int, Int>? = null
    private var lastTouchX = 0f; private var lastTouchY = 0f
    private var editedThisGesture = false

    private val scaler = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            tile = (tile * d.scaleFactor).coerceIn(18f, 140f); invalidate(); return true
        }
    })

    fun zoom(f: Float) { tile = (tile * f).coerceIn(18f, 140f); invalidate() }
    fun scrollToStart() { offX = 0f; offY = 0f; invalidate() }

    private fun tileAt(px: Float, py: Float): Pair<Int, Int> =
        floor((px + offX) / tile).toInt() to floor((py + offY) / tile).toInt()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF87CEEB.toInt()) // sky
        val lv = level
        // grid
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f
        paint.color = 0x33000000
        var gx = -(offX % tile)
        while (gx < width) { canvas.drawLine(gx, 0f, gx, height.toFloat(), paint); gx += tile }
        var gy = -(offY % tile)
        while (gy < height) { canvas.drawLine(0f, gy, width.toFloat(), gy, paint); gy += tile }
        if (lv == null) {
            textPaint.textSize = 42f; textPaint.color = Color.DKGRAY
            canvas.drawText("☰  ROM laden / Load ROM", 40f, height / 2f, textPaint)
            return
        }
        // screen separators + numbers
        paint.color = 0x88FF0000.toInt(); paint.strokeWidth = 2f
        textPaint.textSize = max(20f, tile * 0.4f); textPaint.color = 0xFFB71C1C.toInt()
        for (s in 0..lv.screens) {
            val x = s * 16 * tile - offX
            if (x < -tile || x > width) continue
            canvas.drawLine(x, 0f, x, height.toFloat(), paint)
            canvas.drawText("S$s", x + 4f, textPaint.textSize + 4f, textPaint)
        }
        // layer 2 objects behind (dimmed), then layer 1
        val gfx = graphics
        if (gfx != null) {
            val dst = RectF()
            fun drawObjs(objs: List<Obj>, alpha: Int) {
                paint.alpha = alpha
                for (o in objs) {
                    for ((dx, dy, tile) in gfx.objectTiles(o)) {
                        val l = (o.x + dx) * tile - offX; val t = (o.y + dy) * tile - offY
                        if (l + tile < 0 || l > width || t + tile < 0 || t > height) continue
                        val bmp = gfx.map16Bitmap(tile, lv.header, map16Edits, customPal) ?: continue
                        dst.set(l, t, l + tile, t + tile)
                        canvas.drawBitmap(bmp, null, dst, paint)
                    }
                }
                paint.alpha = 255
            }
            if (!lv.layer2IsBg) drawObjs(lv.layer2, if (editLayer2) 255 else 120)
            drawObjs(lv.objects, if (editLayer2) 120 else 255)
        }
        // objects (box overlay only when no graphics, or for labels at high zoom)
        textPaint.color = Color.WHITE
        for (o in if (gfx == null) lv.objects else emptyList()) {
            val l = o.x * tile - offX; val t = o.y * tile - offY
            val r = l + o.w * tile; val b = t + o.h * tile
            if (r < 0 || l > width || b < 0 || t > height) continue
            paint.style = Paint.Style.FILL; paint.color = objColor(o.id)
            canvas.drawRect(l + 1, t + 1, r - 1, b - 1, paint)
            paint.style = Paint.Style.STROKE; paint.color = 0xAA000000.toInt(); paint.strokeWidth = 2f
            canvas.drawRect(l + 1, t + 1, r - 1, b - 1, paint)
            if (tile >= 34f) {
                textPaint.textSize = min(tile * 0.34f, 30f)
                val label = ObjNames.obj(o.id).take(9)
                canvas.drawText(label, l + 4f, t + textPaint.textSize + 2f, textPaint)
            }
        }
        // sprites
        for (s in lv.sprites) {
            val cx = (s.x + 0.5f) * tile - offX; val cy = (s.y + 0.5f) * tile - offY
            if (cx < -tile || cx > width + tile || cy < -tile || cy > height + tile) continue
            paint.style = Paint.Style.FILL; paint.color = 0xFFFF5722.toInt()
            canvas.drawCircle(cx, cy, tile * 0.42f, paint)
            paint.style = Paint.Style.STROKE; paint.color = Color.BLACK; paint.strokeWidth = 2f
            canvas.drawCircle(cx, cy, tile * 0.42f, paint)
            if (tile >= 30f) {
                textPaint.textSize = min(tile * 0.3f, 26f)
                canvas.drawText(ObjNames.spr(s.id).take(8), cx - tile * 0.4f, cy - tile * 0.5f, textPaint)
            }
        }
        // drag preview
        val a = dragStartTile; val b = dragCurTile
        if (a != null && b != null && tool == Tool.PLACE && palette.objId >= 0) {
            val l = min(a.first, b.first) * tile - offX; val t = min(a.second, b.second) * tile - offY
            val r = (max(a.first, b.first) + 1) * tile - offX; val bt = (max(a.second, b.second) + 1) * tile - offY
            paint.style = Paint.Style.STROKE; paint.color = Color.RED; paint.strokeWidth = 4f
            canvas.drawRect(RectF(l, t, r, bt), paint)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaler.onTouchEvent(e)
        if (e.pointerCount > 1) return true
        val lv = level ?: return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = e.x; lastTouchY = e.y; editedThisGesture = false
                dragStartTile = tileAt(e.x, e.y); dragCurTile = dragStartTile
                if (tool == Tool.ERASE) eraseAt(e.x, e.y)
            }
            MotionEvent.ACTION_MOVE -> {
                if (tool == Tool.SCROLL) {
                    offX = max(0f, offX - (e.x - lastTouchX))
                    offY = max(0f, offY - (e.y - lastTouchY))
                    invalidate()
                } else if (tool == Tool.ERASE) eraseAt(e.x, e.y)
                else { dragCurTile = tileAt(e.x, e.y); invalidate() }
                lastTouchX = e.x; lastTouchY = e.y
            }
            MotionEvent.ACTION_UP -> {
                if (tool == Tool.PLACE) placeDrag()
                dragStartTile = null; dragCurTile = null; invalidate()
            }
        }
        return true
    }

    private fun beginEdit() {
        if (!editedThisGesture) { onEdit?.invoke(); editedThisGesture = true }
    }

    private fun eraseAt(px: Float, py: Float) {
        val lv = level ?: return
        val (tx, ty) = tileAt(px, py)
        val before = (if (editLayer2) lv.layer2 else lv.objects).size + lv.sprites.size
        // check if anything would be removed before snapshot
        val target = if (editLayer2) lv.layer2 else lv.objects
        val hitObj = target.any { tx in it.x until it.x + it.w && ty in it.y until it.y + it.h }
        val hitSpr = lv.sprites.any { it.x == tx && it.y == ty }
        if (!hitObj && !hitSpr) return
        beginEdit()
        target.removeAll { tx in it.x until it.x + it.w && ty in it.y until it.y + it.h }
        lv.sprites.removeAll { it.x == tx && it.y == ty }
        if ((if (editLayer2) lv.layer2 else lv.objects).size + lv.sprites.size != before) { onChanged?.invoke(); invalidate() }
    }

    private fun placeDrag() {
        val lv = level ?: return
        val a = dragStartTile ?: return
        val b = dragCurTile ?: a
        val x0 = min(a.first, b.first).coerceIn(0, 511)
        val y0 = min(a.second, b.second).coerceIn(0, 31)
        val x1 = max(a.first, b.first).coerceIn(0, 511)
        val y1 = max(a.second, b.second).coerceIn(0, 31)
        beginEdit()
        if (palette.spriteId >= 0) {
            lv.sprites.add(Spr(x0, y0, palette.spriteId))
            if (palette.spriteId == 0x7B) { /* goal tape sprite alone is fine */ }
        } else {
            val dragged = x1 > x0 || y1 > y0
            val w = if (dragged) (x1 - x0 + 1).coerceAtMost(16) else palette.defW
            val h = if (dragged) (y1 - y0 + 1).coerceAtMost(16) else palette.defH
            val settings = when {
                palette.settings >= 0 && !dragged -> palette.settings
                palette.objId == 0x0F -> ((h - 1) shl 4)          // pipe height
                palette.objId == 0x11 -> ((h - 1) shl 4)          // bullet shooter
                palette.objId == 0x15 -> palette.settings         // midway/goal fixed
                else -> ((h - 1) shl 4) or (w - 1)
            }
            (if (editLayer2) lv.layer2 else lv.objects)
                .add(Obj(x0, y0, palette.objId, settings, palette.extra))
            if (palette.objId == 0x15 && palette.settings == 0x91) {
                lv.sprites.add(Spr(x0, y0 + 0, 0x7B)) // goal tape sprite
            }
        }
        onChanged?.invoke()
    }
}
