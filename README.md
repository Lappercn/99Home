# 长久老人桌面

<a href="https://github.com/Lappercn/changjiu-elder-launcher/releases/latest/download/changjiu-elder-launcher.apk"><img src="docs/download.png" align="right" width="153" alt="用安卓手机扫码下载长久老人桌面 APK"></a>

给习惯看照片找家人、不喜欢翻通讯录的长辈。**点家人照片就能打电话**，微信、相机等常用应用放在照片下方，底部是「电话」和「短信」。

**[下载 Android 安装包（APK）](https://github.com/Lappercn/changjiu-elder-launcher/releases/latest/download/changjiu-elder-launcher.apk)**　·　[版本记录](https://github.com/Lappercn/changjiu-elder-launcher/releases)　·　[反馈问题](https://github.com/Lappercn/changjiu-elder-launcher/issues)

Android 8.0 及以上 · v3.0.1 · 约 77 KB · 无需注册

在电脑上看这页？用安卓手机扫描右侧二维码，直接下载安装包。二维码和上面的下载按钮都指向本仓库的最新正式版。

<br clear="right">

![初次设置示意图：长按设置进入子女设置，添加家人后，选择设为默认桌面。图中使用虚构头像。](docs/guide.png)

## 第一次使用

1. **安装并打开。** 下载文件 `changjiu-elder-launcher.apk`，不要下载 GitHub 的 Source code 压缩包。如系统询问安装来源，请先确认下载地址属于本仓库；只在需要时允许当前浏览器或文件管理器安装，完成后可撤销该权限。
2. **换成自己家人的照片。** 长按桌面顶部「设置」约 1 秒，进入「子女设置」。在「家人和紧急联系人」中从通讯录添加，或手动填写。点照片换头像，点「编辑」核对号码和「设为求救联系人」开关。初次安装的示例卡片没有号码。
3. **只留常用入口。** 点右上角「目录」跳到「桌面应用」，最多选 4 个。再到「布局和声音」选择「双列」「双人」或「圆形」，按需要打开语音播报和自动免提。是否切换到扬声器由手机和通话应用决定。
4. **把它设为手机的主屏幕。** 在「系统默认桌面」点「设为默认桌面」，在系统列表中选择「长久老人桌面」。没出现选择框就点「切换桌面」。返回后查看状态是否为「已确认」。
5. **交给长辈前一起试一次。** 打开系统设置，按主页键或上滑回桌面，看看是否回到家人照片。再正常重启、解锁，不要先点应用图标，重复检查。征得家人同意后试拨一个普通号码；误点照片时可点「取消拨打」。

> 只需要大字桌面和照片拨号？**不用开无障碍服务**。默认桌面由 Android 系统选择，不会锁住整台手机。

## vivo 按主页键又回到原桌面？

在 vivo Y36t（Android 14 / OriginOS 14.1）上，两个名称相近的开关会影响结果。进入 **手机设置 → 安全 → 更多安全设置 → 更换系统桌面**：

| 开关 | 应设为 |
| --- | --- |
| 允许更换桌面 | **开启** |
| 点击主屏键锁定系统桌面 | **关闭** |

然后重新选择「长久老人桌面」作为默认桌面。本机按主页键已验证；不同系统版本的菜单和重启后行为可能不同。其他品牌可在手机设置中搜索「默认应用」或「主屏幕」。

如果再遇到异常，先别清除数据。打开「子女设置 → 系统默认桌面 → 检查桌面状态」，记录发生时间、系统版本和提示文字。**恢复原桌面**时，点「切换桌面」选回手机自带桌面即可。

## 求救按钮会做什么？

点右上角「求救」后有 **3 秒倒计时**。误触请立即点「我没事 · 取消求救」。倒计时结束后，应用会尝试向有号码的求救联系人发短信，并拨打列表中第一位求救联系人的电话。

- **如果没有标记任何有效的求救号码，会改用所有已填写号码的家人**，并拨打其中第一位。所有卡片都没有号码时只打开拨号盘。请事先和长辈一起核对收件人及顺序。
- 已授权位置且系统有记录时，短信可能附带最近一次已知坐标及高德地图链接。位置可能缺失或过时，不是实时追踪。
- 拨号和短信受权限、SIM 卡、信号等影响，可能产生费用。界面或语音提示不代表短信已送达。该功能用于联系家人，**不能替代紧急救援服务**。请勿用真实紧急号码测试。

## 权限与隐私

可在「子女设置 → 权限和密码 → 检查应用权限」中查看和调整。先和手机使用者确认需要哪些功能，再按需授权。

| 权限或能力 | 用途 |
| --- | --- |
| 电话、通话记录、音频设置 | 照片拨号、未接来电角标、调整通话音量和请求免提 |
| 通讯录 | 选择家人和号码；不用通讯录也能手动添加 |
| 短信、位置 | 求救时联系家人，可附带最近一次已知位置 |
| 查询已安装应用 | 选择要放在首页的应用 |
| 开机通知、振动 | 记录开机及更新事件，提供操作反馈 |
| 无障碍服务「长久桌面守护盾」（可选） | 能读取当前窗口内容并执行点击或返回，用于悬浮回家键、尝试跳过开屏广告、减少误安装及连续误触。可能误判，可随时在系统无障碍设置中关闭 |

应用[没有声明联网权限](app/src/main/AndroidManifest.xml)。家人资料、照片和偏好保存在设备上，系统备份行为取决于手机设置。电话、短信会对外联系他人，打开第三方应用或地图链接也可能使用网络。可选的管理密码锁用于减少误操作，不代替手机锁屏；使用前请先修改初始管理密码。

## 升级与校验

使用同一签名的旧版（例如 2.7、3.0.0）可直接覆盖安装，**不要先卸载或清除数据**。若提示签名冲突，请先检查原安装来源。若守护盾误拦可信安装，可在「守护盾」里点「暂停拦截 5 分钟」。

v3.0.1 增加设置目录，按钮与长文字可换行，弹窗可滚动。屏幕较窄时，主屏日期和电量另起一行，方便保留系统大字模式。

[固定下载 v3.0.1](https://github.com/Lappercn/changjiu-elder-launcher/releases/download/v3.0.1/changjiu-elder-launcher.apk) · [SHA-256 文件](https://github.com/Lappercn/changjiu-elder-launcher/releases/download/v3.0.1/SHA256SUMS.txt)

~~~text
v3.0.1 APK SHA-256
b0c5dcee5ab3b87509ab483926a377ab247318d65ec9afee003e42ccfe3bccfe

签名证书 SHA-256
880c4380aef669c7976f11299df01dda09fe406fc9eabf0a2e9c8e394dbec809
~~~

<details>
<summary><strong>开发者：从源码构建和检查</strong></summary>

原生 Java，包名 `com.changjiu.elderlauncher`，versionCode 11。使用 Windows PowerShell、JDK 17、Android SDK Platform 34 和 Build-Tools 34.0.0。设置 `JAVA_HOME` 和 `ANDROID_HOME` 指向相应目录。构建入口是 PowerShell 脚本，不需要 Gradle Wrapper。

~~~powershell
.\tests\check.ps1
.\tests\deploy-check.ps1
.\build_apk.ps1
~~~

测试包含源码回归检查、HOME 状态判定及模拟 ADB 部署，不操作手机。默认输出 `dist/changjiu-elder-launcher-unsigned.apk`，未签名，不可直接安装。

已有自己的开发密钥库时，可交互输入密码签名：

~~~powershell
.\build_apk.ps1 -Keystore "D:\keys\my-development.jks" -KeyAlias "development"
~~~

输出 `dist/changjiu-elder-launcher.apk`。仓库不含正式签名私钥。自行签名的版本无法直接覆盖正式版，建议使用单独的测试设备。

可选的 `deploy_and_harden_vivo.ps1` 需要一台已授权的测试机、默认路径下的 Android SDK Platform-Tools 和支持 HOME 角色查询的系统。默认只读检查，显式传入 `-Install` 才会安装签名包。不会自动授予权限或修改默认桌面。

</details>

反馈问题时，请附机型、Android 版本、应用版本及复现步骤。请遮住联系人照片、电话号码和位置，不要上传签名文件或密码。
