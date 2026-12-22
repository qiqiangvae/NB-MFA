package com.nbmfa.authenticator

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(accounts: List<Account>, onCopy: (String) -> Unit, onDetail: (String) -> Unit) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000 - value % 1000 + 20)
        }
    }
    Column(Modifier.fillMaxSize()) {
        PageHeader("验证码", "${accounts.size} 个账户")
        if (accounts.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 80.dp)) {
                    Ico(R.drawable.ic_shield, C.t3, 28.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("还没有账户", color = C.t1, fontSize = 15.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("扫描服务商提供的二维码，或用导入导出页导入备份", color = C.t3, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(accounts, key = { it.id }) { acc ->
                    val st = codeAt(acc, now)
                    Glass(Modifier.fillMaxWidth(), radius = 22.dp) {
                        Row(
                            Modifier.fillMaxWidth()
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onCopy(st.code) },
                                    onLongClick = { onDetail(acc.id) },
                                )
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(acc.issuer, color = C.t1, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(acc.account, color = C.t3, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(formatCode(st.code), color = C.t1, fontSize = 25.sp, fontFamily = Mono, letterSpacing = 0.5.sp)
                            Spacer(Modifier.width(12.dp))
                            CountdownRing(st.left, acc.period, 28.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CountdownRing(left: Int, period: Int, size: androidx.compose.ui.unit.Dp, showText: Boolean = true) {
    val color = if (left <= 5) C.brass else C.t2
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 2.5.dp.toPx()
            drawArc(C.hair, 0f, 360f, false, style = Stroke(sw))
            drawArc(color, -90f, 360f * (left.toFloat() / period), false, style = Stroke(sw, cap = StrokeCap.Round))
        }
        if (showText) Text(left.toString(), color = C.t3, fontSize = 9.sp)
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
    val st = codeAt(acc, now)
    val changed = issuer != acc.issuer || account != acc.account

    Column(Modifier.fillMaxSize()) {
        PageHeader("账户详情", "长按列表可再次进入", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(acc.issuer, color = C.t2, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(formatCode(st.code), color = C.t1, fontSize = 40.sp, fontFamily = Mono, letterSpacing = 1.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CountdownRing(st.left, acc.period, 18.dp, showText = false)
                        Spacer(Modifier.width(8.dp))
                        Text("还有 ${st.left} 秒", color = C.t3, fontSize = 13.sp)
                    }
                }
            }
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                    InfoRow("otpauth 链接", "点击复制", onClick = { onCopy(toUri(acc)) })
                }
            }
            Box(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                    .border(1.dp, C.danger.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ico(R.drawable.ic_trash, C.danger)
                    Spacer(Modifier.width(8.dp))
                    Text("删除账户", color = C.danger, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, action: String? = null, onAction: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = C.t2, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text(value, color = C.t1, fontSize = 13.sp, fontFamily = Mono)
        if (action != null) {
            Spacer(Modifier.width(10.dp))
            Text(action, color = C.brass, fontSize = 13.sp, modifier = Modifier.clickable { onAction?.invoke() })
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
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
                    Field("密钥", secret, { secret = it }, placeholder = "A-Z 和 2-7", mono = true)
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
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(
            if (exporting) "加密备份" else "输入备份密码",
            if (exporting) "用 AES-256-GCM 加密，忘记密码无法找回" else "这个备份文件设置了密码",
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
                        { password = it; error = null },
                        placeholder = if (exporting) "至少 8 位" else "备份密码",
                        secure = true,
                    )
                    if (exporting) {
                        Field(
                            "再输一次", confirm,
                            { confirm = it; error = null },
                            placeholder = "再输一次",
                            secure = true,
                        )
                    }
                }
            }
            if (error != null) Text(error!!, color = C.danger, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
            PrimaryButton(
                if (exporting) "导出" else "解锁",
                enabled = password.isNotEmpty(),
                onClick = {
                    if (exporting && password.length < 8) {
                        error = "密码至少 8 位"
                    } else if (exporting && password != confirm) {
                        error = "两次输入的密码不一样"
                    } else {
                        error = onSubmit(password)
                    }
                },
            )
        }
    }
}

@Composable
fun ExportQrScreen(accounts: List<Account>, startIndex: Int, onBack: () -> Unit) {
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, (accounts.size - 1).coerceAtLeast(0))) }
    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "导出二维码",
            if (accounts.isEmpty()) "0 个账户" else "${index + 1} / ${accounts.size}",
            onBack = onBack,
        )
        if (accounts.isNotEmpty()) {
            val acc = accounts[index]
            val uri = remember(acc) { toUri(acc) }
            val bmp = remember(uri) { qrBitmap(uri, 640) }
            Column(
                Modifier.fillMaxSize().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Glass(Modifier.fillMaxWidth(), radius = 28.dp) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp)) {
                            Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(240.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(acc.issuer, color = C.t1, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(acc.account, color = C.t3, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Glass(Modifier.weight(1f), radius = 16.dp) {
                        Box(
                            Modifier.fillMaxWidth().height(48.dp)
                                .clickable(enabled = index > 0) { index-- },
                            contentAlignment = Alignment.Center,
                        ) { Text("上一个", color = if (index > 0) C.t1 else C.t3.copy(alpha = 0.4f), fontSize = 14.sp) }
                    }
                    Glass(Modifier.weight(1f), radius = 16.dp) {
                        Box(
                            Modifier.fillMaxWidth().height(48.dp)
                                .clickable(enabled = index < accounts.size - 1) { index++ },
                            contentAlignment = Alignment.Center,
                        ) { Text("下一个", color = if (index < accounts.size - 1) C.t1 else C.t3.copy(alpha = 0.4f), fontSize = 14.sp) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("逐条显示，供其他验证器扫描", color = C.t3, fontSize = 12.sp)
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
) {
    Column(Modifier.fillMaxSize()) {
        PageHeader("导入导出", "${accounts.size} 个账户")
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("导出", color = C.t2, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(8.dp)) {
                    RowItem(R.drawable.ic_lock, "加密备份", "设置密码，文件为 .json", badge = "推荐", onClick = onEncryptedExport)
                    RowItem(R.drawable.ic_file_code, "明文 JSON", "不设密码，任何人都能读取", onClick = onPlainExport)
                    RowItem(R.drawable.ic_file_text, "文本", "每行一条 otpauth:// 链接", onClick = onTextExport)
                    RowItem(R.drawable.ic_qr, "二维码", "逐条显示，供其他验证器扫描", onClick = onQrExport)
                }
            }
            Text("导入", color = C.t2, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
            Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
                Column(Modifier.padding(8.dp)) {
                    RowItem(R.drawable.ic_upload, "选择文件", "JSON、CSV、TXT", onClick = onPickFile)
                    RowItem(R.drawable.ic_image, "从相册识别二维码", "截图或照片里的二维码", onClick = onAlbumImport)
                }
            }
            Row(
                Modifier.padding(start = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ico(R.drawable.ic_lock, C.t3, 16.dp)
                Spacer(Modifier.width(8.dp))
                Text("导出文件包含全部密钥，请妥善保管", color = C.t3, fontSize = 13.sp)
            }
        }
    }
}

enum class Tab { Codes, Scan, Io }

@Composable
fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Glass(Modifier.fillMaxWidth(), radius = 28.dp) {
            Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                TabItem("验证码", R.drawable.ic_shield, current == Tab.Codes, Modifier.weight(1f)) { onSelect(Tab.Codes) }
                TabItem("扫码", R.drawable.ic_scan, current == Tab.Scan, Modifier.weight(1f)) { onSelect(Tab.Scan) }
                TabItem("导入导出", R.drawable.ic_swap, current == Tab.Io, Modifier.weight(1f)) { onSelect(Tab.Io) }
            }
        }
    }
}

@Composable
private fun TabItem(label: String, icon: Int, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .padding(horizontal = 6.dp)
            .clip(shape)
            .then(if (active) Modifier.background(C.t1) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ico(icon, if (active) C.ink else C.t3)
        Spacer(Modifier.height(2.dp))
        Text(label, color = if (active) C.ink else C.t3, fontSize = 11.sp)
    }
}
