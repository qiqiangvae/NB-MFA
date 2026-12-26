package com.nbmfa.authenticator

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.hazeSource
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 「复制验证码」的纯视觉反馈：900ms 铜色闪光包络 + 倒计时环手绘对勾 + 数字轻微放大。
 * 进度 p: 0→1 线性推进，各元素在自己的时间窗里走钟形包络；p == 1 时全部归零，即静止态。
 */
private object CopyFlash {
    const val Ms = 900
    const val RowMs = 620

    private fun ramp(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f)

    fun bump(p: Float, inFrom: Float, inTo: Float, holdTo: Float, outTo: Float): Float = when {
        p <= inFrom || p >= outTo -> 0f
        p < inTo -> FastOutSlowInEasing.transform(ramp(p, inFrom, inTo))
        p <= holdTo -> 1f
        else -> 1f - FastOutLinearInEasing.transform(ramp(p, holdTo, outTo))
    }

    fun rimT(p: Float) = bump(p, 0f, 0.12f, 0.47f, 1f)
    fun bloomT(p: Float) = bump(p, 0.07f, 0.24f, 0.47f, 0.91f)
    fun pulseT(p: Float) = bump(p, 0.09f, 0.31f, 0.47f, 0.87f)
    fun arcDimT(p: Float) = bump(p, 0.07f, 0.22f, 0.47f, 0.96f)
    fun digitAlpha(p: Float) = 1f - bump(p, 0.07f, 0.22f, 0.69f, 0.91f)

    fun checkTrim(p: Float): Float =
        if (p <= 0.10f) 0f else FastOutSlowInEasing.transform(ramp(p, 0.10f, 0.42f))

    fun checkAlpha(p: Float): Float = when {
        p < 0.10f -> 0f
        p < 0.69f -> 1f
        p < 0.96f -> 1f - ramp(p, 0.69f, 0.96f)
        else -> 0f
    }

    /** 详情页 otpauth 行：铜色洗底，0–110ms 升起、110–380ms 保持、到 620ms 落回 0。 */
    fun rowWashT(p: Float) = bump(p, 0f, 110f / RowMs, 380f / RowMs, 1f)

    /** 详情页 otpauth 行：对勾，60–170ms 淡入、170–420ms 保持、420–600ms 淡出。 */
    fun rowCheckAlpha(p: Float) = bump(p, 60f / RowMs, 170f / RowMs, 420f / RowMs, 600f / RowMs)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    accounts: List<Account>,
    themeMode: ThemeMode,
    onCopy: (String) -> Unit,
    onDetail: (String) -> Unit,
    onScan: () -> Unit,
    onManual: () -> Unit,
    onToggleTheme: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000 - value % 1000 + 20)
        }
    }
    val haze = LocalHaze.current
    val p = palette()
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "验证码",
            "${accounts.size} 个账户",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 主题切换：跟随系统 → 浅色 → 深色 → 跟随系统
                    val next = when (themeMode) {
                        ThemeMode.System -> ThemeMode.Light
                        ThemeMode.Light -> ThemeMode.Dark
                        ThemeMode.Dark -> ThemeMode.System
                    }
                    val icon = when (themeMode) {
                        ThemeMode.System -> R.drawable.ic_theme_auto
                        ThemeMode.Light -> R.drawable.ic_sun
                        ThemeMode.Dark -> R.drawable.ic_moon
                    }
                    Glass(radius = 22.dp) {
                        Box(
                            Modifier.size(44.dp)
                                .semantics {
                                    contentDescription = "切换主题"
                                    stateDescription = when (themeMode) {
                                        ThemeMode.System -> "跟随系统"
                                        ThemeMode.Light -> "浅色"
                                        ThemeMode.Dark -> "深色"
                                    }
                                }
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onToggleTheme()
                                    onMessage(
                                        when (next) {
                                            ThemeMode.System -> "跟随系统"
                                            ThemeMode.Light -> "浅色"
                                            ThemeMode.Dark -> "深色"
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) { Ico(icon, p.t2, 20.dp) }
                    }
                    Glass(radius = 22.dp) {
                        Box(
                            Modifier.size(44.dp)
                                .semantics { contentDescription = "扫码添加" }
                                .clickable(onClick = onScan),
                            contentAlignment = Alignment.Center,
                        ) { Ico(R.drawable.ic_scan, p.t1, 20.dp) }
                    }
                }
            },
        )
        if (accounts.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp).padding(bottom = 110.dp),
                ) {
                    Ico(R.drawable.ic_shield, p.t3, 28.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("还没有账户", color = p.t1, fontSize = 15.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("扫描服务商提供的二维码，或用导入导出页导入备份", color = p.t3, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    PrimaryButton("扫码添加", onClick = onScan)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "手动输入密钥",
                        color = p.brass,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onManual)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = if (haze != null) Modifier.hazeSource(haze) else Modifier,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(accounts, key = { it.id }) { acc ->
                    val st = codeAt(acc, now)
                    val flash = remember(acc.id) { Animatable(1f) }
                    var copyTick by remember(acc.id) { mutableIntStateOf(0) }
                    var copied by remember(acc.id) { mutableStateOf(false) }
                    var menu by remember(acc.id) { mutableStateOf(false) }
                    val haptic = LocalHapticFeedback.current

                    LaunchedEffect(copyTick) {
                        if (copyTick == 0) return@LaunchedEffect
                        flash.snapTo(0f)
                        flash.animateTo(1f, tween(CopyFlash.Ms, easing = LinearEasing))
                        delay(200)
                        copied = false
                    }

                    val copy: () -> Unit = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onCopy(st.code)
                        copied = true
                        copyTick++
                    }

                    // flash.value 只在绘制阶段（graphicsLayer / Canvas / drawWithCache）读，组合体里读会每帧重组
                    Glass(
                        Modifier.fillMaxWidth(),
                        radius = 24.dp,
                        rim = { lerp(p.hair, p.brass.copy(alpha = 0.55f), CopyFlash.rimT(flash.value)) },
                        bloom = { CopyFlash.bloomT(flash.value) },
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f)
                                    .semantics(mergeDescendants = true) {
                                        if (copied) {
                                            liveRegion = LiveRegionMode.Polite
                                            stateDescription = "已复制"
                                        }
                                    }
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClickLabel = "复制验证码",
                                        onLongClickLabel = "查看详情",
                                        onLongClick = { onDetail(acc.id) },
                                        onClick = { copy() },
                                    )
                                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(acc.issuer, color = p.t1, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(acc.account, color = p.t3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    formatCode(st.code),
                                    color = p.t1,
                                    fontSize = 24.sp,
                                    fontFamily = Mono,
                                    letterSpacing = 1.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            val s = 1f + 0.03f * CopyFlash.pulseT(flash.value)
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .semantics { contentDescription = st.code.chunked(1).joinToString(" ") },
                                )
                                Spacer(Modifier.width(10.dp))
                                CountdownRing(st.left, acc.period, 26.dp, copyProgress = { flash.value })
                            }
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).clickable { menu = true },
                                contentAlignment = Alignment.Center,
                            ) { MoreDots() }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("复制", color = p.t1, fontSize = 14.sp) },
                                    onClick = {
                                        menu = false
                                        copy()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("查看详情", color = p.t1, fontSize = 14.sp) },
                                    onClick = {
                                        menu = false
                                        onDetail(acc.id)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreDots(tint: Color = palette().t3) {
    Canvas(Modifier.size(18.dp)) {
        val r = 1.6.dp.toPx()
        val cx = size.width / 2f
        drawCircle(tint, r, Offset(cx, size.height * 0.22f))
        drawCircle(tint, r, Offset(cx, size.height * 0.5f))
        drawCircle(tint, r, Offset(cx, size.height * 0.78f))
    }
}

@Composable
fun CountdownRing(left: Int, period: Int, size: Dp, showText: Boolean = true, copyProgress: () -> Float = { 1f }) {
    val p = palette()
    val diameter = size
    val target = if (period > 0) (left.toFloat() / period).coerceIn(0f, 1f) else 0f
    val sweep by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(1000, easing = LinearEasing),
        label = "ringSweep",
    )
    val color by animateColorAsState(
        if (left <= 5) p.brass else p.t2,
        animationSpec = tween(300),
        label = "ringColor",
    )
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = (diameter * 0.09f).coerceAtLeast(1.5.dp).toPx()
            val inset = sw / 2f
            val ringSize = Size(this.size.width - sw, this.size.height - sw)
            val topLeft = Offset(inset, inset)
            val cp = copyProgress()
            drawArc(p.hair, 0f, 360f, false, topLeft = topLeft, size = ringSize, style = Stroke(sw))
            drawArc(
                color.copy(alpha = color.alpha * (1f - 0.62f * CopyFlash.arcDimT(cp))),
                -90f, 360f * sweep, false, topLeft = topLeft, size = ringSize,
                style = Stroke(sw, cap = StrokeCap.Round),
            )
            // 复制成功时在环内手绘一个对勾，两段折线按 checkTrim 依次画出来
            val ca = CopyFlash.checkAlpha(cp)
            if (ca > 0.01f) {
                val t = CopyFlash.checkTrim(cp)
                val t1 = (t / 0.42f).coerceAtMost(1f)
                val t2 = ((t - 0.42f) / 0.58f).coerceAtLeast(0f)
                val a = Offset(this.size.width * 0.28f, this.size.height * 0.54f)
                val b = Offset(this.size.width * 0.43f, this.size.height * 0.69f)
                val c = Offset(this.size.width * 0.74f, this.size.height * 0.34f)
                val pen = p.brass.copy(alpha = ca)
                drawLine(pen, a, a + (b - a) * t1, strokeWidth = sw, cap = StrokeCap.Round)
                if (t2 > 0f) drawLine(pen, b, b + (c - b) * t2, strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
        if (showText) Text(
            left.toString(),
            color = p.t2,
            fontSize = 10.sp,
            modifier = Modifier.graphicsLayer { alpha = CopyFlash.digitAlpha(copyProgress()) },
        )
    }
}

@Composable
fun DetailScreen(
    acc: Account,
    onBack: () -> Unit,
    onSave: (issuer: String, account: String) -> Unit,
    onDelete: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000 - value % 1000 + 20)
        }
    }
    var issuer by remember(acc.id) { mutableStateOf(acc.issuer) }
    var account by remember(acc.id) { mutableStateOf(acc.account) }
    var showSecret by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val st = codeAt(acc, now)
    val changed = issuer != acc.issuer || account != acc.account
    val p = palette()

    BackHandler(enabled = changed) { confirmExit = true }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("放弃修改？", color = p.t1, fontSize = 17.sp, fontWeight = FontWeight.Medium) },
            text = { Text("发行方或账户名的改动还没有保存", color = p.t2, fontSize = 14.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmExit = false
                        onBack()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = p.brass),
                ) { Text("放弃") }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmExit = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = p.t2),
                ) { Text("继续编辑") }
            },
            containerColor = p.menu,
            titleContentColor = p.t1,
            textContentColor = p.t2,
        )
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "账户详情",
            "TOTP · ${acc.digits} 位",
            onBack = { if (changed) confirmExit = true else onBack() },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(acc.issuer, color = p.t2, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(formatCode(st.code), color = p.t1, fontSize = 40.sp, fontFamily = Mono, letterSpacing = 2.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CountdownRing(st.left, acc.period, 18.dp, showText = false)
                        Spacer(Modifier.width(8.dp))
                        Text("还有 ${st.left} 秒", color = p.t3, fontSize = 13.sp)
                    }
                }
            }
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field("发行方", issuer, { issuer = it })
                    Field("账户", account, { account = it })
                    PrimaryButton("保存", onClick = { onSave(issuer.trim(), account.trim()) }, enabled = changed)
                }
            }
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    InfoRow("算法", acc.algorithm)
                    InfoRow("位数", acc.digits.toString())
                    InfoRow("周期", "${acc.period} 秒")
                    InfoRow(
                        "密钥",
                        if (showSecret) acc.secret.chunked(4).joinToString(" ") else "•••• ••••",
                        action = if (showSecret) "隐藏" else "显示",
                        onAction = { showSecret = !showSecret },
                    )
                    InfoRow("otpauth 链接", "点击复制", valueColor = p.brass, onClick = { onCopy(toUri(acc)) })
                }
            }
            Box(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                    .border(1.dp, p.danger.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico(R.drawable.ic_trash, p.danger)
                    Spacer(Modifier.width(8.dp))
                    Text("删除账户", color = p.danger, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    valueColor: Color = palette().t1,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val p = palette()
    // 可点击（otpauth 链接）那一行的缩小版反馈：620ms 铜色洗底 + 对勾淡入淡出，进度只在绘制阶段读
    val flash = remember { Animatable(1f) }
    var copyTick by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(copyTick) {
        if (copyTick == 0) return@LaunchedEffect
        flash.snapTo(0f)
        flash.animateTo(1f, tween(CopyFlash.RowMs, easing = LinearEasing))
        delay(160)
        copied = false
    }

    Row(
        Modifier.fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .drawBehind {
                            val wash = CopyFlash.rowWashT(flash.value)
                            if (wash > 0.001f) drawRect(p.brass.copy(alpha = 0.12f * wash))
                        }
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onClick()
                            copied = true
                            copyTick++
                        }
                        .semantics {
                            if (copied) {
                                liveRegion = LiveRegionMode.Polite
                                stateDescription = "已复制"
                            }
                        }
                } else {
                    Modifier
                }
            )
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = p.t2, fontSize = 13.sp, modifier = Modifier.weight(0.35f))
        Text(
            value,
            color = valueColor,
            fontSize = 13.sp,
            fontFamily = Mono,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onClick != null) {
            // 常驻占位，alpha 0 也不塌掉，避免复制时整行位移
            Box(Modifier.graphicsLayer { alpha = CopyFlash.rowCheckAlpha(flash.value) }) {
                Ico(R.drawable.ic_check, p.brass, 14.dp)
            }
        }
        if (action != null) {
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable { onAction?.invoke() },
                contentAlignment = Alignment.Center,
            ) { Text(action, color = p.brass, fontSize = 13.sp) }
        }
    }
}

@Composable
fun ManualScreen(onBack: () -> Unit, onAddUri: (String) -> Unit, onAddManual: (String, String, String) -> Unit) {
    var link by remember { mutableStateOf("") }
    var issuer by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        PageHeader("手动输入", "粘贴链接或填写密钥", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field("otpauth:// 链接", link, { link = it }, placeholder = "otpauth://totp/...", mono = true)
                    PrimaryButton("解析并添加", onClick = { onAddUri(link.trim()) }, enabled = link.isNotBlank())
                }
            }
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field("发行方", issuer, { issuer = it }, placeholder = "例如 GitHub")
                    Field("账户", account, { account = it }, placeholder = "例如 you@example.com")
                    Field(
                        "密钥",
                        secret,
                        { secret = it.filter { ch -> ch.isLetterOrDigit() }.uppercase() },
                        placeholder = "A-Z 和 2-7",
                        mono = true,
                        autoCorrect = false,
                        capitalization = KeyboardCapitalization.Characters,
                    )
                    PrimaryButton("添加", onClick = { onAddManual(issuer.trim(), account.trim(), secret) }, enabled = secret.isNotBlank())
                }
            }
        }
    }
}

@Composable
fun PasswordScreen(
    exporting: Boolean,
    onBack: () -> Unit,
    onSubmit: (password: String) -> String?,
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }
    val p = palette()
    Column(Modifier.fillMaxSize()) {
        PageHeader(
            if (exporting) "加密备份" else "输入备份密码",
            if (exporting) "用 AES-256-GCM 加密，忘记密码无法找回" else "这个备份设置了密码",
            onBack = onBack,
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Field(
                        "密码", password,
                        { password = it; passwordError = null; confirmError = null },
                        placeholder = if (exporting) "至少 8 位" else "备份密码",
                        secure = !show,
                        error = passwordError,
                        autoCorrect = false,
                        labelAction = {
                            Text(
                                if (show) "隐藏" else "显示",
                                color = p.brass,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { show = !show }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        },
                    )
                    if (exporting) {
                        Field(
                            "再输一次", confirm,
                            { confirm = it; confirmError = null },
                            placeholder = "再输一次",
                            secure = !show,
                            error = confirmError,
                            autoCorrect = false,
                        )
                    }
                }
            }
            PrimaryButton(
                if (exporting) "导出" else "解锁",
                enabled = password.isNotEmpty(),
                onClick = {
                    when {
                        exporting && password.length < 8 -> passwordError = "密码至少 8 位"
                        exporting && password != confirm -> confirmError = "两次输入的密码不一样"
                        else -> passwordError = onSubmit(password)
                    }
                },
            )
        }
    }
}

@Composable
fun ExportQrScreen(accounts: List<Account>, startIndex: Int, onBack: () -> Unit) {
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, (accounts.size - 1).coerceAtLeast(0))) }
    val p = palette()
    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "导出二维码",
            if (accounts.isEmpty()) "0 个账户" else "${index + 1} / ${accounts.size}",
            onBack = onBack,
        )
        if (accounts.isNotEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(220)) { it / 5 * dir } + fadeIn(tween(180))) togetherWith fadeOut(tween(140))
                    },
                    label = "qrPage",
                ) { i ->
                    val acc = accounts[i.coerceIn(0, accounts.lastIndex)]
                    val bmp = remember(acc) { qrBitmap(toUri(acc), 480) }
                    Glass(Modifier.fillMaxWidth(), radius = 28.dp) {
                        Column(
                            Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // 二维码本体固定白底黑模块，四周留白 12dp，保证另一台设备扫得动
                            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp)) {
                                Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(240.dp))
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(acc.issuer, color = p.t1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(acc.account, color = p.t3, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Glass(Modifier.weight(1f), radius = 16.dp) {
                        Box(
                            Modifier.fillMaxWidth().height(48.dp)
                                .clickable(enabled = index > 0) { index-- },
                            contentAlignment = Alignment.Center,
                        ) { Text("上一个", color = if (index > 0) p.t1 else p.t3.copy(alpha = 0.6f), fontSize = 14.sp) }
                    }
                    Glass(Modifier.weight(1f), radius = 16.dp) {
                        Box(
                            Modifier.fillMaxWidth().height(48.dp)
                                .clickable(enabled = index < accounts.size - 1) { index++ },
                            contentAlignment = Alignment.Center,
                        ) { Text("下一个", color = if (index < accounts.size - 1) p.t1 else p.t3.copy(alpha = 0.6f), fontSize = 14.sp) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("逐条显示，供其他验证器扫描", color = p.t3, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun IoScreen(
    accounts: List<Account>,
    onEncryptedExport: () -> Unit,
    onPlainExport: () -> Unit,
    onTextExport: () -> Unit,
    onQrExport: () -> Unit,
    onPickFile: () -> Unit,
    onAlbumImport: () -> Unit,
    onCopyText: () -> Unit,
    onPasteImport: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val haze = LocalHaze.current
    val haptic = LocalHapticFeedback.current
    var confirmCopy by remember { mutableStateOf(false) }
    val p = palette()

    if (confirmCopy) {
        AlertDialog(
            onDismissRequest = { confirmCopy = false },
            title = { Text("复制到剪贴板？", color = p.t1, fontSize = 17.sp, fontWeight = FontWeight.Medium) },
            text = {
                Text(
                    "会把 ${accounts.size} 个账户的 otpauth:// 链接复制到剪贴板，每行一条。\n\n剪贴板内容其他应用也能读取，用完请复制其他文本覆盖掉。",
                    color = p.t2,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCopy = false
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onCopyText()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = p.brass),
                ) { Text("复制") }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmCopy = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = p.t2),
                ) { Text("取消") }
            },
            containerColor = p.menu,
            titleContentColor = p.t1,
            textContentColor = p.t2,
        )
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader("导入导出", "${accounts.size} 个账户")
        Column(
            Modifier.fillMaxSize()
                .then(if (haze != null) Modifier.hazeSource(haze) else Modifier)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("导出", color = p.t2, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(8.dp)) {
                    RowItem(R.drawable.ic_lock, "加密备份", "设置密码，文件为 .json", badge = "推荐", onClick = onEncryptedExport)
                    RowItem(R.drawable.ic_file_code, "明文 JSON", "不设密码，任何人都能读取", onClick = onPlainExport)
                    RowItem(R.drawable.ic_file_text, "文本", "存成 .txt 文件，每行一条链接", onClick = onTextExport)
                    RowItem(
                        R.drawable.ic_link,
                        "复制文本",
                        "otpauth:// 链接直接进剪贴板",
                        onClick = { if (accounts.isEmpty()) onMessage("还没有账户可以导出") else confirmCopy = true },
                    )
                    RowItem(R.drawable.ic_qr, "二维码", "逐条显示，供其他验证器扫描", onClick = onQrExport)
                }
            }
            Text("导入", color = p.t2, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(8.dp)) {
                    RowItem(R.drawable.ic_keyboard, "粘贴文本", "从剪贴板粘贴链接或备份 JSON", onClick = onPasteImport)
                    RowItem(R.drawable.ic_upload, "选择文件", "JSON、CSV、TXT", onClick = onPickFile)
                    RowItem(R.drawable.ic_image, "从相册识别二维码", "截图或照片里的二维码", onClick = onAlbumImport)
                }
            }
            Row(
                Modifier.padding(start = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ico(R.drawable.ic_lock, p.t3, 16.dp)
                Spacer(Modifier.width(8.dp))
                Text("导出内容包含全部密钥，请妥善保管", color = p.t3, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun PasteImportScreen(onBack: () -> Unit, onImport: (String) -> Unit, onMessage: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val p = palette()
    Column(Modifier.fillMaxSize()) {
        PageHeader("粘贴文本", "otpauth 链接、迁移链接或备份 JSON", onBack = onBack)
        Column(
            Modifier.fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextArea(
                        "内容",
                        text,
                        { text = it },
                        placeholder = "otpauth://totp/GitHub:you@example.com?secret=JBSWY3DPEHPK3PXP",
                        labelAction = {
                            if (text.isNotEmpty()) {
                                Text(
                                    "清空",
                                    color = p.brass,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { text = "" }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        },
                    )
                    // 48dp 的粘贴行，样式取扫码页 ScanAction 的 token
                    Row(
                        Modifier.fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.field)
                            .border(1.dp, p.hair, RoundedCornerShape(14.dp))
                            .clickable {
                                val clip = clipboard.getText()?.text?.trim().orEmpty()
                                if (clip.isEmpty()) onMessage("剪贴板里没有内容") else text = clip
                            }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Ico(R.drawable.ic_link, p.t2)
                        Spacer(Modifier.width(12.dp))
                        Text("从剪贴板粘贴", color = p.t1, fontSize = 14.sp)
                    }
                    PrimaryButton("导入", onClick = { onImport(text) }, enabled = text.isNotBlank())
                }
            }
        }
    }
}

enum class Tab { Codes, Io }

/**
 * 底栏选中指示器常量。数值取自 prototype/liquid-tab.html 的 A 变体（平面选区）：
 * 只有位移 + 2px 级圆角变化，没有径向光 / 体积渐变 / 高光弧 / 扫光。
 */
private object LiquidTab {
    val Pad = 6.dp
    val Height = 46.dp
    /** 静止圆角 23dp，最快时 25dp（原型 GEO.r + 2 * velN）。 */
    val RadiusRest = 23.dp
    val RadiusMoving = 25.dp
    /** 原型 velN = min(1, |vel| / 0.0075)，vel 单位是「每毫秒走过的 slot 数」。 */
    const val VelNorm = 0.0075f
    const val EnterDelayMs = 140
    const val EnterMs = 180
    const val LeaveMs = 140

    // 平面选区在深色下的静止填充 / 速度增量；亮色与其余两层的值见 LiquidIndicator
    const val FillRest = 0.030f
    const val FillSpeed = 0.010f

    /** 落位会有一点过冲（dampingRatio < 1），但不会来回弹。 */
    val SlideSpec = spring<Float>(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow, visibilityThreshold = 0.001f)
}

@Composable
fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val slot = remember { Animatable(current.ordinal.toFloat()) }
    // 系统关闭动画时只换 spec，位置仍然算准，只是不播
    val animated = ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(current) {
        slot.animateTo(current.ordinal.toFloat(), if (animated) LiquidTab.SlideSpec else snap())
    }
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Glass(Modifier.fillMaxWidth(), radius = 28.dp, blur = true) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(58.dp)) {
                val slotW = maxWidth / 2
                val baseW = slotW - LiquidTab.Pad * 2
                // 指示器画在 tab 内容下面；纯装饰，不进语义树
                Box(Modifier.fillMaxSize()) {
                    LiquidIndicator(slot, slotW, baseW)
                    Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                        TabItem("验证码", R.drawable.ic_shield, current == Tab.Codes, Modifier.weight(1f)) { onSelect(Tab.Codes) }
                        TabItem("导入导出", R.drawable.ic_swap, current == Tab.Io, Modifier.weight(1f)) { onSelect(Tab.Io) }
                    }
                }
            }
        }
    }
}

/**
 * 选中指示器本体：一块「被选中的平面区域」（原型 A 变体）。
 * 绘制顺序：极淡白填充 → 12% 左右的铜色叠层 → 上沿更亮的 1px 内侧亮边（竖直渐变）→ 1px 铜色描边。
 * 没有径向光、没有上下体积渐变、没有高光弧、没有扫光；速度只带来 2px 级圆角变化。
 *
 * slot.value / slot.velocity 只在 graphicsLayer 与 onDrawBehind 里读，
 * 所以位移全程不触发重组（和原实现一致）。
 */
@Composable
private fun LiquidIndicator(
    slot: Animatable<Float, AnimationVector1D>,
    slotW: Dp,
    baseW: Dp,
) {
    val p = palette()
    // 没有真实模糊（低版本 / 无 haze）时填充提一点，保证选区仍然看得见
    val haze = LocalHaze.current
    val fillRest = if (haze == null) LiquidTab.FillRest + 0.012f else LiquidTab.FillRest
    Box(
        Modifier
            .clearAndSetSemantics {}
            // 58dp 底栏里垂直居中：6 + 46 + 6
            .padding(vertical = LiquidTab.Pad)
            .width(baseW)
            .height(LiquidTab.Height)
            .graphicsLayer {
                // 原型 velN 的口径是「每毫秒的 slot 进度」，这里先把 velocity 从 dp/s 换算过去
                val vN = abs(slot.velocity) / slotW.toPx() / 1000f / LiquidTab.VelNorm
                translationX = slot.value * slotW.toPx() + LiquidTab.Pad.toPx()
                // 只有位移与 2px 级圆角变化，A 变体不做 squash&stretch
                scaleX = 1f + 0.02f * vN.coerceIn(0f, 1f)
                scaleY = 1f
            }
            .drawWithCache {
                val px = 1.dp.toPx()
                val inset = 0.5.dp.toPx()
                val rRest = LiquidTab.RadiusRest.toPx()
                val rMoving = LiquidTab.RadiusMoving.toPx()
                // 深色用白光提亮，亮色用墨色压暗，否则在纸底上这块选区会「消失」
                val fill = if (p.light) Color(0xFF1B1E25) else Color(0xFFFFFFFF)
                val brassFillRest = if (p.light) 0.020f else 0.012f
                val brassFillSpeed = if (p.light) 0.018f else 0.018f
                val rimRest = if (p.light) 0.10f else 0.13f
                val rimSpeed = if (p.light) 0.04f else 0.05f
                val rimMid = if (p.light) 0.04f else 0.34f
                val rimEnd = if (p.light) 0.01f else 0.10f
                val edgeRest = if (p.light) 0.30f else 0.16f
                val edgeSpeed = if (p.light) 0.12f else 0.10f
                val innerSize = Size(size.width - inset * 2, size.height - inset * 2)
                val innerTopLeft = Offset(inset, inset)
                onDrawBehind {
                    val vN = (abs(slot.velocity) / slotW.toPx() / 1000f / LiquidTab.VelNorm).coerceIn(0f, 1f)
                    val cr = CornerRadius(rRest + (rMoving - rRest) * vN)
                    val full = Size(size.width, size.height)
                    val innerCr = CornerRadius((cr.x - inset).coerceAtLeast(0f))

                    // 平面选区：只用一个上亮下暗的填充，不描边——整圈描边会读成一个「矩形框」，
                    // 这正是之前被说像「长方形背景」的原因。
                    // 亮色下选区用「白」抬起，而不是压深：压深会让选中块变成中性灰，
                    // 和暖纸底栏不是一个色系，看着像两块不同的颜色。
                    val topAlpha = if (p.light) 0.62f else 0.050f + 0.010f * vN
                    val bottomAlpha = if (p.light) 0.40f else 0.020f
                    val shade = Color(0xFFFFFFFF)
                    drawRoundRect(
                        Brush.verticalGradient(
                            0f to shade.copy(alpha = topAlpha),
                            0.55f to shade.copy(alpha = bottomAlpha * 1.15f),
                            1f to shade.copy(alpha = bottomAlpha),
                            startY = 0f,
                            endY = size.height,
                        ),
                        Offset.Zero, full, cr,
                    )
                    // 一点点铜色提味，跟着速度变浓（很淡，不足以形成边缘）
                    drawRoundRect(
                        p.brass.copy(alpha = (if (p.light) 0.016f else 0.010f) + 0.012f * vN),
                        Offset.Zero, full, cr,
                    )
                }
            }
    )
}

@Composable
private fun TabItem(label: String, icon: Int, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = palette()
    val haptic = LocalHapticFeedback.current
    val animated = ValueAnimator.areAnimatorsEnabled()
    val fg by animateColorAsState(
        if (active) p.t1 else p.t3,
        animationSpec = if (!animated) snap()
        else if (active) tween(durationMillis = LiquidTab.EnterMs, delayMillis = LiquidTab.EnterDelayMs)
        else tween(durationMillis = LiquidTab.LeaveMs, delayMillis = 0),
        label = "tabFg",
    )
    Column(
        modifier
            .padding(horizontal = 6.dp)
            // 底栏不要 Material 状态层：点击后 tab 会获得焦点，focus layer 会一直留着，
            // 且因为没有 clip 会画成横跨整个 tab 单元的直角矩形——那才是「明显长方形背景」。
            // 选中态由指示器 + 触感表达，不需要 ripple。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ico(icon, fg)
        Spacer(Modifier.height(2.dp))
        Text(label, color = fg, fontSize = 11.sp)
    }
}
