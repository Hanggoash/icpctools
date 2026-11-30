#!/bin/bash
#
# macOS: double-click to open the resolver launcher window.
#

cd "$(dirname "$0")" || exit 1

if ! command -v java >/dev/null 2>&1 || ! java -version >/dev/null 2>&1; then
	echo "需要先安装 Java 17 或更高版本，例如: brew install --cask temurin@21"
	read -r -p "按回车键关闭…"
	exit 1
fi

java -Dapple.awt.application.name="ICPC 滚榜启动器" -cp "lib/*" org.icpc.tools.resolver.launcher.Main "$@" &
