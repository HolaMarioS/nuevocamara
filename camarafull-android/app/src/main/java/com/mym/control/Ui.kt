package com.mym.control

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

object Palette {
    val BG = Color.parseColor("#F4F8F7")
    val CARD = Color.parseColor("#FFFFFF")
    val INK = Color.parseColor("#102A33")
    val MUTED = Color.parseColor("#587078")
    val LINE = Color.parseColor("#D8E5E2")
    val ACCENT = Color.parseColor("#0F8F83")
    val ACCENT_DARK = Color.parseColor("#0B5C6B")
    val HEADER_DARK = Color.parseColor("#0B1F2A")
    val HEADER = Color.parseColor("#0B5C6B")
    val OK = Color.parseColor("#0B7A45")
    val OK_BG = Color.parseColor("#DCF7E8")
    val WARN = Color.parseColor("#8A4B00")
    val WARN_BG = Color.parseColor("#FFF2D9")
    val BAD = Color.parseColor("#A12B2B")
    val BAD_BG = Color.parseColor("#FDE2E2")
    val NEUTRAL = Color.parseColor("#455E66")
    val NEUTRAL_BG = Color.parseColor("#EEF3F4")
    val FIELD_BG = Color.parseColor("#F7FBFA")
}

object Ui {
    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun rounded(color: Int, radiusDp: Int, ctx: Context, strokeColor: Int? = null, strokeDp: Int = 1): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = dp(ctx, radiusDp).toFloat()
        d.setColor(color)
        if (strokeColor != null) d.setStroke(dp(ctx, strokeDp), strokeColor)
        return d
    }

    fun card(ctx: Context): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        l.background = rounded(Palette.CARD, 16, ctx, Palette.LINE)
        l.setPadding(dp(ctx, 16), dp(ctx, 16), dp(ctx, 16), dp(ctx, 16))
        l.elevation = dp(ctx, 1).toFloat()
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = dp(ctx, 14)
        l.layoutParams = lp
        return l
    }

    fun title(ctx: Context, text: String): TextView {
        val tv = TextView(ctx)
        tv.text = text
        tv.textSize = 17f
        tv.setTextColor(Palette.ACCENT_DARK)
        tv.setTypeface(Typeface.DEFAULT_BOLD)
        tv.setPadding(0, 0, 0, dp(ctx, 10))
        return tv
    }

    fun label(ctx: Context, text: String, size: Float = 12f, color: Int = Palette.MUTED): TextView {
        val tv = TextView(ctx)
        tv.text = text
        tv.textSize = size
        tv.setTextColor(color)
        tv.setLineSpacing(0f, 1.1f)
        return tv
    }

    fun value(ctx: Context, text: String, size: Float = 14f): TextView {
        return label(ctx, text, size, Palette.INK)
    }

    fun edit(ctx: Context, hint: String, value: String, numeric: Boolean = false): EditText {
        val et = EditText(ctx)
        et.hint = hint
        et.setText(value)
        et.textSize = 14f
        et.setTextColor(Palette.INK)
        et.setHintTextColor(Palette.MUTED)
        et.setSingleLine(true)
        et.background = rounded(Palette.FIELD_BG, 10, ctx, Palette.LINE)
        et.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
        if (numeric) et.inputType = InputType.TYPE_CLASS_NUMBER else et.inputType = InputType.TYPE_CLASS_TEXT
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(ctx, 5)
        lp.bottomMargin = dp(ctx, 6)
        et.layoutParams = lp
        return et
    }

    fun fieldRow(ctx: Context, parent: LinearLayout, label: String, edit: EditText) {
        parent.addView(label(ctx, label, 11f, Palette.MUTED))
        parent.addView(edit)
    }

    fun button(ctx: Context, text: String, primary: Boolean = false, small: Boolean = false): Button {
        val b = Button(ctx)
        b.text = text
        b.isAllCaps = false
        b.textSize = if (small) 12f else 14f
        b.setTextColor(if (primary) Color.WHITE else Palette.ACCENT_DARK)
        b.setTypeface(Typeface.DEFAULT_BOLD)
        b.background = if (primary) rounded(Palette.ACCENT, 12, ctx) else rounded(Palette.CARD, 12, ctx, Palette.ACCENT, 1)
        b.minHeight = 0
        b.minWidth = 0
        b.setPadding(dp(ctx, 14), if (small) dp(ctx, 7) else dp(ctx, 11), dp(ctx, 14), if (small) dp(ctx, 7) else dp(ctx, 11))
        b.stateListAnimator = null
        return b
    }

    fun row(ctx: Context, weightSum: Float = 0f): LinearLayout {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        if (weightSum > 0f) row.weightSum = weightSum
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(ctx, 4)
        row.layoutParams = lp
        return row
    }

    fun rowButton(ctx: Context, text: String, primary: Boolean = false, weight: Float = 1f): Button {
        val b = button(ctx, text, primary)
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        lp.setMargins(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3))
        b.layoutParams = lp
        return b
    }

    fun pill(ctx: Context, text: String, fg: Int, bg: Int): TextView {
        val tv = TextView(ctx)
        tv.text = text
        tv.textSize = 12f
        tv.setTextColor(fg)
        tv.setTypeface(Typeface.DEFAULT_BOLD)
        tv.background = rounded(bg, 999, ctx)
        tv.setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 12), dp(ctx, 5))
        return tv
    }

    fun divider(ctx: Context): View {
        val v = View(ctx)
        v.setBackgroundColor(Palette.LINE)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 1))
        lp.topMargin = dp(ctx, 10)
        lp.bottomMargin = dp(ctx, 10)
        v.layoutParams = lp
        return v
    }
}
