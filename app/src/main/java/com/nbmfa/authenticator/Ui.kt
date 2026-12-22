package com.nbmfa.authenticator

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

object C {
    val bg = Color(0xFF090C12)
    val t1 = Color(0xFFEEF0F5)
    val t2 = Color(0xFFA3A9B8)
    val t3 = Color(0xFF7A8296)
    val brass = Color(0xFFD9A55A)
    val hair = Color(0x1AEEF0F5)
    val danger = Color(0xFFE08A80)
    val ink = Color(0xFF0C0F15)
}

val Mono = FontFamily.Monospace
val LocalHaze = compositionLocalOf<HazeState?> { null }

@Composable
fun Ico(@DrawableRes id: Int, tint: Color = C.t2, size: Dp = 18.dp) {
    Icon(painterResource(id), contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

@Composable
fun Glass(modifier: Modifier = Modifier, radius: Dp = 24.dp, content: @Composable BoxScope.() -> Unit) {
    val haze = LocalHaze.current
    val shape = RoundedCornerShape(radius)
    val style = remember {
        HazeStyle(
            backgroundColor = Color(0x66101520),
            tint = HazeTint(Color(0x0FFFFFFF)),
            blurRadius = 20.dp,
            fallbackTint = HazeTint(Color(0xCC141926)),
        )
    }
    val base = modifier.clip(shape)
    val m = if (haze != null) {
        base
            .hazeEffect(state = haze, style = style)
            .border(1.dp, C.hair, shape)
    } else {
        base
            .background(Color(0xCC141926))
            .border(1.dp, C.hair, shape)
    }
    Box(m, content = content)
}

@Composable
fun AmbientLight(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(
            Brush.radialGradient(
                0f to Color(0x9E4A6896), 0.55f to Color(0x334A6896), 1f to Color(0x004A6896),
                center = Offset(0f, 0f), radius = size.width * 1.1f,
            )
        )
        drawRect(
            Brush.radialGradient(
                0f to Color(0x6BB07C3E), 0.5f to Color(0x2EB07C3E), 1f to Color(0x00B07C3E),
                center = Offset(size.width, size.height), radius = size.width * 1.2f,
            )
        )
    }
}

@Composable
fun Page(haze: Boolean = true, content: @Composable () -> Unit) {
    if (!haze) {
        CompositionLocalProvider(LocalHaze provides null) {
            Box(Modifier.fillMaxSize().background(C.bg)) {
                AmbientLight(Modifier.matchParentSize())
                content()
            }
        }
        return
    }
    val state = rememberHazeState()
    Box(Modifier.fillMaxSize().background(C.bg)) {
        AmbientLight(Modifier.matchParentSize().hazeSource(state))
        CompositionLocalProvider(LocalHaze provides state) { content() }
    }
}

@Composable
fun PageHeader(title: String, subtitle: String = "", onBack: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Ico(R.drawable.ic_chevron, C.t2) }
            Spacer(Modifier.width(4.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = C.t1, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 32.sp)
            if (subtitle.isNotEmpty()) Text(subtitle, color = C.t2, fontSize = 13.sp, lineHeight = 20.sp)
        }
        trailing?.invoke()
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) C.t1 else C.t1.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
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
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = C.t3, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = TextStyle(
                color = C.t1, fontSize = 15.sp,
                fontFamily = if (mono) Mono else FontFamily.Default,
            ),
            cursorBrush = SolidColor(C.brass),
            visualTransformation = if (secure) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth()
                        .height(if (singleLine) 48.dp else 88.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x14FFFFFF))
                        .border(1.dp, C.hair, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = C.t3, fontSize = 15.sp, modifier = Modifier.padding(top = if (singleLine) 0.dp else 12.dp))
                    }
                    Box(Modifier.padding(top = if (singleLine) 0.dp else 12.dp)) { inner() }
                }
            },
        )
    }
}

@Composable
fun RowItem(
    @DrawableRes icon: Int,
    title: String,
    sub: String,
    badge: String? = null,
    tint: Color = C.t2,
    onClick: () -> Unit,
) {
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
            Text(title, color = if (tint == C.danger) C.danger else C.t1, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
            Text(sub, color = C.t3, fontSize = 13.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (badge != null) Text(badge, color = C.brass, fontSize = 12.sp)
        Spacer(Modifier.width(6.dp))
        Ico(R.drawable.ic_chevron, C.t3)
    }
}

@Composable
fun Toast(text: String?) {
    if (text == null) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Glass(Modifier.padding(bottom = 100.dp), radius = 16.dp) {
            Text(text, color = C.t1, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

fun formatCode(code: String): String = code.chunked(3).joinToString(" ")
