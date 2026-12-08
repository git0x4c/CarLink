# 自动打包发布与 Changelog 生成指南（Releasing）

本文说明 **CarPlayLegacy44** 如何通过 GitHub Actions 安全注入离线 MFi 认证文件与固定签名密钥，实现一键自动测试、构建、API 19 审计、生成 Changelog 并发布到 GitHub Releases。

---

## 1. 为什么 MFi 文件与签名密钥不提交到 Git？

与上游 [DiPlay](https://github.com/shihabal3amri/DiPlay) / `DiPlay-Geely-Android43` 保持一致：

- 公开代码仓库严格禁止提交 `.pk8`、`.p7b`、`.jks`、`.keystore`、`.private/` 或 `.apk`（由 [scripts/check_public_tree.py](../scripts/check_public_tree.py) 与 `mobile/build.gradle.kts` 中的 `rejectBundledCredentials` 双重校验）。
- 本地开发时，认证资产与签名密钥分目录保存在 `.gitignore` 忽略的 `.private/` 目录（避免签名密钥被 `DIPLAY_AUTH_ASSETS_DIR` 扫描进 APK assets）：
  - `.private/mfi/offline-mfi/identity.pk8`
  - `.private/mfi/offline-mfi/certificate.p7b`
  - `.private/signing/carplaylegacy44-release.jks`
  - `.private/signing/release-signing.env`
- GitHub Actions 自动化发布时，通过 **Repository Secrets** 在临时目录 `$RUNNER_TEMP` 解码注入，发布完成后立即清理。

---

## 2. 一次性配置 GitHub Actions Secrets

进入 GitHub 仓库的 **Settings → Secrets and variables → Actions → Repository secrets**，配置以下 6 个 Secret：

| Secret 名称 | 是否必填 | 说明 |
|---|---|---|
| `MFI_IDENTITY_PK8_BASE64` | **必填** | `identity.pk8` 的单行 Base64 编码 |
| `MFI_CERTIFICATE_P7B_BASE64` | **必填** | `certificate.p7b` 的单行 Base64 编码 |
| `ANDROID_KEYSTORE_BASE64` | 推荐 | 固定 Release 签名密钥 `.jks` 的单行 Base64 编码（保障后续版本可在车机直接覆盖升级） |
| `ANDROID_KEYSTORE_PASSWORD` | 推荐 | Keystore 密码 |
| `ANDROID_KEY_ALIAS` | 推荐 | Key 别名（默认 `carplaylegacy44`） |
| `ANDROID_KEY_PASSWORD` | 推荐 | Key 密码 |

> 若暂未配置签名相关的 4 个 Secret，Release 流水线会自动降级使用 runner 默认 Debug 证书（仍开启 `isDebuggable = false` 和 R8 优化），但不同次 CI 产出的包在车机上覆盖安装时需先卸载旧包。

### 快速配置脚本（本地执行）

仓库内置了 [scripts/setup-github-secrets.sh](../scripts/setup-github-secrets.sh)：

```sh
# 1. 若尚未生成固定 Release 签名密钥，先在 .private/ 下生成（请妥善备份！）
sh scripts/setup-github-secrets.sh --init-keystore

# 方式 A：使用 GitHub CLI 一键上传全部 6 个 Secrets（推荐）
brew install gh && gh auth login
sh scripts/setup-github-secrets.sh --upload

# 方式 B：不安装 gh，在 macOS 上逐项自动复制到剪贴板，去网页端粘贴（不在终端回显明文）
sh scripts/setup-github-secrets.sh --copy
```

---

## 3. 触发自动打包与发布到 GitHub Releases

配置好 Secrets 后，支持以下两种方式发布：

### 方式 A：使用一键发布脚本（推荐，自动更新版本与 Changelog）

```sh
# 自动递增 versionCode、更新 versionName 与 CHANGELOG.md、创建提交和 tag v0.1.8 并推送
sh scripts/release.sh 0.1.8 --push
```

若版本号与 `CHANGELOG.md` 已经准备就绪（例如发布当前的 `v0.1.7`），只需打 tag 并推送即可：

```sh
git tag -a v0.1.7 -m "CarPlayLegacy44 v0.1.7"
git push origin v0.1.7
```

### 方式 B：在 GitHub 网页端手动触发（支持 Draft / Prerelease）

打开 GitHub 仓库 → **Actions** → **Release** → **Run workflow**，可按需勾选 `draft`（草稿发布）或 `prerelease`（预发布）。

---

## 4. 流水线自动执行的内容

[.github/workflows/release.yml](../.github/workflows/release.yml) 会自动完成：

1. **安全检查**：运行 `scripts/check_public_tree.py` 确认公开源码无泄露密钥；
2. **版本校验**：校验 tag `vX.Y.Z` 与 `mobile/build.gradle.kts` 中的 `versionName` 一致；
3. **测试门禁**：运行 JVM 单元测试（`:shared` + `:common`）与 Android 4.4（API 19）Robolectric 冒烟测试；
4. **独立 Release 构建与审计**：从 Secrets 解码 MFi 资产与 Release 签名密钥，执行 `sh scripts/build.sh release`，自动生成 `.apk` 与 `.sha256`，并通过 `scripts/audit-api19.py` 核验 DEX `035`、单 DEX 方法数、32 位 `armeabi-v7a` 动态库（含 `liblegacy_fast.so`）与 `assets/offline-mfi/*`；
5. **打包对应源码归档与自动生成 Release Changelog**：通过 `git archive` 生成不含任何密钥的 `CarPlayLegacy44-<tag>-source.tar.gz` 及 `.sha256`，并调用 [scripts/generate-changelog.py](../scripts/generate-changelog.py) 合并 `CHANGELOG.md` 对应版本说明、自上个 Tag 以来的分类提交记录、APK 体积/SHA-256、对应源码链接、API 19 审计摘要与实验性 MFi 材料说明；
6. **发布 GitHub Release**：自动上传 `CarPlayLegacy44-<version>-ARMv7.apk`、`.apk.sha256`、`CarPlayLegacy44-<tag>-source.tar.gz` 与 `.source.tar.gz.sha256` 并写入生成的 Release Notes；
7. **清理临时文件**：无论成功或失败均立即删除 `$RUNNER_TEMP` 中解码出的临时文件。

> **关于 MFi 材料分发的重要提示**：不提交 Git 与不随二进制分发是两个独立问题。任何通过 `DIPLAY_AUTH_ASSETS_DIR` 注入构建的独立 Release APK 都会在 `assets/offline-mfi/` 中包含实验性身份材料，获取 APK 的任何人均可提取（R8 不会加密 APK 资源）。请在公开分发独立 Release APK 前自行确认该材料的来源与合法使用/分发范围。
