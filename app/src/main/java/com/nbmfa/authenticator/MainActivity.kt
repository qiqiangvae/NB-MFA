package com.nbmfa.authenticator

import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.net.URISyntaxException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 亮色下系统栏图标是深色，导航栏手势条的底衬用这个浅色 scrim。 */
private val DarkScrim: Int = android.graphics.Color.argb(0xE6, 0xE8, 0xE5, 0xDF)

private fun resolveDark(mode: ThemeMode, resources: android.content.res.Resources): Boolean = when (mode) {
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
    ThemeMode.System -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

private fun ComponentActivity.applyEdgeToEdge(dark: Boolean) {
    enableEdgeToEdge(
        statusBarStyle = if (dark) SystemBarStyle.dark(TRANSPARENT) else SystemBarStyle.light(TRANSPARENT, DarkScrim),
        navigationBarStyle = if (dark) SystemBarStyle.dark(TRANSPARENT) else SystemBarStyle.light(TRANSPARENT, DarkScrim),
    )
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // 主题在 super.onCreate 之前定：窗口底色 / 系统栏要先于第一帧就位，避免启动时白闪或黑闪
        val mode = Prefs.themeMode(this)
        val dark = resolveDark(mode, resources)
        window.setBackgroundDrawable(ColorDrawable(if (dark) 0xFF090C12.toInt() else 0xFFF4F2ED.toInt()))
        applyEdgeToEdge(dark)
        super.onCreate(savedInstanceState)
        setContent {
            var themeMode by remember { mutableStateOf(Prefs.themeMode(this)) }
            val systemDark = isSystemInDarkTheme()
            val isLight = when (themeMode) {
                ThemeMode.System -> !systemDark
                ThemeMode.Light -> true
                ThemeMode.Dark -> false
            }
            // 只在明暗真的变了时重设系统栏，不要每次重组都调
            LaunchedEffect(isLight) { applyEdgeToEdge(!isLight) }

            val animated = ValueAnimator.areAnimatorsEnabled()
            Crossfade(
                targetState = isLight,
                animationSpec = if (animated) tween(320, easing = FastOutSlowInEasing) else snap(),
                label = "theme",
            ) { light ->
                val p = if (light) LightPalette else DarkPalette
                CompositionLocalProvider(
                    LocalPalette provides p,
                    // 没有 MaterialTheme 时 LocalIndication 的 ripple 是黑色，暗色面上按下毫无反馈
                    LocalIndication provides ripple(color = p.ripple),
                ) {
                    App(
                        themeMode = themeMode,
                        onToggleTheme = {
                            val next = when (themeMode) {
                                ThemeMode.System -> ThemeMode.Light
                                ThemeMode.Light -> ThemeMode.Dark
                                ThemeMode.Dark -> ThemeMode.System
                            }
                            Prefs.setThemeMode(this, next)
                            themeMode = next
                        },
                    )
                }
            }
        }
    }
}

sealed interface Route {
    data object Home : Route
    data object Scan : Route
    data object Io : Route
    data class Detail(val id: String) : Route
    data object Manual : Route
    data object PasteImport : Route
    data class Password(val exporting: Boolean, val text: String?) : Route
    data class ExportQr(val index: Int) : Route
}

/** 0 = 根级（tab），1 = 二级页面。用来决定转场方向。 */
private fun routeDepth(route: Route): Int = when (route) {
    Route.Home, Route.Scan, Route.Io -> 0
    else -> 1
}

private const val TRANSPARENT = android.graphics.Color.TRANSPARENT

@Composable
fun App(themeMode: ThemeMode, onToggleTheme: () -> Unit) {
    val context = LocalContext.current
    val activity = context as FragmentActivity
    val vault = remember { Vault(context) }
    val scope = rememberCoroutineScope()
    var unlocked by remember { mutableStateOf(false) }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var toast by remember { mutableStateOf<String?>(null) }
    val stack = remember { mutableStateListOf<Route>(Route.Home) }

    fun flash(text: String) {
        toast = text
        scope.launch {
            delay(1600)
            if (toast == text) toast = null
        }
    }

    fun persist(list: List<Account>) {
        accounts = list
        vault.save(list)
    }

    fun addAccounts(incoming: List<Account>): Int {
        if (incoming.isEmpty()) {
            flash("没有找到可导入的账户")
            return 0
        }
        val keys = accounts.map { "${it.issuer}|${it.account}|${it.secret}" }.toMutableSet()
        val added = incoming.filter { keys.add("${it.issuer}|${it.account}|${it.secret}") }
        val dup = incoming.size - added.size
        if (added.isEmpty()) {
            flash("账户已存在")
            return 0
        }
        persist(accounts + added)
        flash(
            when {
                dup > 0 -> "已添加 ${added.size} 个，$dup 个重复已跳过"
                added.size > 1 -> "已添加 ${added.size} 个账户"
                else -> "已添加账户"
            }
        )
        return added.size
    }

    fun showRoot(route: Route) {
        stack.clear()
        stack.add(route)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun shareText(body: String, ext: String, mime: String, title: String) {
        try {
            val dir = File(context.cacheDir, "export").apply { mkdirs() }
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val file = File(dir, "nb-mfa-$date.$ext")
            file.writeText(body)
            val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(intent, title))
        } catch (e: Exception) {
            flash(e.message ?: "导出失败")
        }
    }

    fun importDecoded(raw: String) {
        val text = raw.trim()
        try {
            val list = when {
                text.startsWith("otpauth-migration://") -> parseMigration(text)
                text.contains("otpauth://") -> parseText(text)
                isBackup(text) -> {
                    val unlockedBackup = try {
                        readBackup(text, null)
                    } catch (e: Exception) {
                        if (e.message == PASSWORD_REQUIRED) {
                            stack.add(Route.Password(exporting = false, text = text))
                            return
                        }
                        throw e
                    }
                    unlockedBackup
                }
                else -> parseScan(text)
            }
            if (addAccounts(list) > 0) showRoot(Route.Home)
        } catch (e: Exception) {
            flash(e.message ?: "无法识别这个二维码")
        }
    }

    fun importFileText(text: String) {
        if (isBackup(text)) {
            try {
                if (addAccounts(readBackup(text, null)) > 0) showRoot(Route.Home)
            } catch (e: Exception) {
                if (e.message == PASSWORD_REQUIRED) stack.add(Route.Password(exporting = false, text = text))
                else flash(e.message ?: "无法读取备份")
            }
            return
        }
        try {
            if (addAccounts(parseText(text)) > 0) showRoot(Route.Home)
        } catch (e: Exception) {
            flash(e.message ?: "无法识别这个文件")
        }
    }

    /** 密钥进系统剪贴板：API 33+ 打上敏感标记，避免被输入法的剪贴板历史留存。 */
    fun copySecret(label: String, body: String): Boolean = try {
        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
        val clip = android.content.ClipData.newPlainText(label, body)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        cm.setPrimaryClip(clip)
        true
    } catch (e: Exception) {
        false
    }

    fun copyAllLinks() {
        if (accounts.isEmpty()) {
            flash("还没有账户可以导出")
            return
        }
        val body = accounts.joinToString("\n") { toUri(it) }
        flash(if (copySecret("otpauth", body)) "已复制 ${accounts.size} 条链接" else "复制失败")
    }

    fun importPasted(raw: String) {
        val t = raw.trim()
        if (t.isEmpty()) {
            flash("没有可导入的内容")
            return
        }
        try {
            when {
                // 加密备份要先问密码，明文备份直接进账户
                isBackup(t) -> {
                    val list = try {
                        readBackup(t, null)
                    } catch (e: Exception) {
                        if (e.message == PASSWORD_REQUIRED) stack.add(Route.Password(exporting = false, text = t))
                        else flash(e.message ?: "无法读取备份")
                        return
                    }
                    if (addAccounts(list) > 0) showRoot(Route.Home)
                }

                t.startsWith("otpauth-migration://") ->
                    if (addAccounts(parseMigration(t)) > 0) showRoot(Route.Home)

                t.contains("otpauth://") ->
                    if (addAccounts(parseText(t)) > 0) showRoot(Route.Home)

                t.startsWith("{") || t.startsWith("[") ->
                    if (addAccounts(parseText(t)) > 0) showRoot(Route.Home)

                t.lineSequence().first().lowercase().contains("secret") ->
                    if (addAccounts(parseText(t)) > 0) showRoot(Route.Home)

                else -> throw IllegalArgumentException("无法识别粘贴的内容")
            }
        } catch (e: Exception) {
            flash(
                when (e) {
                    is org.json.JSONException, is URISyntaxException -> "无法识别粘贴的内容"
                    else -> e.message ?: "无法识别粘贴的内容"
                }
            )
        }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (text.isBlank()) flash("文件是空的") else importFileText(text)
            } catch (e: Exception) {
                flash(e.message ?: "无法读取文件")
            }
        }
    }

    val pickAlbum = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val raw = decodeImageUri(context, uri)
            if (raw == null) flash("照片里没有找到二维码") else importDecoded(raw)
        }
    }

    fun unlock() {
        if (Bio.available(activity)) {
            Bio.confirm(activity, "解锁验证器", onSuccess = {
                accounts = vault.load()
                unlocked = true
            })
        } else {
            accounts = vault.load()
            unlocked = true
        }
    }

    LaunchedEffect(Unit) { unlock() }

    if (!unlocked) {
        val p = palette()
        Page {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Ico(R.drawable.ic_shield, p.brass, 32.dp)
                    Text("验证器已锁定", color = p.t1, fontSize = 16.sp)
                    Text("解锁后查看验证码", color = p.t3, fontSize = 13.sp, modifier = Modifier.clickable { unlock() })
                }
            }
        }
        return
    }

    val current = stack.last()
    val rootTab = when (current) {
        Route.Home -> Tab.Codes
        Route.Io -> Tab.Io
        else -> null
    }

    BackHandler(enabled = true) {
        when {
            stack.size > 1 -> back()
            current == Route.Scan -> showRoot(Route.Home)
        }
    }

    // Page 始终 remember 一份 HazeState，是否参与模糊按 AnimatedContent 的目标路由决定
    val hazeEnabled = current != Route.Scan

    Page(haze = hazeEnabled) {
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                val from = routeDepth(initialState)
                val to = routeDepth(targetState)
                when {
                    // 进二级页：从右侧推入
                    to > from -> (
                        slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 3 } +
                            fadeIn(tween(200, delayMillis = 60))
                        ) togetherWith fadeOut(tween(140))
                    // 返回：方向相反
                    to < from -> (
                        slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 3 } +
                            fadeIn(tween(200, delayMillis = 60))
                        ) togetherWith fadeOut(tween(140))
                    // 同级（切 tab）：只淡入淡出
                    else -> fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                }
            },
            label = "route",
            modifier = Modifier.fillMaxSize(),
        ) { route ->
            when (route) {
                Route.Home -> HomeScreen(
                    accounts = accounts,
                    themeMode = themeMode,
                    onCopy = { code ->
                        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("验证码", code))
                    },
                    onDetail = { stack.add(Route.Detail(it)) },
                    onScan = { showRoot(Route.Scan) },
                    onManual = { stack.add(Route.Manual) },
                    onToggleTheme = onToggleTheme,
                    onMessage = { flash(it) },
                )

                Route.Scan -> ScanScreen(
                    active = true,
                    onClose = { showRoot(Route.Home) },
                    onDecoded = { importDecoded(it) },
                    onManual = { stack.add(Route.Manual) },
                    onMessage = { flash(it) },
                )

                Route.Io -> IoScreen(
                    accounts = accounts,
                    onEncryptedExport = { stack.add(Route.Password(exporting = true, text = null)) },
                    onPlainExport = { shareText(makeBackup(accounts, null).toText(), "json", "application/json", "导出") },
                    onTextExport = { shareText(accounts.joinToString("\n") { toUri(it) }, "txt", "text/plain", "导出") },
                    onQrExport = { stack.add(Route.ExportQr(0)) },
                    onPickFile = { pickFile.launch(arrayOf("*/*")) },
                    onAlbumImport = {
                        pickAlbum.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onCopyText = { copyAllLinks() },
                    onPasteImport = { stack.add(Route.PasteImport) },
                    onMessage = { flash(it) },
                )

                is Route.Detail -> {
                    val acc = accounts.find { it.id == route.id }
                    if (acc == null) {
                        LaunchedEffect(route.id) { back() }
                    } else {
                        DetailScreen(
                            acc = acc,
                            onBack = { back() },
                            onSave = { issuer, account ->
                                persist(accounts.map { if (it.id == acc.id) it.copy(issuer = issuer.ifEmpty { "未命名" }, account = account) else it })
                                flash("已保存")
                            },
                            onDelete = {
                                val doDelete = {
                                    persist(accounts.filterNot { it.id == acc.id })
                                    flash("已删除")
                                    showRoot(Route.Home)
                                }
                                if (Bio.available(activity)) {
                                    Bio.confirm(activity, "删除账户", "验证身份后删除 ${acc.issuer}", onSuccess = doDelete)
                                } else {
                                    doDelete()
                                }
                            },
                            onCopy = { text ->
                                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("otpauth", text))
                            },
                        )
                    }
                }

                Route.Manual -> ManualScreen(
                    onBack = { back() },
                    onAddUri = { link ->
                        try {
                            if (addAccounts(listOf(parseUri(link))) > 0) showRoot(Route.Home)
                        } catch (e: Exception) {
                            flash(e.message ?: "无法解析链接")
                        }
                    },
                    onAddManual = { issuer, account, secret ->
                        try {
                            if (addAccounts(listOf(newAccount(issuer, account, secret))) > 0) showRoot(Route.Home)
                        } catch (e: Exception) {
                            flash(e.message ?: "密钥格式不对")
                        }
                    },
                )

                Route.PasteImport -> PasteImportScreen(
                    onBack = { back() },
                    onImport = { importPasted(it) },
                    onMessage = { flash(it) },
                )

                is Route.Password -> {
                    PasswordScreen(
                        exporting = route.exporting,
                        onBack = { back() },
                        onSubmit = { password ->
                            if (route.exporting) {
                                shareText(makeBackup(accounts, password).toText(), "json", "application/json", "导出加密备份")
                                back()
                                null
                            } else {
                                try {
                                    val list = readBackup(route.text.orEmpty(), password)
                                    if (addAccounts(list) > 0) showRoot(Route.Home)
                                    null
                                } catch (e: Exception) {
                                    e.message ?: "解锁失败"
                                }
                            }
                        },
                    )
                }

                is Route.ExportQr -> ExportQrScreen(
                    accounts = accounts,
                    startIndex = route.index,
                    onBack = { back() },
                )
            }
        }

        if (rootTab != null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                BottomBar(current = rootTab, onSelect = { tab ->
                    when (tab) {
                        Tab.Codes -> showRoot(Route.Home)
                        Tab.Io -> showRoot(Route.Io)
                    }
                })
            }
        }
        Toast(toast)
    }
}
