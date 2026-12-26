package com.nbmfa.authenticator

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
/**
 * 明暗切换的过渡：逐 token 做颜色插值，而不是用 Crossfade 把整棵树重建。
 * Crossfade 会丢弃 App() 里的 remember（解锁状态、账户、路由栈），导致每次切主题都要重新解锁一次。
 * 统一同一个 spec、同时起跑，避免「半深半浅」的错峰脏状态。
 */
@Composable
fun animatedPalette(target: Palette): Palette {
    val spec = tween<Color>(durationMillis = 300, easing = FastOutSlowInEasing)
    return Palette(
        light = target.light,
        bg = animColor(target.bg, spec),
        card = animColor(target.card, spec),
        cardRim = animColor(target.cardRim, spec),
        t1 = animColor(target.t1, spec),
        t2 = animColor(target.t2, spec),
        t3 = animColor(target.t3, spec),
        brass = animColor(target.brass, spec),
        hair = animColor(target.hair, spec),
        danger = animColor(target.danger, spec),
        ink = animColor(target.ink, spec),
        btn = animColor(target.btn, spec),
        field = animColor(target.field, spec),
        menu = animColor(target.menu, spec),
        fallback = animColor(target.fallback, spec),
        ripple = animColor(target.ripple, spec),
    )
}

@Composable
private fun animColor(target: Color, spec: androidx.compose.animation.core.FiniteAnimationSpec<Color>): Color =
    animateColorAsState(target, spec, label = "palette").value
