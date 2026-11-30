# ICPC 滚榜启动器（Resolver Launcher）

给 ICPC Resolver 套的图形界面：选好比赛数据、设好奖项和滚榜参数，点“生成并滚榜”即可，不用再敲命令。
同时支持把学校 OJ 导出的 CSV 转换成 Resolver 能读的比赛数据，并核对结果与 OJ 官方榜完全一致。

## 使用

1. 安装 Java 17 或更高版本。
2. 从 [Releases](https://github.com/Hanggoash/icpctools/releases) 下载发行包 `resolver-launcher-*.zip`，解压后双击启动
   （启动脚本要在解压出来的文件夹里运行，不能直接用仓库里 `ResolverLauncher/scripts` 下的那份）：
   - macOS：`launcher.command`（首次打开如被拦截，右键 → 打开）
   - Windows：`launcher.bat`
   - Linux：`./launcher.sh`
3. 在“比赛数据”页选择 `submissions.csv` 和 `standings.csv`（选一个会自动填上同文件夹里的另一个），
   核对预填的开始时间、时长、封榜时长，设置各类别选手的处理方式。
4. 在“奖项与图标”“滚榜参数”页按需调整，点“预览结果…”可以先看最终排名和获奖名单（请勿投屏）。
5. 点“生成并滚榜”。生成的数据放在 CSV 旁边的 `resolver-output/` 文件夹。

滚榜时的按键：空格 / `f` 前进一步，`r` / `b` 后退一步，`0` 回到开头，`+` / `-` 调速，Ctrl-Q 退出。

## OJ 数据格式

按表头名字找列，列的顺序无所谓。

- `submissions.csv`（每次提交一行）：必需 `提交时间`（`yyyy-MM-dd HH:mm:ss`）、`题目编号`（如 `A(10489)`）、
  `判决结果`，以及 `邮箱`（或 `用户名`）；可选 `题目名称`、`#`。
- `standings.csv`（官方最终榜，每人一行）：必需 `email`（或 `name`）、`solved`、`penalty`、各题列 `A`、`B`…；
  可选 `姓名`、`学校`、`学院`、`note`（选手类别）、`#`，以及形如 `BJTU#` 的本校排名列。

计分规则与 OJ 一致：先比题数，再比精确到秒的罚时（每题通过时间 + 每次被拒提交 20 分钟，编译错误也算）；
显示的罚时把每题通过时间向上取整到分钟。生成后会用 Resolver 的计分模型重新算一遍，与 `standings.csv`
逐人核对（题数、罚时、顺序、名次号），不一致就不允许开始滚榜。

导出数据里没有比赛时间，启动器会自动估计：开始时间由官方榜的通过时间和对应提交的时间推算（精确到秒），
时长取官方榜最后一次通过、向上取整到半小时。比赛时间之外的提交（如赛后补题）会被忽略。
换了数据会重新估计；估计值可以手动修改，改乱了可点“按数据估计”恢复。核对不通过时，会先提示开始时间或时长是否可能填错。

## 选手类别

`note` 列的每个值是一个类别，可设为：

- **评奖**：参与评奖，图标为校徽；
- **打星**：显示但不评奖，名次显示 `*` 且不占名次号，图标为星星；
- **不显示**：不出现在滚榜中。

有 `BJTU#` 这类本校排名列时，默认把该列全是 `*` 的类别设为打星，其余为评奖。

## 奖项

金银铜牌或一二三等奖（三档，名称可改，画面上沿用金银铜配色），名额按人数或按比例。
按比例时基数为“评奖”类别中至少通过 1 题的人数，各档向上取整；卡在分界线上题数和精确罚时都相同的，都给高一档。
另可选一血（只在评奖选手中算）和第一名单独展示。

滚榜时默认在每档奖项的末尾划线：第一、二、三档分别为金、银、铜色（金银铜牌和一二三等奖都一样）。
还可以在“自定义分界线”里指定第几名下面再画一条黄线。分界线的名次只数正式选手，打星选手不计入。

## 命令行

```bash
./launcher.sh convert --submissions submissions.csv --standings standings.csv [--out 输出文件夹] \
    [--config 配置.properties] [--start "2025-12-14 13:00:00"] [--duration 240] [--freeze 60]
```

只转换并核对，不启动滚榜；生成的文件夹可以直接交给 `resolver.sh` / `resolver.bat`。

## 对 Resolver 的改动

本模块依赖对比赛模型的两处可选扩展（默认关闭，不影响标准 ICPC 规则）：

- 比赛对象 `"x_penalty_precision": "second"`：按精确到秒的罚时排名，显示时间向上取整到分钟；
- 队伍对象 `"x_unranked": true`：显示但不参与排名（名次显示 `*`，不占名次号，不算一血）。

以及 Resolver 的两个画线选项：

- `--awardLines`（新增）：在金、银、铜牌各档末尾分别画金、银、铜色的线，位置按各奖项的人数计算；
- `--advanceLine <名次>`：在第几名下面画黄线。数名次时跳过 `x_unranked` 的队伍；没有这类队伍时与原版行为相同。

## 从源码构建

一般直接下载 Releases 里的发行包即可；修改了代码时才需要自己构建（需要 Java 17+ 和 Ant）：

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)   # 或任意 Java 17+
for m in SWTLauncher ContestModel PresCore PresContest Resolver; do (cd $m && ant jar); done
(cd ResolverLauncher && ant dist)                    # 生成 dist/resolver-launcher-*.zip
```

## 第三方组件

- [FlatLaf](https://www.formdev.com/flatlaf/) 3.8，Apache License 2.0（许可证在 jar 内 `META-INF/LICENSE`）
- [Tabler Icons](https://tabler.io/icons) 的星星图标，MIT License（见 `lib/tabler-icons-LICENSE.txt`）
- 北京交通大学校徽，版权归北京交通大学所有，仅用于校内赛事展示
