package com.mym.control

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Circular virtual joystick for continuous PTZ (left side of the fullscreen viewer). */
class JoystickView(context: Context) : View(context) {
    var onDirection: ((String?) -> Unit)? = null
    private var currentDirection: String? = null
    private val density = resources.displayMetrics.density
    private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#660B1F2A")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAE6FFFB")
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60F8F83")
        style = Paint.Style.FILL
    }
    private val knobBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private var knobX = 0f
    private var knobY = 0f
    private var active = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (150 * density).toInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - 4f * density
        canvas.drawCircle(cx, cy, radius, outerPaint)
        canvas.drawCircle(cx, cy, radius, borderPaint)
        canvas.drawLine(cx - radius * 0.55f, cy, cx + radius * 0.55f, cy, crossPaint)
        canvas.drawLine(cx, cy - radius * 0.55f, cx, cy + radius * 0.55f, crossPaint)
        val knobR = radius * 0.34f
        val kx = cx + knobX.coerceIn(-radius + knobR, radius - knobR)
        val ky = cy + knobY.coerceIn(-radius + knobR, radius - knobR)
        canvas.drawCircle(kx, ky, knobR, knobPaint)
        canvas.drawCircle(kx, ky, knobR, knobBorderPaint)
        // Small arrows
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCFFFFFF")
            style = Paint.Style.FILL
        }
        val t = 6f * density
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(cx, cy - radius * 0.78f); lineTo(cx - t, cy - radius * 0.62f); lineTo(cx + t, cy - radius * 0.62f); close()
        }, arrowPaint)
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(cx, cy + radius * 0.78f); lineTo(cx - t, cy + radius * 0.62f); lineTo(cx + t, cy + radius * 0.62f); close()
        }, arrowPaint)
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(cx - radius * 0.78f, cy); lineTo(cx - radius * 0.62f, cy - t); lineTo(cx - radius * 0.62f, cy + t); close()
        }, arrowPaint)
        canvas.drawPath(android.graphics.Path().apply {
            moveTo(cx + radius * 0.78f, cy); lineTo(cx + radius * 0.62f, cy - t); lineTo(cx + radius * 0.62f, cy + t); close()
        }, arrowPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - 4f * density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                active = true
                parent?.requestDisallowInterceptTouchEvent(true)
                handleMove(event.x - cx, event.y - cy, radius)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (active) handleMove(event.x - cx, event.y - cy, radius)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                active = false
                resetInternal()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleMove(dx: Float, dy: Float, radius: Float) {
        val len = sqrt(dx * dx + dy * dy)
        val clamped = if (len > radius * 0.66f) radius * 0.66f else len
        val scale = if (len > 0.0001f) clamped / len else 0f
        knobX = dx * scale
        knobY = dy * scale
        val nx = if (radius > 0) dx / radius else 0f
        val ny = if (radius > 0) dy / radius else 0f
        val dir = directionFor(nx, ny)
        if (dir != currentDirection) {
            currentDirection = dir
            onDirection?.invoke(dir)
        }
        invalidate()
    }

    private fun directionFor(nx: Float, ny: Float): String? {
        val dead = 0.24f
        val horiz = when {
            nx < -dead -> "left"
            nx > dead -> "right"
            else -> null
        }
        val vert = when {
            ny < -dead -> "up"
            ny > dead -> "down"
            else -> null
        }
        if (horiz == null && vert == null) return null
        return when {
            horiz == "left" && vert == "up" -> "left_up"
            horiz == "left" && vert == "down" -> "left_down"
            horiz == "right" && vert == "up" -> "right_up"
            horiz == "right" && vert == "down" -> "right_down"
            horiz != null -> horiz
            else -> vert
        }
    }

    fun reset() {
        active = false
        resetInternal()
    }

    private fun resetInternal() {
        knobX = 0f
        knobY = 0f
        if (currentDirection != null) {
            currentDirection = null
            onDirection?.invoke(null)
        }
        invalidate()
    }
}

/** Right-side vertical joystick for digital zoom (1.0x .. 3.0x, double tap resets). */
class ZoomJoystickView(context: Context) : View(context) {
    var onZoom: ((Float) -> Unit)? = null
    var zoom: Float = 1f
        private set
    private val density = resources.displayMetrics.density
    private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#660B1F2A")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAE6FFFB")
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66FFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60F8F83")
        style = Paint.Style.FILL
    }
    private val knobBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private var lastTapMs = 0L

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (118 * density).toInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - 4f * density
        canvas.drawCircle(cx, cy, radius, outerPaint)
        canvas.drawCircle(cx, cy, radius, borderPaint)
        val top = cy - radius * 0.62f
        val bottom = cy + radius * 0.62f
        canvas.drawLine(cx, top, cx, bottom, trackPaint)
        val t = 7f * density
        val plus = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCFFFFFF"); style = Paint.Style.FILL
        }
        canvas.drawRect(cx - t, cy - radius * 0.72f - t / 3, cx + t, cy - radius * 0.72f + t / 3, plus)
        canvas.drawRect(cx - t / 3, cy - radius * 0.72f - t, cx + t / 3, cy - radius * 0.72f + t, plus)
        canvas.drawRect(cx - t, cy + radius * 0.72f - t / 3, cx + t, cy + radius * 0.72f + t / 3, plus)
        val frac = ((zoom - 1f) / 2f).coerceIn(0f, 1f)
        val ky = bottom - frac * (bottom - top)
        val knobR = radius * 0.26f
        canvas.drawCircle(cx, ky, knobR, knobPaint)
        canvas.drawCircle(cx, ky, knobR, knobBorderPaint)
        // "Z" mark
        val zp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 13f * density; textAlign = Paint.Align.CENTER; isFakeBoldText = true
        }
        canvas.drawText("Z", cx, ky + 4.5f * density, zp)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cy = height / 2f
        val radius = min(width, height) / 2f - 4f * density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val now = System.currentTimeMillis()
                if (now - lastTapMs < 320) {
                    setZoom(1f)
                    lastTapMs = 0L
                } else {
                    lastTapMs = now
                }
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromY(event.y, cy, radius)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateFromY(event.y, cy, radius)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(event)
    }

    private fun updateFromY(y: Float, cy: Float, radius: Float) {
        val span = radius * 1.24f
        val ny = if (span > 0) ((y - cy) / span).coerceIn(-1f, 1f) else 0f
        // top (-1) => zoom 3x, bottom (+1) => 1x
        setZoom(1f + ((1f - ny) / 2f) * 2f)
    }

    private fun setZoom(value: Float) {
        val z = value.coerceIn(1f, 3f)
        if (kotlin.math.abs(z - zoom) > 0.01f) {
            zoom = z
            onZoom?.invoke(zoom)
            invalidate()
        }
    }

    fun resetZoom() {
        zoom = 1f
        onZoom?.invoke(1f)
        invalidate()
    }
}
