package com.fazle.catatotomatis

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor
import java.util.Locale

/** Warna dari desain (Claude Design: CatatOtomatis — Desain UI). */
object C {
    const val BG = 0xFFF4F6F5.toInt()
    const val SURFACE = 0xFFFFFFFF.toInt()
    const val INK = 0xFF10201B.toInt()
    const val MUTED = 0xFF5B6B66.toInt()
    const val MUTED2 = 0xFF4A5753.toInt()
    const val PRIMARY = 0xFF0E7C5A.toInt()
    const val PRIMARY_DARK = 0xFF0A5C43.toInt()
    const val PRIMARY_SOFT = 0xFFE3F2EC.toInt()
    const val HERO = 0xFF0B3D2E.toInt()
    const val HERO_TEXT = 0xFFCFE8DD.toInt()
    const val MINT = 0xFF7FE0B8.toInt()
    const val BORDER = 0xFFE3E8E6.toInt()
    const val DIVIDER = 0xFFEEF1F0.toInt()
    const val FIELD = 0xFFCFD8D4.toInt()
    const val CHIP_BG = 0xFFF0F3F2.toInt()
    const val WARN_BG = 0xFFFEF3E2.toInt()
    const val WARN_FG = 0xFF7A3E06.toInt()
    const val WARN_ICON = 0xFFFBDDB0.toInt()
    const val AMBER = 0xFFB45309.toInt()
    const val AMBER_BAR = 0xFFD97706.toInt()
    const val DANGER = 0xFFB42318.toInt()
    const val DANGER_SOFT = 0xFFFDECEA.toInt()
    const val CORAL = 0xFFF87171.toInt()
}

data class CatStyle(val ini: String, val bg: Int, val fg: Int)

object Style {
    fun cat(name: String?): CatStyle = when (name?.lowercase()) {
        "makan" -> CatStyle("Mk", 0xFFFDEBD8.toInt(), 0xFF9A4A08.toInt())
        "transport" -> CatStyle("Tr", 0xFFECE6FA.toInt(), 0xFF5B3BA6.toInt())
        "belanja" -> CatStyle("Bl", 0xFFE0ECFB.toInt(), 0xFF1D4F91.toInt())
        "tagihan" -> CatStyle("Tg", 0xFFFBF1C9.toInt(), 0xFF7A5A00.toInt())
        "pemasukan" -> CatStyle("In", C.PRIMARY_SOFT, C.PRIMARY_DARK)
        else -> CatStyle((name ?: "?").take(2).replaceFirstChar { it.uppercase() }, 0xFFECEFEE.toInt(), C.MUTED2)
    }

    fun title(name: String?): String = name?.replaceFirstChar { it.uppercase() } ?: "Tanpa kategori"
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density + 0.5f).toInt()

fun font(weight: Int): Typeface = Typeface.create(Typeface.SANS_SERIF, weight, false)

fun Context.round(color: Int, radiusDp: Number, strokeColor: Int = 0, strokeDp: Number = 1, dashed: Boolean = false): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
        if (strokeColor != 0) {
            if (dashed) setStroke(dp(strokeDp), strokeColor, dp(6).toFloat(), dp(4).toFloat()) else setStroke(dp(strokeDp), strokeColor)
        }
    }

fun Context.ripple(content: Drawable?, radiusDp: Number, light: Boolean = false): RippleDrawable =
    RippleDrawable(ColorStateList.valueOf(if (light) 0x33FFFFFF else 0x1A10201B), content, round(0xFF000000.toInt(), radiusDp))

private val LOCALE_ID = Locale("in", "ID")

/** Tanggal/bulan dalam bahasa Indonesia, mis. "EEEE, d MMM" -> "Jumat, 25 Des". */
fun TemporalAccessor.fmt(pattern: String): String = DateTimeFormatter.ofPattern(pattern, LOCALE_ID).format(this)

fun <T : View> T.onTap(radiusDp: Number = 12, light: Boolean = false, action: () -> Unit): T {
    background = context.ripple(background, radiusDp, light)
    isClickable = true
    isFocusable = true
    setOnClickListener { action() }
    return this
}

/** LayoutParams untuk anak LinearLayout (ukuran dalam px, atau MATCH/WRAP). */
fun <T : View> T.lp(
    w: Int = MATCH, h: Int = WRAP, weight: Float = 0f, gravity: Int = -1,
    l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0,
): T {
    layoutParams = LinearLayout.LayoutParams(w, h, weight).apply {
        this.gravity = gravity
        setMargins(l, t, r, b)
    }
    return this
}

fun <T : View> T.flp(w: Int = MATCH, h: Int = WRAP, gravity: Int = Gravity.NO_GRAVITY, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): T {
    layoutParams = FrameLayout.LayoutParams(w, h, gravity).apply { setMargins(l, t, r, b) }
    return this
}

fun Context.spacer(gapDp: Number): GradientDrawable = GradientDrawable().apply { setSize(dp(gapDp), dp(gapDp)); setColor(0) }

fun Context.vbox(gapDp: Number = 0, block: LinearLayout.() -> Unit = {}): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    if (gapDp.toFloat() > 0) { dividerDrawable = spacer(gapDp); showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE }
    block()
}

fun Context.hbox(gapDp: Number = 0, gravity: Int = Gravity.CENTER_VERTICAL, block: LinearLayout.() -> Unit = {}): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    this.gravity = gravity
    if (gapDp.toFloat() > 0) { dividerDrawable = spacer(gapDp); showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE }
    block()
}

fun View.pad(l: Number, t: Number = l, r: Number = l, b: Number = t): View {
    val c = context
    setPadding(c.dp(l), c.dp(t), c.dp(r), c.dp(b))
    return this
}

fun Context.text(s: CharSequence, size: Float = 14f, weight: Int = 400, color: Int = C.INK, lines: Int = 0): TextView = TextView(this).apply {
    text = s
    textSize = size
    typeface = font(weight)
    setTextColor(color)
    includeFontPadding = false
    setLineSpacing(dp(2).toFloat(), 1.15f)
    if (lines > 0) { maxLines = lines; ellipsize = TextUtils.TruncateAt.END }
}

fun Context.icon(res: Int, color: Int, sizeDp: Int = 22): ImageView = ImageView(this).apply {
    setImageResource(res)
    imageTintList = ColorStateList.valueOf(color)
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    lp(dp(sizeDp), dp(sizeDp))
}

/** Tombol ikon 44dp dengan label aksesibilitas. */
fun Context.iconButton(res: Int, desc: String, color: Int = C.INK, action: () -> Unit): FrameLayout = FrameLayout(this).apply {
    contentDescription = desc
    addView(icon(res, color, 22).flp(dp(22), dp(22), Gravity.CENTER))
    onTap(22) { action() }
    lp(dp(44), dp(44))
}

fun Context.card(padDp: Number = 16, radiusDp: Number = 20, color: Int = C.SURFACE, gapDp: Number = 0, block: LinearLayout.() -> Unit = {}): LinearLayout =
    vbox(gapDp) {
        background = round(color, radiusDp)
        pad(padDp)
        block()
    }

enum class Btn { PRIMARY, SECONDARY, SOFT, GHOST, DANGER, DASHED }

fun Context.button(label: String, kind: Btn = Btn.PRIMARY, iconRes: Int = 0, heightDp: Int = 48, action: () -> Unit): LinearLayout {
    val (bg, fg) = when (kind) {
        Btn.PRIMARY -> round(C.PRIMARY, 14) to C.SURFACE
        Btn.SECONDARY -> round(C.SURFACE, 14, C.FIELD, 1) to C.INK
        Btn.SOFT -> round(C.PRIMARY_SOFT, 14) to C.PRIMARY_DARK
        Btn.GHOST -> round(0, 14) to C.PRIMARY
        Btn.DANGER -> round(0, 14) to C.DANGER
        Btn.DASHED -> round(0, 16, 0xFF9FB3AB.toInt(), 1.5, dashed = true) to C.PRIMARY_DARK
    }
    return hbox(8, Gravity.CENTER) {
        background = bg
        if (iconRes != 0) addView(icon(iconRes, fg, 18))
        addView(text(label, 15f, 700, fg).apply { gravity = Gravity.CENTER })
        pad(16, 0)
        onTap(14, light = kind == Btn.PRIMARY) { action() }
        lp(MATCH, dp(heightDp))
    }
}

fun Context.chip(label: String, selected: Boolean, action: () -> Unit): TextView = text(label, 13f, 600).apply {
    gravity = Gravity.CENTER
    pad(14, 0)
    styleChip(this, selected)
    onTap(19) { action() }
    lp(WRAP, dp(38))
}

fun Context.styleChip(tv: TextView, selected: Boolean) {
    val bg = if (selected) round(C.PRIMARY_SOFT, 19, C.PRIMARY, 1.5) else round(C.SURFACE, 19, C.BORDER, 1.5)
    tv.background = ripple(bg, 19)
    tv.setTextColor(if (selected) C.PRIMARY_DARK else C.INK)
    tv.isSelected = selected
}

fun Context.pill(label: String, bg: Int, fg: Int): TextView = text(label, 12f, 700, fg).apply {
    background = round(bg, 999)
    pad(9, 4)
    lp(WRAP, WRAP)
}

fun Context.badge(ini: String, bg: Int, fg: Int, sizeDp: Int = 40, radiusDp: Number = sizeDp / 2f): TextView = text(ini, 13f, 800, fg).apply {
    gravity = Gravity.CENTER
    background = round(bg, radiusDp)
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    lp(dp(sizeDp), dp(sizeDp))
}

fun Context.switchView(on: Boolean, desc: String, onChange: (Boolean) -> Unit): Switch = Switch(this).apply {
    isChecked = on
    contentDescription = desc
    val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
    thumbTintList = ColorStateList(states, intArrayOf(C.SURFACE, C.SURFACE))
    trackTintList = ColorStateList(states, intArrayOf(C.PRIMARY, 0xFFC5CFCB.toInt()))
    setOnCheckedChangeListener { _, v -> onChange(v) }
    minimumHeight = dp(44)
    lp(WRAP, dp(44))
}

/** Kolom isian satu baris. */
fun Context.input(hint: String, value: String = ""): EditText = EditText(this).apply {
    setText(value)
    this.hint = hint
    contentDescription = hint
    textSize = 15f
    typeface = font(400)
    setTextColor(C.INK)
    setHintTextColor(C.MUTED)
    background = round(C.SURFACE, 14, C.FIELD, 1)
    pad(14, 0)
    isSingleLine = true
}

/** Kolom isian dengan label terlihat. */
fun Context.field(label: String, value: String = "", hint: String = "", numeric: Boolean = false): Pair<LinearLayout, EditText> {
    val edit = input(hint, value).apply {
        contentDescription = label
        inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        lp(MATCH, dp(48))
    }
    val box = vbox(6) {
        addView(text(label, 13f, 600))
        addView(edit)
    }
    return box to edit
}

/** Bar progres sederhana (0..1). */
fun Context.bar(fraction: Float, fill: Int, track: Int, heightDp: Int): LinearLayout = LinearLayout(this).apply {
    val f = fraction.coerceIn(0f, 1f)
    background = round(track, heightDp / 2f)
    clipToOutline = true
    if (f > 0f) addView(View(context).apply { background = round(fill, heightDp / 2f) }.lp(0, MATCH, f))
    if (f < 1f) addView(View(context).lp(0, MATCH, 1f - f))
    lp(MATCH, dp(heightDp))
}

fun Context.divider(): View = View(this).apply { setBackgroundColor(C.DIVIDER) }.lp(MATCH, dp(1))

/** Cincin persentase untuk layar Anggaran. */
class RingView(ctx: Context, private val fraction: Float, private val color: Int, private val track: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    override fun onDraw(c: Canvas) {
        val s = minOf(width, height).toFloat()
        val sw = s * 0.13f
        p.strokeWidth = sw
        val r = RectF(sw / 2, sw / 2, s - sw / 2, s - sw / 2)
        p.color = track
        c.drawArc(r, 0f, 360f, false, p)
        if (fraction > 0f) {
            p.color = color
            c.drawArc(r, -90f, 360f * fraction.coerceAtMost(1f), false, p)
        }
    }
}
