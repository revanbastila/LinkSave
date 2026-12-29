<img src="icon.svg" width="88" alt="拾存应用图标">

# 拾存 · LinkSave

[下载最新 APK](https://github.com/revanbastila/LinkSave/releases/latest) · Android 10+ · ARM64

支持解析抖音、小红书、YouTube、微博和 X 的公开分享链接。平台登录要求、地区限制或分享链接失效可能影响下载。

## 使用方法

1. 粘贴分享文案，或从系统分享菜单选择拾存。每次识别第一条链接。
2. 点击“解析链接”，查看图片缩略图和视频封面。解析阶段不会把文件写入下载目录。平台没有缩略图时，应用可能读取图片原始数据或视频帧来生成预览。
3. 点击预览下方的“下载”保存单项，或点击“全部下载”保存本次列表中尚未下载的项目。重新解析会重置已下载标记。
4. 在 Download/拾存 中查看文件。请在下载时保持应用在前台。

实况照片和对应的动态片段分别列出，可以独立下载。动图在列表中展示静态预览，下载后保留源文件的动画。GIF、动态 WebP 和 APNG 按原格式保存，APNG 使用 .png 后缀。视频优先选择平台可用的高质量流，音视频分离时用 FFmpeg 合并。实际清晰度、水印和可用性取决于平台。请仅下载有权保存的内容。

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
