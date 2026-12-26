package com.nbmfa.authenticator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode { System, Light, Dark }

/**
 * 界面取色的唯一入口。`object C` 保持不动，继续做「深色默认实现」，
 * 同时也是深色 Palette 的数据源；亮色只在下面这一处定义。
 */
data class Palette(
    val light: Boolean,
    val bg: Color,
    val card: Color,
    val cardRim: Color,
    val t1: Color,
    val t2: Color,
    val t3: Color,
    val brass: Color,
    val hair: Color,
    val danger: Color,
    val ink: Color,
    /** 主按钮填充色 */
    val btn: Color,
    /** 输入框填充色 */
    val field: Color,
    /** 弹窗容器色 */
    val menu: Color,
    /** 没有真实模糊时的卡片兜底色 */
    val fallback: Color,
    val ripple: Color,
)

val DarkPalette = Palette(
    light = false,
    bg = C.bg,
    card = C.card,
    cardRim = C.cardRim,
    t1 = C.t1,
    t2 = C.t2,
    t3 = C.t3,
    brass = C.brass,
    hair = C.hair,
    danger = C.danger,
    ink = C.ink,
    btn = C.t1,
    field = Color(0x14FFFFFF),
    menu = Color(0xFF161B26),
    fallback = C.fallback,
    ripple = Color(0x1FEEF0F5),
)

/** 暖纸底：偏暖的米白 + 铜色压深，避免亮色下铜色糊在背景上。 */
val LightPalette = Palette(
    light = true,
    bg = Color(0xFFF4F2ED),
    card = Color(0x9EFFFFFF),
    cardRim = Color(0x00FFFFFF),
    t1 = Color(0xFF1B1E25),
    t2 = Color(0xFF4E545F),
    t3 = Color(0xFF626875),
    brass = Color(0xFF845C1B),
    hair = Color(0x241B1E25),
    danger = Color(0xFFA63A2E),
    ink = Color(0xFFFDFCFA),
    btn = Color(0xFF1C1F26),
    field = Color(0xA6FFFFFF),
    menu = Color(0xFFFDFBF7),
    fallback = Color(0xF0FBFAF8),
    ripple = Color(0x141B1E25),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun palette(): Palette = LocalPalette.current