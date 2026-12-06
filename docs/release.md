# 发布

版本号由 git 状态推导，发版只需打一个 tag。

## 版本规则

| 场景 | `versionName` | `versionCode` |
| --- | --- | --- |
| HEAD 上有 tag | tag 去掉 `v` 前缀，如 `0.1.9` | 提交总数 |
| HEAD 上没有 tag | `基础版本.r提交数.短哈希`，如 `0.1.8-beta.3.r143.d67fc6d` | 提交总数 |

基础版本写在根 `build.gradle.kts` 的 `appBaseVersionName`，只在无 tag 构建时参与拼接。

## 步骤

1. 需要换基础版本时改 `appBaseVersionName`，提交到 `main`
2. 打 tag 并推送：

```bash
git tag v0.1.9
git push origin v0.1.9
```

推 tag 会依次触发：

- 构建 `:app:assembleRelease`，产物 `build-app/outputs/apk/release/app-release.apk`
- 发布 GitHub Release，资产名 `XPatch-0.1.9.apk`，正文首行写入 `<!-- xp-version-code: 143 -->`
- 推送 APK 到 Telegram 群

tag 含 `alpha`、`beta`、`rc` 时 Release 标记为预发布。

## 与更新检测的关系

`UpdateChecker` 读 GitHub Release 的 `tag_name` 作为版本，读正文里的 `<!-- xp-version-code: N -->` 作为 `versionCode`。二者由上面的流程自动写入，不要手工改动 Release 正文首行。

应用只匹配资产名前缀 `XPatch-`，改名会导致更新检测失效。