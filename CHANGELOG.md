# 更新记录

## Unreleased

- 官网源码和发布流程统一迁入网站仓库。

- Restore the original transfer guide, download layout, and screenshot viewer.

- 官网随浏览器宽高铺开，适配大屏、超宽、平板和手机横竖屏，并完整保留内容与操作入口。
- Add one required Android CI job for existing release unit tests, lint and APK compilation without device, server or publishing access.

- 统一默认分支 PR 保护、squash 合并和远程分支自动删除，本地分支与 worktree 沿用现有归档流程。
- 使用 Cloudflare 自定义域名接管旧 Sites 的 CNAME 入口，并记录原 DNS 回退目标。

- 官网迁移到 Cloudflare，保留原域名、全部 APK 下载路径与文件字节。
- 官网与 README 以手机直接下载 APK、手动配置和首次分享为主，移除 Agent 安装提示词与复制入口；安装说明改为面向用户的手机步骤。

## 1.1.2 · 2026-12-28

- 自动发现附近的 Mac，登录后可选共享文件夹，保存前验证写入、改名和清理权限。
- 首次分享保留已选文件，设置完成后继续发送。支持手动输入 SMB 地址及在已授权目录内创建「手机收件箱」。
- 优化设备列表、文件名预览、多选与进度显示。从系统分享直接进入进度页，3 秒内成功且通知可用时自动返回。
- Mac 继续使用系统文件共享。可选已公证的设置助手 1.1 或终端脚本，配置码不含密码。

## 1.1.1 · 2026-10-12

- 大文件上传采用最多 1 MiB 分块、4 个有界在途请求；所有写入确认后才完成文件改名。
- 使用平台 AES-CMAC 加速签名，不支持时回退原实现；保留服务器要求的 SMB 签名。
- 为写请求预留独立缓冲，减少序列化扩容和临时内存分配。
- 系统分享总大小达到 32 MiB 或大小未知时，自动显示专用进度页，传输期间保持亮屏；请保持页面前台、不要锁屏。小文件沿用通知流程。
- 官网更新下载、真实进度页截图、使用说明和带测试条件的性能数据。

指定 vivo / Mac 局域网条件下，256 MiB 内部计时由约 25.4 秒降至 2.8–3.2 秒；1 GiB 为 9.49–9.66 秒。详见 [性能说明](docs/performance.md)。没有断点续传，后台锁屏可靠性与跨设备速度不作承诺。

Android 内部版本号为 9，沿用之前官网下载包的签名以支持覆盖升级。
