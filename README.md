<img src="icon.svg" width="88" alt="拾存应用图标">

# 拾存 · LinkSave

[下载最新 APK](https://github.com/revanbastila/LinkSave/releases/latest) · Android 10+ · ARM64

支持解析抖音、小红书、YouTube、微博和 X 的公开分享链接。平台登录要求、地区限制或分享链接失效可能影响下载。

## 使用方法

1. 粘贴分享文案，或从系统分享菜单选择拾存。每次识别第一条链接。
2. 点击“解析并预览”，进入独立的媒体预览页。点缩略图可放大，加载失败时可点按重试。解析阶段不会把文件写入下载目录。平台没有缩略图时，应用可能读取图片原始数据或视频帧来生成预览。
3. 点击预览下方的“下载图片”或“下载视频”保存单项，或点击“全部下载”保存本次列表中尚未下载的项目。重新解析会重置已下载标记。
4. 在 Download/拾存 中查看文件。请在下载时保持应用在前台。

实况照片和对应的动态片段分别列出，可以独立下载。动图在列表中展示静态预览，下载后保留源文件的动画。GIF、动态 WebP 和 APNG 按原格式保存，APNG 使用 .png 后缀。视频优先选择平台可用的高质量流，音视频分离时用 FFmpeg 合并。实际清晰度、水印和可用性取决于平台。请仅下载有权保存的内容。

## 软件更新

从 1.4 或更早版本升级时，请先手动安装一次 1.5 或更新版本。无需卸载旧版。打开拾存后可允许更新通知。首页点击“检查更新”即可手动检查，或关闭自动检查。

默认在启动和后台联网时检查 GitHub 稳定版，两次成功的自动检查至少间隔约 12 小时。安卓可能因休眠、网络或省电策略推迟检查。关闭通知后仍可在首页看到新版本。应用不会自动下载安装包。点击下载后，应用会核对文件大小、SHA-256、包名、版本和签名。首次安装时可能需要在系统设置中允许拾存安装应用，最终安装由用户确认。

## 发布新版

提高 build.gradle 的 versionCode 和 versionName。请沿用原签名，并将签名后的 LinkSave-X.Y.apk 上传到标签为 vX.Y 的正式 GitHub Release。发布后把该版的 tag_name、body 和 assets（含 size、digest、state、name、browser_download_url）同步到 main 分支的 update.json，作为 GitHub API 限流时的备用清单。私钥与访问令牌不要放入仓库或 APK。

## 构建
JDK 17，Android SDK 36，配置 ANDROID_HOME 后运行 gradlew.bat assembleDebug。正式构建运行 gradlew.bat assembleRelease 再用自己的密钥签名。源码包没有私钥。
在项目根目录使用 Python 3.12 运行 python -B -S tests.py 和 python -B -S preview_tests.py 做离线检查。安装 Pillow 后运行 python motion_tests.py 检查动图帧和字节。check.py 是联网元数据测试，公开样例可能失效。

## 依赖
- https://github.com/yausername/youtubedl-android 0.18.1 提供 Python、QuickJS 和 FFmpeg Android 运行库
- https://github.com/yt-dlp/yt-dlp 2026.12.12
- https://github.com/yt-dlp/ejs 0.9.0
- https://github.com/certifi/python-certifi 2026.11.20
- https://ffmpeg.org/
各依赖遵循其上游许可，Python 包保留原始 wheel。分发前请核对对应构建的许可和源码提供要求。
