#!/bin/sh
# Linux (Ubuntu, Arch): sh dsim2jdsim.sh [datei.dsim ...]
# Holt beim ersten Start den Converter neben dieses Skript. Ohne git, ohne Systemupdate.
set -e
here=$(cd "$(dirname "$0")" && pwd)
PATH="$PATH:/usr/lib/jvm/default/bin" # Arch setzt das erst nach erneutem Anmelden

if ! command -v javac >/dev/null; then
    if command -v pacman >/dev/null; then sudo pacman -S --needed jdk-openjdk
    elif command -v apt-get >/dev/null; then sudo apt-get install default-jdk
    else echo "Bitte ein JDK ab Version 17 installieren." >&2; exit 1
    fi
fi

fetch() { # Dateiname, Adresse
    [ -f "$here/$1" ] && return
    if command -v curl >/dev/null; then curl -fL -o "$here/$1.part" "$2"
    else wget -O "$here/$1.part" "$2"
    fi
    mv "$here/$1.part" "$here/$1"
}
fetch Convert.java https://raw.githubusercontent.com/byLeander/dsim2jdsim/main/Convert.java
fetch jds-2.5.2.jar https://github.com/kristian/JDigitalSimulator/releases/download/2.5.2/jds-2.5.2.jar

exec java -cp "$here/jds-2.5.2.jar" "$here/Convert.java" "$@"
