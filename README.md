# 超级小爱输入法净化（XiaoAiTypeUnblock）

一个**无设置界面（No-UI）**的 Xposed 模块，作用对象是小米「超级小爱输入法」（`com.xiaomi.type`）。

模块基于 LibXposed API 编写，安装后即可生效，不提供任何开关或配置页——所有功能默认开启。

> 本项目面向已自行完成 root 与框架安装的用户，属于进阶折腾向工具，请先做好备份再动手。

---

## 功能

| Hook | 作用 |
| --- | --- |
| `AiSafetyHook` | 解除输入法的内容风控 / 安全拦截 |
| `AiAbilityUnlockHook` | 解除 AI 功能对机型与系统版本的机型限制 |
| `VoiceModerationHook` | 关闭语音转写内容审查 |
| `CloudBlacklistHook` | 绕过云端下发的黑名单 |
| `TelemetryBlockHook` | 阻断遥测埋点上报 |
| `HyperOsVersionHook` | 处理澎湃 OS 版本校验 |
| `FullscreenUnlockHook` | 在 MIUI 上解锁全面屏优化（底部工具栏） |
| `CrossProcessImeAccessHook` | 在 `system_server` 侧修复切换输入法列表与剪贴板访问 |

模块入口在 `app/src/main/java/io/type/pure/XiaoAiTypeModule.kt`，会同时注入以下包：

- `com.xiaomi.type`（输入法本体）
- `system` / `android`（系统服务，仅注册 IME 跨进程访问修复）

## 系统要求

- **Android 10（API 29）及以上**建议使用，`minSdk` 为 26
- 已 root，且安装了支持 **LibXposed API 102** 的框架（如 LSPosed）
- 仅提供 **arm64-v8a** 架构

## 安装与使用

1. 从 Releases 或 CI Artifacts 下载 APK 并安装。
2. 在 Xposed 框架中将模块作用域勾选为：
   - `超级小爱输入法`（`com.xiaomi.type`）
   - `系统框架`（`system_server`）
3. 重启输入法进程或直接重启设备使 Hook 生效。
4. 本模块没有设置界面，不需要任何额外配置；卸载并重启即可恢复原状。

## 构建

环境要求：

- JDK 21
- Android SDK：`platforms;android-37.2`、`build-tools;37.0.0`

```bash
# Debug 构建（无需签名）
./gradlew :app:assembleDebug

# Release 构建（需要签名环境变量）
export ANDROID_KEYSTORE_PATH=/path/to/release.keystore
export ANDROID_KEYSTORE_PASSWORD=...
export ANDROID_KEY_ALIAS=...
export ANDROID_KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

Release 构建会启用 R8 混淆与资源压缩；若设置了 `REQUIRE_RELEASE_SIGNING=true` 但未提供 keystore，构建会直接失败，避免误产出未签名包。

### 主要依赖

| 依赖 | 版本 | 说明 |
| --- | --- | --- |
| `io.github.libxposed:service` | 102.0.0 | LibXposed 运行时 |
| `org.luckypray:dexkit` | 2.3.0 | 运行时解析宿主符号 |
| `libs/libxposed-api-102.0.0.jar` | 102.0.0 | 编译期 API（`compileOnly`） |

## 持续集成

`.github/workflows/build-release.yml` 在每次 push 时构建：

- `main` 分支或手动触发 → **签名 Release APK**
- 其他分支 → **Debug APK**

产物命名形如 `XiaoAiTypeUnblock-<version>-build-<run>-<sha8>[-debug].apk`，同时生成 `SHA256SUMS.txt` 用于校验，Artifact 保留 90 天。

签名需要配置以下仓库 Secrets：

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

## 目录结构

```
.
├── app/
│   ├── libs/                         # 编译期 LibXposed API jar
│   └── src/main/
│       ├── java/io/type/pure/
│       │   ├── XiaoAiTypeModule.kt   # 模块入口，注册包与 Hook
│       │   ├── hooks/                # 各功能 Hook 实现
│       │   ├── compat/               # 主机符号解析与版本兼容
│       │   └── util/
│       ├── res/
│       └── AndroidManifest.xml
├── .github/workflows/                # CI 构建流程
├── gradle/
└── build.gradle.kts
```

## 兼容性说明

输入法内部实现会随版本变化，模块通过 `compat/` 下的指纹与符号表在运行时定位目标方法，并针对不同宿主版本选择不同的匹配策略。若某个输入法版本更新后部分功能失效，通常需要更新 `HostFingerprints` / `SymbolTable` 中的指纹。

## 免责声明

- 本项目仅用于学习与技术研究，请勿用于商业用途。
- 修改系统与第三方应用行为存在不可预期风险（功能异常、保修失效等），使用前请自行备份并承担相应后果。
- 作者不对因使用本模块造成的任何直接或间接损失负责。

## 许可证

本项目基于 [GNU General Public License v3.0](LICENSE) 发布。
