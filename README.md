# ⚠ 此项目建议由 AI 运行

> **建议交给 AI Agent 运行**：数据导入、目录校验与离线查看适合由 AI 协助完成。
> 操作细节已编码，仅供 AI 读取；App 本身不含任何真实数据。

---

# 伟星水电全景图查看器 · Android 客户端

把已有的服务报告原始资料打成 ZIP 导入手机，即可离线查看工单信息、现场照片和 360° 全景管路图，不依赖小程序或网络。

## 用法

1. 安装 APK 后，点「选择原始数据 ZIP」；也可在文件管理器里直接点 ZIP 选本 App 打开
2. 数据只解压到应用私有目录，不上传、不分享
3. 进入报告后，右上角悬浮「≡ 菜单」可返回首页、换一份报告、关于、检查更新、源码、博客说明、更多应用

## 所需权限

- `INTERNET`：仅用于 `127.0.0.1` 本机回环 HTTP 服务（供全景引擎加载本地贴图），不访问外网
- 选择 ZIP 时的临时读取授权（系统文件选择器授予，不申请存储权限）
- 不申请定位、通讯录、相机、麦克风等其它权限

## 构建

```bash
./gradlew assembleRelease
```

签名配置放在 `keystore/keystore.properties`（不入库）。

## 关联项目

- 桌面版与数据格式说明：https://github.com/z7ui/report-viewer
- 博客：https://www.z7ui.cn/report-viewer/

## 致谢

- [krpano 1.20.2](https://www.krpano.com/) 全景引擎（`assets/krpano/tour.js`，版权归 krpano 所有）
