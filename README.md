# dsim2jdsim

Wandelt Schaltungen aus dem Windows-Programm DigitalSimulator (`.dsim`) in Schaltungen für
[JDigitalSimulator](https://github.com/kristian/JDigitalSimulator) (`.jdsim`) um.

## Benutzen

1. [`dsim2jdsim.jar`](https://github.com/byLeander/dsim2jdsim/releases/latest/download/dsim2jdsim.jar) herunterladen.
2. Neben deine `jds-2.5.2.jar` legen (genau dieser Dateiname).
3. Doppelklick, `.dsim`-Dateien auswählen. Die `.jdsim` landet daneben, vorhandene Dateien werden nicht überschrieben.

Oder im Terminal:

```bash
java -jar dsim2jdsim.jar schaltung.dsim
```

Braucht Java 17 oder neuer. macOS blockiert die heruntergeladene Datei beim ersten Doppelklick eventuell;
dann unter Systemeinstellungen → Datenschutz & Sicherheit freigeben.

## Unterstützte Bausteine

Gatter (AND, OR, NOT, NAND, NOR, XOR, XNOR), Schalter, Taster, Takt, GND, VCC, LED, LED-Balken,
8-Bit-Latch (transparent), 4-Bit-Volladdierer, Multiplexer, HEX-Tastatur, Numeric-Display, Byte-Display
und Beschriftungen. Andere Bausteine erscheinen als `??`-Platzhalter oder fehlen, jeweils mit Warnung.

Addierer, Multiplexer, HEX-Tastatur und Anzeigen werden aus Standardteilen von JDigitalSimulator
zusammengesetzt und sehen deshalb anders aus als im Original.

- Die Auswahllogik des Multiplexers ist aus einer Beispielschaltung abgeleitet, nicht dokumentiert.
- Takt, Taster, NAND und XNOR sind nicht an einer Schaltung getestet.

## Selbst bauen

```bash
javac --release 17 -cp jds-2.5.2.jar -d build Convert.java
```

```bash
printf 'Main-Class: Convert\nClass-Path: jds-2.5.2.jar\n' > manifest.txt
```

```bash
jar --create --file dsim2jdsim.jar --manifest manifest.txt -C build .
```
