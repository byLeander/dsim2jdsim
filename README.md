# dsim2jdsim

Wandelt Schaltungen aus dem Windows-Programm DigitalSimulator (`.dsim`) in Schaltungen für
[JDigitalSimulator](https://github.com/kristian/JDigitalSimulator) (`.jdsim`) um.

## Einrichten

1. Java (JDK) ab Version 17 installieren (getestet mit OpenJDK 27 auf macOS).
2. `jds-2.5.2.jar` aus den [Releases von JDigitalSimulator](https://github.com/kristian/JDigitalSimulator/releases)
   in diesen Ordner legen.

## Linux

Nur `dsim2jdsim.sh` herunterladen und starten. Das Skript holt sich den Converter und die JDS-Datei selbst;
Git ist nicht nötig und das System wird nicht aktualisiert. Nur wenn kein JDK da ist, installiert es eines.

Ubuntu:

```bash
wget https://raw.githubusercontent.com/byLeander/dsim2jdsim/main/dsim2jdsim.sh && sh dsim2jdsim.sh
```

Arch Linux:

```bash
curl -O https://raw.githubusercontent.com/byLeander/dsim2jdsim/main/dsim2jdsim.sh && sh dsim2jdsim.sh
```

Später reicht `sh dsim2jdsim.sh`, auch mit Dateien dahinter.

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
