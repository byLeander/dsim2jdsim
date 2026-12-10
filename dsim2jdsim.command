#!/bin/sh
# Doppelklick: .dsim waehlen. Oder: dsim2jdsim.command datei.dsim
here=$(cd "$(dirname "$0")" && pwd)
exec java -cp "$here/jds-2.5.2.jar" "$here/Convert.java" "$@"
