# ICPC 滚榜启动器

给 ICPC Resolver 加的图形界面和学校 OJ 数据转换器，用于校内比赛结束后的滚榜。
在窗口里选好数据、设好奖项和参数，点一下就开始滚榜，不用再敲命令。

## 功能

- **图形界面**：中文界面，覆盖 Resolver 的全部命令行参数（手动起始名次、速度、分界线、显示屏幕、字体、队名格式等），可保存和读取多套配置。
- **OJ 数据转换**：直接读取学校 OJ 导出的 `submissions.csv` 和 `standings.csv`，生成 Resolver 能用的比赛数据。
- **与官方榜一致**：按 OJ 的规则计分（按秒计罚时，编译错误也罚时），生成后逐人核对题数、罚时、顺序和名次；不一致就不允许开始滚榜。
- **打星选手**：显示但不评奖，名次显示 `*` 且不占名次号。
- **奖项**：金银铜牌或一二三等奖，名额按人数或按比例，另有一血和冠军展示。
- **图标**：正式选手显示校徽，打星选手显示星星，都可以替换。
- **跨平台**：macOS、Windows、Linux，需要 Java 17 或更高版本。

## 用法

1. 构建发行包（需要 Java 17+ 和 Ant）：

   ```bash
   for m in SWTLauncher ContestModel PresCore PresContest Resolver; do (cd $m && ant jar); done
   (cd ResolverLauncher && ant dist)
   ```

   生成的 `dist/resolver-launcher-*.zip` 就是完整的发行包，解压即可使用。

2. 双击启动：macOS 用 `launcher.command`，Windows 用 `launcher.bat`，Linux 用 `./launcher.sh`。
3. 在“比赛数据”页选择 `submissions.csv`（`standings.csv` 会自动填上），核对比赛开始时间、时长和封榜时长。
4. 按需调整奖项和滚榜参数，可以先点“预览结果…”查看最终排名和获奖名单（请勿投屏）。
5. 点“生成并滚榜”。滚榜时按空格前进、`r` 后退、Ctrl-Q 退出。

数据格式、计分规则、命令行用法等详细说明见 [ResolverLauncher/README.md](ResolverLauncher/README.md)。

## 上游

本项目 fork 自 [icpctools/icpctools](https://github.com/icpctools/icpctools)，遵循其 [ICPC Software License](LICENSE)。
