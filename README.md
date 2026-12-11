# aa-expense — 旅行 AA 记账

一次旅行建一个场景，把同行的人和花的每一笔钱记进去，结算时自动算出「谁该给谁转多少钱」，转账笔数最少。
纯离线：不联网、不登录、不上传，数据只在本机应用私有目录里。

## 用起来是三步

1. **建场景**：填场景名（比如「京都五日游」），把同行的人一个个加进去（至少 2 人）。
2. **记一笔**：每笔支出选预设类别（餐饮 / 交通 / 住宿 / 门票 / 购物 / 其他）或自己填名字，填金额，选**谁先付的钱**，再选中**这笔钱花在谁身上**，需要的话加备注和照片（小票），保存。
3. **结算**：场景页底部点「结算」，直接得到转账清单；可以一键复制成文本发群里，也可以存成一张长图分享。

## 功能

| 功能 | 说明 |
| --- | --- |
| 多场景 | 一次旅行一个场景，各自独立记账、独立结算；长按卡片可删除 |
| 成员管理 | 场景内增删改名；已参与记账的成员禁止删除，避免账目指向空人 |
| 支出明细 | 名称（预设或自定义）、类别图标、金额、付款人、参与人、备注、照片附件 |
| 附件 | 系统相册选择器多选（最多 12 张），复制进应用私有目录，可单张删除 |
| 分摊方式 | **均分**（默认）/ **按份额**（有人算 0.5 份）/ **按金额**（每人写死，可一键平均分配，总额必须对得上） |
| 结算 | 先算每人「已付 − 该摊」的净额，再用贪心消债给出最少笔数转账清单 |
| 导出 | 复制文本（`A 需要给 B 转账 123.45 元`）/ 存成结算长图并调用系统分享 |
| 动效 | 页面共享轴过渡、列表增删动画、结算逐条入场、金额变化滚动、按钮按下回弹；系统「减少动态效果」开启时自动跳过 |

金额一律用「分」以整数存储和计算：均分与按份额的除不尽部分按顺序补给前面的人，保证合计分毫不差、没有浮点误差。

## 构建与安装

```sh
cd code/app/aa-expense
./gradlew assembleDebug
$HOME/Library/Android/sdk/platform-tools/adb install -r build/outputs/apk/debug/aa-expense-debug.apk
```

出正式包（签名版，给真机长期用）：

```sh
./gradlew assembleRelease     # 产物：build/outputs/apk/release/aa-expense-release.apk
```

- 签名密钥：`~/.android-keystores/aabook-release.jks`，口令写在本地 `local.properties` 的 `release.*` 四项里（两者都不进仓库）。
- **密钥丢了就没法给已安装的设备升级**（同包名只认同一把签名），备份密钥和口令，别只留 APK。
- 没有 `local.properties` 签名配置时，release 会退回 debug 签名，保证 clone 下来还能构建。
- release 与 debug 签名不同，不能互相覆盖：换包需先卸载，应用内数据会清空。

| 项 | 值 |
| --- | --- |
| 语言 / UI | Kotlin + Jetpack Compose（Material 3） |
| 版本 | 1.0.3（`versionName`，本文件与 `build.gradle.kts` 一致） |
| minSdk / targetSdk | 26 / 37 |
| 编译 SDK | android-37.2（`compileSdkMinor`，Compose 1.13 要求 ≥ 37.1） |
| AGP / Kotlin / Compose BOM | 9.5.3（内置 Kotlin，KGP 2.5.0）/ 2.5.0 / 2026.12.00 |
| 依赖 | androidx.compose.*、kotlinx-serialization-json、kotlinx-coroutines、Coil（本地图片缩略图） |

## 数据

- 账本数据：`filesDir/aabook.json`（kotlinx.serialization，写临时文件后改名，避免写坏）。
- 附件图片：`filesDir/attachments/`。
- 分享长图：`cacheDir/share/settlement.png`，经 FileProvider 授权给接收方。
- 应用未申请 `INTERNET` 权限。

## 目录

```
aa-expense/
  build.gradle.kts          应用模块（版本号来源）
  src/main/AndroidManifest.xml
  src/main/java/com/mizuki/aabook/
    Model.kt                数据模型（场景 / 成员 / 支出 / 分摊方式）
    Money.kt                金额解析与格式化（分为单位）
    Settlement.kt           分摊算法 + 贪心消债
    Store.kt                JSON 持久化与状态流
    Export.kt               附件导入、复制文本、结算长图渲染与分享
    MainActivity.kt         导航壳（场景列表 → 详情 → 记一笔 / 结算）
    ui/                     各屏与主题
  src/main/res/             图标、主题、FileProvider 路径
```

## 模拟器实测记录

`Medium_Phone_API_37.0`（arm64，Android 37）逐项点过：

- 建场景（Trip2026）加 3 名成员 → 保存 → 详情页统计正确。
- 记 3 笔：餐饮 ¥156.80 均分（Amy 付）/ 交通 ¥40 Amy+Ben 均分（Ben 付）/ 住宿 ¥300 按份额 1:1:2（Cara 付）。
- 结算结果：`Ben 给 Cara ¥97.74`、`Ben 给 Amy ¥9.53`；每人净额 Amy +9.53 / Ben −107.27 / Cara +97.74，合计为 0。
- 第 4 笔用「按金额」100/60/40 分摊 ¥200，校验与结算结果同步正确；金额没填满时保存会拒绝并提示。
- 复制文本（系统剪贴板预览确认内容）、导出长图（1080×1034 PNG，版面完整）、相册选图后缩略图与「1 张图」标记正常。
- 改名场景、长按删支出、尝试删除已参与记账的成员（被拒绝并提示）均符合预期；杀掉进程重开数据仍在。

1.0.2 动效另用 `adb shell screenrecord` 录屏逐帧核对：

- 列表 ↔ 详情 ↔ 结算的过渡帧能看到前后两屏同时带位移和透明度变化，前进 / 返回方向相反。
- 结算页的转账条目与每人明细逐条出现，不是一次性全部渲染。
- 「怎么分」三态切换时面板淡入上滑，且三个分法面板的行不再重叠（这是 1.0.2 修掉的布局问题）。

1.0.3 用「逐帧平均亮度」核对深色模式：

- 开 `animator_duration_scale=5` 把过渡放慢 5 倍，录屏后逐帧测屏幕中部亮度：修复前 4 → 96 → 0（明显闪白），修复后 4 → 0 全程平稳；浅色模式 252 → 255 也没有暗闪。
- 深色模式下场景列表、详情、记一笔、结算四屏均无浅色残留，状态栏图标可见。

## 已知限制

- 单币种（人民币）、单设备本地存储，没有云同步与多端协作。
- 一笔支出只有一个付款人；多人分别垫付要拆成多笔。
- 支出按时间倒序排列，没有按类别筛选与统计图表。
- 附件只做本地保存，不压缩、不上传；长图分享需要系统里有可接收图片的应用。

## 许可证

MIT，见 [LICENSE](LICENSE)。
