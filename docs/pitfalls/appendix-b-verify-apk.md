# 附录 B：验证产物的常用命令

> 返回 [index.md](index.md)

```bash
# 检查 APK 是否含 manifest / 资源
python3 -c "import zipfile; z=zipfile.ZipFile('app/build/outputs/apk/release/app-release.apk'); \
  n=z.namelist(); print(len(n), 'AndroidManifest.xml' in n, 'resources.arsc' in n)"

# 检查签名 scheme（v2/v3）
apksigner verify --verbose app/build/outputs/apk/release/app-release.apk
```
