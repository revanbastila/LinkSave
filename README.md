<img src="icon.svg" width="88" alt="拾存应用图标">

# 拾存 · LinkSave

[下载最新 APK](https://github.com/revanbastila/LinkSave/releases/latest) · Android 10+ · ARM64

支持解析抖音、小红书、YouTube、微博和 X 的公开分享链接。平台登录要求、地区限制或分享链接失效可能影响下载。

## 使用方法

粘贴分享文案或从系统分享菜单选择拾存，点击“提取并保存”，自动识别视频、单图、动图或图集。GIF、动态 WebP 和 APNG 按响应原样保存，APNG 使用 .png 后缀。小红书、抖音图集中如有独立动态视频地址，照片和片段以同一编号分别保存，不合成为相册实况照片。每次处理第一个链接。请在前台等待，文件保存在 Download/拾存。首次启动会展开 Python 和 FFmpeg，建议为临时文件和最终文件预留足够空间。

默认保存平台公开提供的高质量流，音视频分离时通过 FFmpeg 合并。图片复制响应原始字节，实际清晰度和水印取决于平台。YouTube 视频链接默认保存视频。对于同时包含视频和图片的微博或 X 帖子，默认优先视频，未找到视频时尝试图集。没有账号登录功能。仅供下载有权保存的内容。

## 构建
JDK 17，Android SDK 36，配置 ANDROID_HOME 后运行 gradlew.bat assembleDebug。正式构建运行 gradlew.bat assembleRelease 再用自己的密钥签名。源码包没有私钥。
在项目根目录使用 Python 3.12 运行 python -B -S tests.py 做离线检查。安装 Pillow 后运行 python motion_tests.py 检查动图帧和字节。check.py 是联网元数据测试，公开样例可能失效。

## 依赖
- https://github.com/yausername/youtubedl-android 0.18.1 提供 Python、QuickJS 和 FFmpeg Android 运行库
- https://github.com/yt-dlp/yt-dlp 2026.12.12
- https://github.com/yt-dlp/ejs 0.9.0
- https://github.com/certifi/python-certifi 2026.11.20
- https://ffmpeg.org/
各依赖遵循其上游许可，Python 包保留原始 wheel。分发前请核对对应构建的许可和源码提供要求。
