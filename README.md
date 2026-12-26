# NB-MFA

一个用 Kotlin + Jetpack Compose 写的 Android TOTP 验证器（本项目为个人自用，不发布到应用商店）。

## 功能

- 扫码添加（相机预览 + 相册识别）、手动输入 `otpauth://` 链接或密钥
- 验证码列表：点击复制（卡片描边闪光 + 倒计时环画对勾 + 轻放大），长按进详情
- 倒计时环按秒线性扫动，最后 5 秒转为强调色
- 导入导出：加密备份（AES-256-GCM）、明文 JSON、纯文本、二维码；也可以直接复制/粘贴文本，不走文件
- 生物识别解锁；账户数据在本地用 Keystore 派生的密钥加密存储
- 深浅双主题（跟随系统 / 浅色 / 深色），玻璃质感的浮层与底栏

## 构建

需要 JDK 17+ 与 Android SDK（compileSdk 37）。

```bash
export JAVA_HOME=/path/to/jdk
export ANDROID_HOME=/path/to/android-sdk
./gradlew test assembleRelease
```

release 签名从项目根目录的 `keystore.properties` 读取（该文件不入库）：

```properties
storeFile=/absolute/path/to/your.jks
storePassword=...
keyAlias=...
keyPassword=...
```

没有这个文件时 `assembleRelease` 产出的是未签名包。

安装到已连接的设备：

```bash
./install.sh
```

## 说明

- 仓库里不包含任何签名密钥、真实账户数据或本地路径；`keystore.properties`、`local.properties` 和构建产物都在 `.gitignore` 里。
- 这是个人项目，没有做多用户、云同步、跨设备迁移之类的功能。