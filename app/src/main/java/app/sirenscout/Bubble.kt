package app.sirenscout

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

/**
 * A small floating bubble over other apps (Google Maps, Waze) while scanning: green all clear,
 * orange something flagged nearby, red an alert, with the number flagged. Drag to move, tap to
 * open Siren; hidden while Siren itself is on screen. Each new alert shows a card beside it for a
 * few seconds: what, how far, how sure. Opt-in; needs "Display over other apps".
 * (After RF Sentinel's ThreatBubble.)
 */
object Bubble {
    enum class Level(val argb: Int) { CLEAR(0xFF2E7D32.toInt()), FLAGGED(0xFFE08A00.toInt()), ALERT(0xFFC62828.toInt()) }

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var view: BubbleView? = null
    private var params: WindowManager.LayoutParams? = null
    private var card: TextView? = null
    private val hideCard = Runnable { card?.let { removeCard(it.context) } }
    private const val CARD_MS = 6_000L
    private const val SIZE_DP = 52

    private fun sp(context: Context) = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)
    fun enabled(context: Context) = sp(context).getBoolean("bubble", false)
    fun setEnabled(context: Context, on: Boolean) { sp(context).edit().putBoolean("bubble", on).apply(); if (!on) hide(context) }
    fun allowed(context: Context) = Settings.canDrawOverlays(context)
    fun permissionIntent(context: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun level(t: Threat) = when {
        t.alerting > 0 -> Level.ALERT
        t.flagged > 0 -> Level.FLAGGED
        else -> Level.CLEAR
    }

    /** Called every few seconds while scanning: show, update or hide the bubble. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val t = Threat.now(app)
        val show = enabled(app) && allowed(app) && t.running && !WifiNudge.sirenOnScreen
        main.post { if (show) (view ?: add(app))?.set(level(t), t.flagged) else removeAll(app) }
    }

    fun hide(context: Context) = main.post { removeAll(context.applicationContext) }

    /** A new alert: a card beside the bubble saying what, how far and how sure. */
    fun alertCard(context: Context, title: String, detail: String?, level: Level = Level.ALERT) = main.post {
        val app = context.applicationContext
        val lp = params ?: return@post
        if (view == null) return@post
        val wm = app.getSystemService(WindowManager::class.java)
        val d = app.resources.displayMetrics.density
        val onLeft = lp.x + lp.width / 2 < app.resources.displayMetrics.widthPixels / 2
        val clp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, lp.type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or (if (onLeft) Gravity.START else Gravity.END)
            x = if (onLeft) lp.x + lp.width + (6 * d).toInt() else app.resources.displayMetrics.widthPixels - lp.x + (6 * d).toInt()
            y = lp.y
        }
        val tv = card ?: TextView(app).apply {
            setTextColor(0xFFFFFFFF.toInt()); textSize = 14f; maxWidth = (240 * d).toInt()
            setPadding((12 * d).toInt(), (7 * d).toInt(), (12 * d).toInt(), (7 * d).toInt())
        }
        tv.text = if (detail.isNullOrBlank()) title else "$title\n$detail"
        tv.background = GradientDrawable().apply { cornerRadius = 12 * d; setColor(0xEE202124.toInt()); setStroke((2 * d).toInt(), level.argb) }
        if (card == null) { if (runCatching { wm.addView(tv, clp) }.isFailure) return@post; card = tv } else runCatching { wm.updateViewLayout(tv, clp) }
        main.removeCallbacks(hideCard)
        main.postDelayed(hideCard, CARD_MS)
    }

    private fun add(app: Context): BubbleView? {
        if (!allowed(app)) return null
        val wm = app.getSystemService(WindowManager::class.java)
        val d = app.resources.displayMetrics.density
        val saved = sp(app)
        val lp = WindowManager.LayoutParams(
            (SIZE_DP * d).toInt(), (SIZE_DP * d).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = saved.getInt("bubble_x", (8 * d).toInt())
            y = saved.getInt("bubble_y", (180 * d).toInt())
        }
        val v = BubbleView(app, lp)
        if (runCatching { wm.addView(v, lp) }.isFailure) return null
        view = v; params = lp
        return v
    }

    private fun removeAll(app: Context) {
        removeCard(app)
        view?.let { v -> runCatching { app.getSystemService(WindowManager::class.java).removeView(v) } }
        view = null; params = null
    }

    private fun removeCard(app: Context) {
        main.removeCallbacks(hideCard)
        card?.let { c -> runCatching { app.getSystemService(WindowManager::class.java).removeView(c) } }
        card = null
    }

    /** The round bubble: colour by level, the number flagged in the middle; drag to move, tap to open Siren. */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private class BubbleView(context: Context, private val lp: WindowManager.LayoutParams) : View(context) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xCCFFFFFF.toInt(); strokeWidth = 3 * resources.displayMetrics.density }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; isFakeBoldText = true }
        private var level = Level.CLEAR
        private var count = 0
        private var downX = 0f; private var downY = 0f; private var startX = 0; private var startY = 0; private var moved = false

        fun set(l: Level, n: Int) {
            if (l == level && n == count) return
            level = l; count = n
            contentDescription = "Siren: " + when (l) { Level.ALERT -> "alert"; Level.FLAGGED -> "$n flagged nearby"; Level.CLEAR -> "all clear" }
            invalidate()
        }

        override fun onDraw(c: Canvas) {
            val r = width / 2f
            fill.color = level.argb
            c.drawCircle(r, r, r - ring.strokeWidth, fill)
            c.drawCircle(r, r, r - ring.strokeWidth, ring)
            text.textSize = r * 0.8f
            val label = if (level == Level.CLEAR) "✓" else count.coerceAtMost(99).toString()
            c.drawText(label, r, r - (text.descent() + text.ascent()) / 2, text)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) + abs(dy) > 12) moved = true
                    if (moved) {
                        lp.x = startX + dx.toInt(); lp.y = startY + dy.toInt()
                        runCatching { context.getSystemService(WindowManager::class.java).updateViewLayout(this, lp) }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE).edit().putInt("bubble_x", lp.x).putInt("bubble_y", lp.y).apply()
                    else context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                }
            }
            return true
        }
    }
}
