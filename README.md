# 电视控制 APK

一个用于安卓电视的简单控制应用，支持关机、重启和查看设备使用时间功能。

## 功能

1. **关机** - 完全关闭电视设备（非休眠）
2. **重启** - 重新启动电视设备
3. **使用时间** - 显示设备自上次启动以来的运行时间

## 系统要求

- Android 9.0 (API 28) 及以上版本

## ⚠️ 关于权限

关机和重启是系统级操作，**不需要一定有 ROOT 权限**，有以下几种方式可以实现：

### 方式一：设备所有者模式（推荐，无需ROOT）

通过 ADB 命令将应用设置为设备所有者：

```bash
# 首先确保设备没有设置任何账户（可能需要恢复出厂设置）
adb shell dpm set-device-owner com.tvcontrol.shutdown/.DeviceAdminReceiver
```

设置成功后，应用即可直接关机重启，无需 ROOT。

### 方式二：系统应用签名（无需ROOT）

如果你能获取电视厂商的系统签名，用系统签名对 APK 签名后：
1. 将 APK 放入 `/system/app/` 或 `/system/priv-app/`
2. 重启设备
3. 应用将获得系统权限

### 方式三：某些电视系统自带支持（无需ROOT）

部分电视厂商（如小米、海信等）的系统支持通过广播实现关机，应用会自动尝试。

### 方式四：ROOT 权限

如果设备已 ROOT，应用会自动使用 su 命令执行关机重启。

### 方式五：激活设备管理员

在设置中激活应用的设备管理员权限（功能有限，主要用于锁屏）。

## 构建说明

### 前置要求

- Android Studio Arctic Fox 或更高版本
- JDK 8 或更高版本
- Android SDK 34

### 构建步骤

1. 使用 Android Studio 打开项目
2. 等待 Gradle 同步完成
3. 点击 `Build > Build Bundle(s) / APK(s) > Build APK(s)`
4. 生成的 APK 位于 `app/build/outputs/apk/debug/` 或 `app/build/outputs/apk/release/`

### 命令行构建

```bash
# Windows
gradlew.bat assembleDebug

# Linux/Mac
./gradlew assembleDebug
```

## 安装说明

1. 在电视上启用"未知来源"安装
2. 将 APK 文件传输到电视
3. 安装 APK

### 设置设备所有者（推荐）

```bash
# 连接电视 ADB
adb connect <电视IP地址>

# 设置设备所有者（需要先清除设备上的所有账户）
adb shell dpm set-device-owner com.tvcontrol.shutdown/.DeviceAdminReceiver
```

## 使用方法

1. 打开应用
2. 使用遥控器选择对应功能按钮
3. 关机/重启会弹出确认对话框
4. 使用时间会实时更新显示

## 技术实现

应用会按以下优先级尝试执行关机/重启：

1. `PowerManager` API（系统应用）
2. `DevicePolicyManager`（设备所有者）
3. 系统广播（部分厂商系统）
4. Shell 命令（部分系统允许）
5. ROOT 命令（需要 ROOT）

## 项目结构

```
app/
├── src/main/
│   ├── java/com/tvcontrol/shutdown/
│   │   ├── MainActivity.kt           # 主界面逻辑
│   │   └── DeviceAdminReceiver.kt    # 设备管理器接收器
│   ├── res/
│   │   ├── layout/
│   │   │   └── activity_main.xml     # 主界面布局
│   │   ├── drawable/                  # 图标资源
│   │   ├── xml/
│   │   │   └── device_admin.xml      # 设备管理器配置
│   │   ├── values/
│   │   │   ├── strings.xml           # 字符串资源
│   │   │   ├── colors.xml            # 颜色资源
│   │   │   └── themes.xml            # 主题样式
│   │   └── mipmap-anydpi-v26/        # 应用图标
│   └── AndroidManifest.xml           # 应用清单
├── build.gradle.kts                   # 模块构建配置
└── proguard-rules.pro                # 混淆规则
```

## 常见问题

**Q: 关机没有反应？**

A: 请尝试设置设备所有者模式，或确认设备是否已 ROOT。

**Q: 设置设备所有者失败？**

A: 需要先在设置中移除所有账户，或者恢复出厂设置后再设置。

**Q: 使用时间功能正常但关机重启不行？**

A: 使用时间不需要特殊权限，关机重启需要上述任一权限方式。

## License

MIT License
