# dsim2jdsim

Wandelt Schaltungen aus dem Windows-Programm DigitalSimulator (`.dsim`) in Schaltungen für
[JDigitalSimulator](https://github.com/kristian/JDigitalSimulator) (`.jdsim`) um.

## Einrichten

1. Java (JDK) ab Version 17 installieren (getestet mit OpenJDK 27 auf macOS).
2. `jds-2.5.2.jar` aus den [Releases von JDigitalSimulator](https://github.com/kristian/JDigitalSimulator/releases)
   in diesen Ordner legen.

## Linux: ein Befehl

Installiert Java und die GitHub-CLI, holt den Converter und die JDS-Datei und startet die Dateiauswahl.
Weil das Repository privat ist, fragt `gh` beim ersten Mal nach der Anmeldung.

Ubuntu:

```bash
sudo apt update && sudo apt install -y default-jdk gh curl && { gh auth status || gh auth login; } && gh repo clone byLeander/dsim2jdsim && cd dsim2jdsim && curl -LO https://github.com/kristian/JDigitalSimulator/releases/download/2.5.2/jds-2.5.2.jar && ./dsim2jdsim.command
```

Arch Linux (`-Syu` aktualisiert dabei auch das System):

```bash
sudo pacman -Syu --needed jdk-openjdk github-cli curl && { gh auth status || gh auth login; } && gh repo clone byLeander/dsim2jdsim && cd dsim2jdsim && curl -LO https://github.com/kristian/JDigitalSimulator/releases/download/2.5.2/jds-2.5.2.jar && ./dsim2jdsim.command
```

Später reicht `./dsim2jdsim.command` im Ordner `dsim2jdsim`.

## Benutzen

Doppelklick auf `dsim2jdsim.command` und eine oder mehrere `.dsim`-Dateien auswählen, oder im Terminal:

```bash
./dsim2jdsim.command schaltung.dsim
```

Die `.jdsim` landet neben der Eingabedatei. Vorhandene Dateien werden nicht überschrieben.

## Unterstützte Bausteine

Gatter (AND, OR, NOT, NAND, NOR, XOR, XNOR), Schalter, Taster, Takt, GND, VCC, LED, LED-Balken,
8-Bit-Latch (transparent), 4-Bit-Volladdierer, Multiplexer, HEX-Tastatur, Numeric-Display, Byte-Display
und Beschriftungen. Andere Bausteine erscheinen als `??`-Platzhalter mit Warnung.

Addierer, Multiplexer, HEX-Tastatur und Anzeigen werden aus Standardteilen von JDigitalSimulator
zusammengesetzt und sehen deshalb anders aus als im Original.

## Grenzen

- Die Auswahllogik des Multiplexers ist aus einer Beispielschaltung abgeleitet, nicht dokumentiert.
- Takt, Taster, NAND und XNOR sind nicht an einer Schaltung getestet.
