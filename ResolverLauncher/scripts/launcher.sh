#!/usr/bin/env bash
#
# Linux (or any Unix): open the resolver launcher window.
#   ./launcher.sh              open the window
#   ./launcher.sh convert ...  convert an OJ export from the command line
#                              (run "./launcher.sh convert" alone to see the options)
#

cd "$(dirname "${BASH_SOURCE[0]}")" || exit 1

if ! command -v java >/dev/null 2>&1; then
	echo "需要先安装 Java 17 或更高版本 (Java 17 or newer is required)"
	exit 1
fi

exec java -cp "lib/*" org.icpc.tools.resolver.launcher.Main "$@"
