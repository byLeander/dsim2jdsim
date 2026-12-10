import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import javax.swing.JOptionPane;

import lc.kra.jds.Locatable;
import lc.kra.jds.Simulation;
import lc.kra.jds.components.*;
import lc.kra.jds.components.buildin.alu.FullAdder;
import lc.kra.jds.components.buildin.converter.ByteToSevenSegmentConverter;
import lc.kra.jds.components.buildin.display.BinaryDisplay;
import lc.kra.jds.components.buildin.display.SevenSegmentDisplay;
import lc.kra.jds.components.buildin.gate.*;
import lc.kra.jds.components.buildin.general.Junction;
import lc.kra.jds.components.buildin.general.Text;
import lc.kra.jds.components.buildin.memory.BitMemory;
import lc.kra.jds.components.buildin.switches.*;
import lc.kra.jds.contacts.*;

/** Converts Windows DigitalSimulator (.dsim) circuits into JDigitalSimulator (.jdsim) circuits. */
public class Convert {
    static final double SCALE = 0.8;
    static final int MARGIN = 20;

    // ---------------------------------------------------------------- reading .dsim

    /** A pin. Coordinates are .dsim units: x grows to the right, y is negative downwards. */
    static class Pin {
        int left, y1, right, y2;
        boolean output, inverted;
        /** the JDS contacts this pin turned into: one output, or any number of inputs */
        final List<Contact> contacts = new ArrayList<>();

        int midX() { return (left + right) / 2; }
        int midY() { return (y1 + y2) / 2; }
        boolean touches(Point p) {
            return (p.x == left || p.x == right) && Math.abs(midY() - p.y) <= 2
                    || (p.y == y1 || p.y == y2) && Math.abs(midX() - p.x) <= 2;
        }
    }

    static class Node {
        String type;
        int left, top, right, bottom;
        final List<Pin> in = new ArrayList<>(), out = new ArrayList<>(), select = new ArrayList<>();
    }

    static class Label {
        String text;
        int left, top, right, bottom; // the box the text fills in the original
    }

    static class Circuit {
        int width, height, objects;
        final List<Node> nodes = new ArrayList<>();
        final List<List<Point>> links = new ArrayList<>();
        final List<Label> labels = new ArrayList<>();
    }

    private static byte[] data;
    private static String raw; // one char per byte, for regex searches

    private static int u16(int at) { return (data[at] & 255) | (data[at + 1] & 255) << 8; }
    private static int i32(int at) { return u16(at) | u16(at + 2) << 16; }

    private static boolean isRect(int at) {
        int l = i32(at), y1 = i32(at + 4), r = i32(at + 8), y2 = i32(at + 12);
        return l >= 0 && l < r && r < 30000 && y2 > -30000 && y2 < y1 && y1 <= 0;
    }

    private static List<Integer> find(String regex, int from, int to) {
        List<Integer> hits = new ArrayList<>();
        Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(raw).region(from, to);
        m.useTransparentBounds(true);
        while (m.find()) hits.add(m.start());
        return hits;
    }

    static Circuit read(Path file) throws IOException {
        data = Files.readAllBytes(file);
        raw = new String(data, StandardCharsets.ISO_8859_1);
        if (data.length < 10 || !raw.contains("CElectric"))
            throw new IOException(file.getFileName() + " ist keine DigitalSimulator-Datei.");

        Circuit c = new Circuit();
        c.width = i32(0);
        c.height = i32(4);
        c.objects = u16(8); // parts, links and texts according to the file

        List<Integer> nodeStarts = new ArrayList<>();
        for (int at : find("(?=.{16}[\\x0e\\x4e]\\x00\\x00\\x00\\x01\\x00.\\x00)", 0, data.length))
            if (isRect(at)) nodeStarts.add(at);

        for (int n = 0; n < nodeStarts.size(); n++) {
            int start = nodeStarts.get(n);
            int end = n + 1 < nodeStarts.size() ? nodeStarts.get(n + 1) : data.length;
            Node node = new Node();
            node.left = i32(start);
            node.top = i32(start + 4);
            node.right = i32(start + 8);
            node.bottom = i32(start + 12);
            node.type = typeOf(start, end);
            for (int at : find("(?=.{16}.{6}(?:.\\x00){4}\\x02\\x00\\x00\\x00)", start, end)) {
                if (!isRect(at)) continue;
                Pin p = new Pin();
                p.left = i32(at);
                p.y1 = i32(at + 4);
                p.right = i32(at + 8);
                p.y2 = i32(at + 12);
                p.inverted = data[at + 34] == 1;
                p.output = data[at + 42] == 1;
                if (p.output) node.out.add(p);
                else if (node.type.equals("OBJ_MULTIPLEXER") && p.midX() > node.left + 40) node.select.add(p);
                else node.in.add(p);
            }
            Comparator<Pin> topDown = Comparator.comparingInt(p -> -p.midY());
            node.in.sort(topDown);
            node.out.sort(topDown);
            node.select.sort(Comparator.comparingInt(Pin::midX));
            c.nodes.add(node);
        }

        // a link ends with: WORD count, count/2 points, then this fixed trailer
        for (int end : find("\\x0e\\x00\\x00\\x00\\x37\\x9b\\x87\\x00", 0, data.length)) {
            for (int count = 4; count < 400 && end - 4 * count - 2 > 0; count += 2) {
                int at = end - 4 * count - 2;
                if (u16(at) != count) continue;
                List<Point> points = new ArrayList<>();
                for (int k = 0; k < count; k += 2)
                    points.add(new Point(i32(at + 2 + 4 * k), i32(at + 6 + 4 * k)));
                if (points.stream().allMatch(p -> p.x >= 0 && p.x < 30000 && p.y <= 0 && p.y > -30000)) {
                    c.links.add(points);
                    break;
                }
            }
        }

        // free text: rect, 1e 00 00 00, length byte, characters, font weight 90 01
        for (int at : find("(?=.{16}\\x1e\\x00\\x00\\x00)", 0, data.length)) {
            int length = data[at + 20] & 255;
            if (!isRect(at) || at + 23 + length > data.length || u16(at + 21 + length) != 400) continue;
            Label label = new Label();
            label.text = new String(data, at + 21, length, StandardCharsets.ISO_8859_1);
            label.left = i32(at);
            label.top = i32(at + 4);
            label.right = i32(at + 8);
            label.bottom = i32(at + 12);
            c.labels.add(label);
        }
        return c;
    }

    private static String typeOf(int from, int to) {
        String segment = raw.substring(from, to);
        // gates and switches carry the name of their symbol file, plugins their key
        Matcher m = Pattern.compile("OBJ_[A-Z0-9_]+|4-Bit Volladdierer|Latch 8-Bit transparent|Numeric-Display|Byte-Display"
                + "|LED-Bar \\(|HEXKeyboard|\\x03GND|\\x04High").matcher(segment);
        if (!m.find()) return "unbekannt";
        String type = m.group();
        if (type.equals("\u0003GND")) return "GND";
        if (type.equals("\u0004High")) return "VCC";
        return type;
    }

    // ---------------------------------------------------------------- building .jdsim

    private final Circuit circuit;
    private final Simulation simulation = new Simulation();
    final List<String> warnings = new ArrayList<>();

    Convert(Circuit circuit) { this.circuit = circuit; }

    private static int sx(double x) { return MARGIN + (int) Math.round(x * SCALE); }
    private static int sy(double y) { return MARGIN + (int) Math.round(-y * SCALE); }

    private <T extends Component> T place(T component, int x, int y) throws Exception {
        component.setLocation(new Point(Math.max(0, x), Math.max(0, y)));
        simulation.addComponent(component);
        return component;
    }

    /** places a component centred on the original node */
    private <T extends Component> T centred(T component, Node n) throws Exception {
        Dimension size = component.getSize();
        return place(component, sx((n.left + n.right) / 2.0) - size.width / 2,
                sy((n.top + n.bottom) / 2.0) - size.height / 2);
    }

    private static void configure(Configurable component, Class<?> valueType, Object value) throws Exception {
        Map<Configurable.Option, Object> configuration = new HashMap<>(component.getConfiguration());
        for (Configurable.Option option : component.getOptions())
            if (valueType.isInstance(configuration.get(option))) configuration.put(option, value);
        component.setConfiguration(configuration);
    }

    private static Contact[] contacts(Component c) { return ((Sociable) c).getContacts(); }

    private static List<Contact> inputs(Component c) {
        return Arrays.stream(contacts(c)).filter(x -> x instanceof InputContact).toList();
    }

    private static List<Contact> outputs(Component c) {
        return Arrays.stream(contacts(c)).filter(x -> x instanceof OutputContact).toList();
    }

    /** a wire registers itself at both contacts; JDS does not list it as a component */
    private static Wire connect(Contact from, Contact to) throws Exception {
        return new Wire(from, to);
    }

    private static void map(List<Pin> pins, List<Contact> contacts) {
        if (pins.size() != contacts.size())
            throw new IllegalStateException(pins.size() + " Pins, aber " + contacts.size() + " Anschlüsse");
        for (int i = 0; i < pins.size(); i++) pins.get(i).contacts.add(contacts.get(i));
    }

    private Text text(String content, int x, int y) throws Exception {
        Text text = new Text();
        configure(text, String.class, content);
        return place(text, x, y);
    }

    /** the original letters are far larger: put the smaller text mid-height in their box, next to the nearest part */
    private void label(Label l) throws Exception {
        Node near = circuit.nodes.stream().min(Comparator.comparingDouble(n -> Math.hypot(
                Math.max(0, Math.max(n.left - l.right, l.left - n.right)),
                Math.max(0, Math.max(n.bottom - l.top, l.bottom - n.top))))).orElse(null);
        Text text = text(l.text, 0, 0);
        Dimension size = text.getSize();
        int x = near == null ? sx(l.left) : sx((near.left + near.right) / 2.0) - size.width / 2;
        Rectangle at = new Rectangle(within(x, sx(l.left), sx(l.right) - size.width),
                Math.max(0, sy((l.top + l.bottom) / 2.0) - size.height / 2), size.width, size.height);
        // parts are drawn differently here: a text that would end up on top of one moves above it
        for (Component part : simulation.getAllComponents()) {
            Rectangle covered = new Rectangle(part.getLocation(), part.getSize());
            if (part != text && at.intersects(covered)) at.y = Math.max(0, covered.y - at.height);
        }
        text.setLocation(at.getLocation());
    }

    /** value limited to min..max, or the middle of the two if the text is larger than its box */
    private static int within(int value, int min, int max) {
        return Math.max(0, min > max ? (min + max) / 2 : Math.max(min, Math.min(max, value)));
    }

    private AbstractGate gate(String type, boolean inverted, int inputCount) throws Exception {
        AbstractGate gate = switch (type) {
            case "AND", "NAND" -> inverted || type.equals("NAND") ? new NandGate() : new AndGate();
            case "OR", "NOR" -> inverted || type.equals("NOR") ? new NorGate() : new OrGate();
            case "XOR", "XNOR" -> inverted || type.equals("XNOR") ? new XnorGate() : new XorGate();
            default -> throw new IllegalStateException(type);
        };
        if (inputCount != 2) configure(gate, Integer.class, inputCount);
        return gate;
    }

    private void build(Node n) throws Exception {
        switch (n.type) {
            case "OBJ_AND", "OBJ_NAND", "OBJ_OR", "OBJ_NOR", "OBJ_XOR", "OBJ_XNOR" -> {
                AbstractGate g = centred(gate(n.type.substring(4), n.out.get(0).inverted, n.in.size()), n);
                map(n.in, inputs(g));
                map(n.out, outputs(g));
            }
            case "OBJ_NOT" -> {
                NotGate g = centred(new NotGate(), n);
                map(n.in, inputs(g));
                map(n.out, outputs(g));
            }
            case "OBJ_POWER" -> map(n.out, outputs(centred(new Switch(), n)));
            case "OBJ_POWERTASTER" -> map(n.out, outputs(centred(new PushSwitch(), n)));
            case "OBJ_TAKT" -> map(n.out, outputs(centred(new Clock(), n)));
            case "GND" -> map(n.out, outputs(centred(new Gnd(), n)));
            case "VCC" -> map(n.out, outputs(centred(new Vcc(), n)));
            case "OBJ_LED", "LED-Bar (" -> {
                for (Pin pin : n.in) {
                    BinaryDisplay led = place(new BinaryDisplay(), sx(pin.right), sy(pin.midY()) - 10);
                    pin.contacts.add(inputs(led).get(0));
                }
            }
            case "Latch 8-Bit transparent" -> {
                BitMemory memory = new BitMemory();
                configure(memory, Integer.class, n.out.size());
                centred(memory, n);
                map(n.in, inputs(memory)); // first pin is the enable, like BitMemory's L
                map(n.out, outputs(memory));
            }
            case "4-Bit Volladdierer" -> adder(n);
            case "Numeric-Display" -> digit(n, n.in, sx(n.left));
            case "Byte-Display" -> {
                // pins top down are bit 0..7; the left digit shows the high half
                digit(n, n.in.subList(4, 8), sx(n.left));
                digit(n, n.in.subList(0, 4), sx(n.left) + 160);
            }
            case "HEXKeyboard" -> {
                String[] names = { "1", "2", "4", "8", "Taste" };
                for (int i = 0; i < n.out.size(); i++) {
                    Pin pin = n.out.get(i);
                    Component key = i < 4 ? new Switch() : new PushSwitch();
                    place(key, sx(pin.left) - 30, sy(pin.midY()) - 14);
                    pin.contacts.add(outputs(key).get(0));
                    text(names[i], sx(pin.left) - 70, sy(pin.midY()) - 8);
                }
            }
            case "OBJ_MULTIPLEXER" -> multiplexer(n);
            default -> {
                warnings.add("Baustein \"" + n.type + "\" wird nicht unterstützt (als Platzhalter eingefügt).");
                text("?? " + n.type, sx(n.left), sy(n.top));
            }
        }
    }

    /** one hex digit: four pins, lowest bit first, feeding a decoder and a seven segment display */
    private void digit(Node n, List<Pin> pins, int x) throws Exception {
        int y = sy((n.top + n.bottom) / 2.0) - 42;
        ByteToSevenSegmentConverter decoder = place(new ByteToSevenSegmentConverter(), x, y);
        SevenSegmentDisplay display = place(new SevenSegmentDisplay(), x + 90, y);
        map(pins, inputs(decoder));
        for (int i = 0; i < outputs(decoder).size(); i++)
            connect(outputs(decoder).get(i), inputs(display).get(i));
    }

    /** A1..D1, A2..D2, carry in -> S0..S3, carry out, as a chain of four full adders */
    private void adder(Node n) throws Exception {
        Contact carry = null;
        for (int bit = 0; bit < 4; bit++) {
            Pin sum = n.out.get(bit);
            FullAdder adder = place(new FullAdder(), sx((n.left + n.right) / 2.0) - 25, sy(sum.midY()) - 25);
            List<Contact> in = inputs(adder), out = outputs(adder);
            n.in.get(bit).contacts.add(in.get(0));
            n.in.get(bit + 4).contacts.add(in.get(1));
            if (bit == 0) n.in.get(8).contacts.add(in.get(2));
            else connect(carry, in.get(2));
            sum.contacts.add(out.get(0));
            carry = out.get(1);
        }
        n.out.get(4).contacts.add(carry);
    }

    /** data pins top down are addresses 0.., the leftmost select pin is the lowest address bit */
    private void multiplexer(Node n) throws Exception {
        // multiplexers stacked on top of each other would be unreadable once expanded: move them below
        long below = circuit.nodes.subList(0, circuit.nodes.indexOf(n)).stream().filter(o -> o.type.equals(n.type)
                && Math.abs(o.left - n.left) < 20 && Math.abs(o.top - n.top) < 20).count();
        int bits = n.select.size(), x = sx(n.left), y = sy(n.top) + (int) below * 560;
        List<Contact> plain = new ArrayList<>(), negated = new ArrayList<>();
        for (int s = 0; s < bits; s++) {
            // the select signal feeds an inverter pair, giving both polarities from one pin
            NotGate first = place(new NotGate(), x + s * 60, y - 110);
            NotGate second = place(new NotGate(), x + s * 60, y - 55);
            n.select.get(s).contacts.add(inputs(first).get(0));
            connect(outputs(first).get(0), inputs(second).get(0));
            negated.add(outputs(first).get(0));
            plain.add(outputs(second).get(0));
        }
        AbstractGate or = place(gate("OR", false, n.in.size()), x + 80, y + (n.top - n.out.get(0).midY()) * 4 / 5 - 24);
        for (int d = 0; d < n.in.size(); d++) {
            Pin pin = n.in.get(d);
            AbstractGate and = place(gate("AND", false, bits + 1), x, y + (n.top - pin.midY()) * 4 / 5 - 24);
            pin.contacts.add(inputs(and).get(0));
            for (int s = 0; s < bits; s++)
                connect((d >> s & 1) == 1 ? plain.get(s) : negated.get(s), inputs(and).get(s + 1));
            connect(outputs(and).get(0), inputs(or).get(d));
        }
        map(n.out, outputs(or));
    }

    private List<Pin> pinsAt(Point p) {
        List<Pin> hits = new ArrayList<>();
        for (Node n : circuit.nodes)
            for (List<Pin> pins : List.of(n.in, n.out, n.select))
                for (Pin pin : pins)
                    if (pin.touches(p)) hits.add(pin);
        // parts stacked almost on top of each other: the exact pin wins
        hits.sort(Comparator.comparingInt(pin -> Math.min(Math.abs(pin.midY() - p.y), Math.abs(pin.midX() - p.x))));
        return hits;
    }

    private static Point location(Contact c) {
        Point component = c.getComponent().getLocation(), contact = ((Locatable) c).getLocation();
        return new Point(component.x + contact.x, component.y + contact.y);
    }

    private void link(List<Point> points) throws Exception {
        List<Point> path = new ArrayList<>(points);
        Pin source = pinsAt(path.get(0)).stream().filter(p -> p.output).findFirst().orElse(null);
        if (source == null) {
            Collections.reverse(path);
            source = pinsAt(path.get(0)).stream().filter(p -> p.output).findFirst().orElse(null);
        }
        Pin target = pinsAt(path.get(path.size() - 1)).stream().filter(p -> !p.output).findFirst().orElse(null);
        if (source == null || target == null || source.contacts.isEmpty() || target.contacts.isEmpty()) {
            warnings.add("Eine Leitung bei " + points.get(0).x + "/" + -points.get(0).y
                    + " konnte nicht angeschlossen werden.");
            return;
        }
        Contact from = source.contacts.get(0);
        for (Contact to : target.contacts) {
            if (to.isWired()) {
                warnings.add("Ein Eingang hat mehrere Zuleitungen, nur die erste wurde übernommen.");
                continue;
            }
            // each wire has one vertical segment; longer paths get a junction per extra vertical segment
            Contact start = from;
            List<Integer> verticals = new ArrayList<>();
            for (int i = 0; i + 1 < path.size(); i++)
                if (path.get(i).x == path.get(i + 1).x && path.get(i).y != path.get(i + 1).y) verticals.add(i);
            for (int v = 0; v + 1 < verticals.size(); v++) {
                Point a = path.get(verticals.get(v) + 1), b = path.get(verticals.get(v + 1));
                Junction junction = place(new Junction(), sx((a.x + b.x) / 2.0) - 10, sy(a.y) - 10);
                route(connect(start, junction.input), path.get(verticals.get(v)).x);
                start = junction.output;
            }
            route(connect(start, to), verticals.isEmpty() ? null : path.get(verticals.get(verticals.size() - 1)).x);
        }
    }

    private void route(Wire wire, Integer dsX) {
        if (dsX != null) {
            Point from = location(wire.getSource()), to = location(wire.getTarget());
            wire.setPreferredLocation(new Point(sx(dsX), (from.y + to.y) / 2));
        }
    }

    Simulation build() throws Exception {
        for (Node n : circuit.nodes) {
            try {
                build(n);
            } catch (IllegalStateException | IndexOutOfBoundsException e) {
                warnings.add("Baustein \"" + n.type + "\" hat eine unerwartete Pinbelegung: " + e.getMessage());
            }
        }
        for (List<Point> points : circuit.links) link(points);
        for (Label label : circuit.labels) label(label);
        int missing = circuit.objects - circuit.nodes.size() - circuit.links.size() - circuit.labels.size();
        if (missing > 0) warnings.add(missing + " Objekt(e) konnten nicht gelesen werden und fehlen im Ergebnis.");
        Dimension size = simulation.properties.size;
        int width = Math.max(size.width, sx(circuit.width) + MARGIN);
        int height = Math.max(size.height, sy(-circuit.height) + MARGIN);
        for (Component component : simulation.getAllComponents())
            height = Math.max(height, component.getLocation().y + component.getSize().height + MARGIN);
        simulation.properties.size = new Dimension(width, height);
        return simulation;
    }

    /** writes next to the input, never overwriting an existing file */
    static Path target(Path source) {
        String name = source.getFileName().toString().replaceFirst("(?i)\\.dsim$", "");
        Path target = source.resolveSibling(name + ".jdsim");
        for (int i = 2; Files.exists(target); i++) target = source.resolveSibling(name + " " + i + ".jdsim");
        return target;
    }

    static String convert(Path source) throws Exception {
        Convert converter = new Convert(read(source));
        Simulation simulation = converter.build();
        simulation.properties.circuit.name = source.getFileName().toString().replaceFirst("(?i)\\.dsim$", "");
        Path target = target(source);
        try (OutputStream out = Files.newOutputStream(target)) {
            simulation.writeSimulation(out);
        }
        StringBuilder report = new StringBuilder("Gespeichert: " + target);
        report.append("\n").append(converter.circuit.nodes.size()).append(" Bausteine, ")
                .append(converter.circuit.links.size()).append(" Leitungen");
        for (String warning : new LinkedHashSet<>(converter.warnings))
            report.append("\nWarnung (").append(Collections.frequency(converter.warnings, warning))
                    .append("x): ").append(warning);
        return report.toString();
    }

    public static void main(String[] args) throws Exception {
        boolean gui = args.length == 0;
        List<Path> files = new ArrayList<>();
        for (String arg : args) files.add(Path.of(arg).toAbsolutePath());
        if (gui) {
            FileDialog dialog = new FileDialog((java.awt.Frame) null, "DigitalSimulator-Datei wählen (.dsim)");
            dialog.setMultipleMode(true);
            dialog.setFilenameFilter((dir, name) -> name.toLowerCase().endsWith(".dsim"));
            // Windows ignores the filename filter, but takes a wildcard as file name
            if (System.getProperty("os.name").startsWith("Windows")) dialog.setFile("*.dsim");
            dialog.setVisible(true);
            for (File file : dialog.getFiles()) files.add(file.toPath());
        }
        StringBuilder report = new StringBuilder();
        boolean failed = false;
        for (Path file : files) {
            try {
                report.append(convert(file)).append("\n\n");
            } catch (Exception e) {
                failed = true;
                report.append(file.getFileName()).append(": ").append(e.getMessage()).append("\n\n");
            }
        }
        System.out.print(report);
        if (gui && !files.isEmpty()) JOptionPane.showMessageDialog(null, report.toString().trim());
        System.exit(failed ? 1 : 0);
    }
}
