package com.nbmfa.authenticator

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.rememberHazeState

object C {
    val bg = Color(0xFF090C12)
    val t1 = Color(0xFFEEF0F5)
    val t2 = Color(0xFFA3A9B8)
    val t3 = Color(0xFF8A92A6)
    val brass = Color(0xFFD9A55A)
    val hair = Color(0x24EEF0F5)
    val danger = Color(0xFFE08A80)
    val ink = Color(0xFF0C0F15)
    val card = Color(0x99101520)
    val cardRim = Color(0x14FFFFFF)
    val fallback = Color(0xCC141926)
}

val Mono = FontFamily.Monospace
val LocalHaze = compositionLocalOf<HazeState?> { null }

/** 只有浮在滚动内容之上的表面（BottomBar / Toast）才用毛玻璃。 */
fun hazeStyle(p: Palette): HazeStyle = if (p.light) {
    HazeStyle(
        backgroundColor = Color(0x8CFFFFFF),
        tint = HazeTint(Color(0x14FFFFFF)),
        blurRadius = 20.dp,
        fallbackTint = HazeTint(p.fallback),
    )
} else {
    HazeStyle(
        backgroundColor = Color(0x66101520),
        tint = HazeTint(Color(0x0FFFFFFF)),
        blurRadius = 20.dp,
        fallbackTint = HazeTint(p.fallback),
    )
}

@Composable
fun Ico(@DrawableRes id: Int, tint: Color = palette().t2, size: Dp = 18.dp) {
    Icon(painterResource(id), contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

/**
 * 普通卡片：静态半透明填充 + 顶部高光。
 * blur = true：真正浮在滚动内容之上时（BottomBar / Toast）用 hazeEffect 模糊身后的内容。
 * rim / bloom 是「复制闪光」用的绘制期状态：只有取值时才读快照，不在组合体里读，所以不会触发重组。
 */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    blur: Boolean = false,
    rim: (() -> Color)? = null,
    bloom: () -> Float = { 0f },
    content: @Composable BoxScope.() -> Unit,
) {
    val p = palette()
    val rimColor = rim ?: { p.hair }
    val shape = RoundedCornerShape(radius)
    val haze = LocalHaze.current
    val base = modifier.clip(shape)
    val m = when {
        blur && haze != null -> base.hazeEffect(state = haze, style = hazeStyle(p)).border(1.dp, p.hair, shape)
        blur -> base.background(p.fallback).border(1.dp, p.hair, shape)
        else -> base
            .background(p.card)
            .background(Brush.verticalGradient(listOf(p.cardRim, Color(0x00FFFFFF))))
            .drawWithCache {
                val px = 1.dp.toPx()
                val cr = CornerRadius(radius.toPx())
                val full = Size(size.width, size.height)
                val rimSize = Size(size.width - px, size.height - px)
                val rimTopLeft = Offset(px / 2f, px / 2f)
                // 三层同尺寸描边叠出铜色光晕，clip(shape) 已经把它裁在卡内，不需要 Modifier.blur
                val halo = listOf(
                    0.10f to Stroke(4.dp.toPx()),
                    0.06f to Stroke(8.dp.toPx()),
                    0.03f to Stroke(14.dp.toPx()),
                )
                onDrawBehind {
                    val b = bloom()
                    if (b > 0.001f) {
                        halo.forEach { (alpha, stroke) ->
                            drawRoundRect(p.brass.copy(alpha = alpha * b), Offset.Zero, full, cr, style = stroke)
                        }
                    }
                    drawRoundRect(rimColor(), rimTopLeft, rimSize, cr, style = Stroke(px))
                }
            }
    }
    Box(m, content = content)
}

@Composable
fun AmbientLight(modifier: Modifier = Modifier) {
    val p = palette()
    // 深色：左上冷蓝 + 右下暖铜。亮色：同一位置压得更淡，避免在纸底上糊成一片灰。
    val cool = if (p.light) Color(0xFF4F6C93) else Color(0xFF4A6896)
    val coolStops = if (p.light) listOf(0x33, 0x14, 0x00) else listOf(0x66, 0x33, 0x00)
    val coolRadius = if (p.light) 1.35f else 1.1f
    val warm = Color(0xFFB07C3E)
    val warmStops = if (p.light) listOf(0x2E, 0x12, 0x00) else listOf(0x6B, 0x2E, 0x00)
    val warmRadius = if (p.light) 1.45f else 1.2f
    Canvas(modifier) {
        drawRect(
            Brush.radialGradient(
                0f to cool.copy(alpha = coolStops[0] / 255f),
                0.55f to cool.copy(alpha = coolStops[1] / 255f),
                1f to cool.copy(alpha = coolStops[2] / 255f),
                center = Offset(0f, 0f), radius = size.width * coolRadius,
            )
        )
        drawRect(
            Brush.radialGradient(
                0f to warm.copy(alpha = warmStops[0] / 255f),
                0.5f to warm.copy(alpha = warmStops[1] / 255f),
                1f to warm.copy(alpha = warmStops[2] / 255f),
                center = Offset(size.width, size.height), radius = size.width * warmRadius,
            )
        )
    }
}

/**
 * HazeState 始终 remember，只通过 LocalHaze 决定这一屏是否参与模糊，
 * 这样切 tab 时不会因为分支切换而重建整棵子树。
 */
@Composable
fun Page(haze: Boolean = true, content: @Composable () -> Unit) {
    val state = rememberHazeState()
    Box(Modifier.fillMaxSize().background(palette().bg)) {
        AmbientLight(Modifier.matchParentSize())
        CompositionLocalProvider(LocalHaze provides if (haze) state else null) { content() }
    }
}

@Composable
fun PageHeader(title: String, subtitle: String = "", onBack: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val p = palette()
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Ico(R.drawable.ic_chevron, p.t2) }
        }
        Column(Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp)) {
            Text(title, color = p.t1, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 32.sp)
            if (subtitle.isNotEmpty()) Text(subtitle, color = p.t2, fontSize = 13.sp, lineHeight = 20.sp)
        }
        trailing?.invoke()
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val p = palette()
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) p.btn else p.btn.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
}

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    secure: Boolean = false,
    mono: Boolean = false,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null,
    autoCorrect: Boolean = true,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    labelAction: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val p = palette()
    val borderColor by animateColorAsState(
        when {
            error != null -> p.danger.copy(alpha = 0.6f)
            focused -> p.brass.copy(alpha = 0.55f)
            else -> p.hair
        },
        animationSpec = tween(150),
        label = "fieldBorder",
    )
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = p.t3, fontSize = 12.sp)
            if (labelAction != null) {
                Spacer(Modifier.weight(1f))
                labelAction()
            }
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = TextStyle(
                color = p.t1, fontSize = 15.sp,
                fontFamily = if (mono) Mono else FontFamily.Default,
            ),
            cursorBrush = SolidColor(p.brass),
            visualTransformation = if (secure) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                capitalization = capitalization,
                autoCorrectEnabled = autoCorrect,
            ),
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth()
                        .height(if (singleLine) 48.dp else 88.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.field)
                        .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = p.t3, fontSize = 15.sp, modifier = Modifier.padding(top = if (singleLine) 0.dp else 12.dp))
                    }
                    Box(Modifier.padding(top = if (singleLine) 0.dp else 12.dp)) { inner() }
                }
            },
        )
        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
        ) {
            Text(
                error.orEmpty(),
                color = p.danger,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp),
            )
        }
    }
}

/**
 * 多行文本框：和 Field 同一套外框语言，但不做实时校验，超出高度时内部滚动。
 */
@Composable
fun TextArea(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    minHeight: Dp = 168.dp,
    maxHeight: Dp = 260.dp,
    labelAction: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val p = palette()
    val borderColor by animateColorAsState(
        if (focused) p.brass.copy(alpha = 0.55f) else p.hair,
        animationSpec = tween(150),
        label = "textAreaBorder",
    )
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = p.t3, fontSize = 12.sp)
            if (labelAction != null) {
                Spacer(Modifier.weight(1f))
                labelAction()
            }
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = TextStyle(
                color = p.t1,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                fontFamily = Mono,
            ),
            cursorBrush = SolidColor(p.brass),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Default,
            ),
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = minHeight, max = maxHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(p.field)
                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            color = p.t3,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            fontFamily = Mono,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

/**
 * danger = true 时才把标题染成危险色。不要靠颜色相等来判断：
 * Palette 换了之后 `tint == 某常量颜色` 会恒不成立，删除行就会退化成普通行。
 */
@Composable
fun RowItem(
    @DrawableRes icon: Int,
    title: String,
    sub: String,
    badge: String? = null,
    tint: Color = palette().t2,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val p = palette()
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(icon, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (danger) p.danger else p.t1, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
            Text(sub, color = p.t3, fontSize = 13.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (badge != null) Text(badge, color = p.brass, fontSize = 12.sp)
        Spacer(Modifier.width(6.dp))
        Ico(R.drawable.ic_chevron, p.t3)
    }
}

@Composable
fun Toast(text: String?) {
    // 退场动画期间还需要一段文案，所以留一份最后一次显示的内容
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    val p = palette()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = text != null,
            enter = fadeIn(tween(160)) + slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 3 },
            exit = fadeOut(tween(120)),
            modifier = Modifier.navigationBarsPadding().padding(bottom = 88.dp),
        ) {
            Glass(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                radius = 16.dp,
                blur = true,
            ) {
                Text(last, color = p.t1, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

fun formatCode(code: String): String = code.chunked(3).joinToString(" ")
