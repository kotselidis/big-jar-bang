package demo.bigjarbang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BigJarBangTest {

    @BeforeAll
    static void gpu() {
        Main.prepareGpu();
    }

    private static <T> T wait(int seconds, Supplier<T> what) throws InterruptedException {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        T t;
        while ((t = what.get()) == null && System.nanoTime() < end) {
            Thread.sleep(20);
        }
        return t;
    }

    @Test
    void aRealJvmBuildsItselfAndDoesWhatItIsAskedFor() throws Exception {
        try (var living = new Living(Yours.FIRST)) {
            var gold = wait(20, () -> living.first(Event.Kind.INSTALLED, Sky.MINE, 4, 0));
            assertNotNull(gold);
            var object = living.first(Event.Kind.CLASS, null, 0, 0);
            var yours = living.first(Event.Kind.CLASS, "Yours", 0, 0);
            assertEquals("java.lang.Object", object.name());
            assertTrue(living.first(Event.Kind.GENESIS, null, 0, 0).at() < object.at() && object.at() < yours.at() && yours.at() < gold.at());
            for (var part : List.of(Sky.HEAP, Sky.CODE, Sky.INTERPRETER, Sky.THREADS, Sky.C1, Sky.C2)) {
                assertNotNull(living.first(Event.Kind.PART, part, 0, 0), part);
            }
            assertNotNull(wait(5, () -> living.said("mark", 0)));
            var machine = java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class);
            assertEquals("G1", living.collector());
            assertTrue(living.megabytes("Heap Initial Capacity") <= living.megabytes("Heap Max Capacity") && living.megabytes("Heap Region Size") > 0);
            assertEquals(Long.parseLong(machine.getVMOption("MaxHeapSize").getValue()) >> 20, living.megabytes("Heap Max Capacity"), "it chooses for itself, as this JVM did");
            assertEquals(4, living.setup().size());

            living.ask('s');
            var surprise = wait(5, () -> living.said("surprise", 0));
            assertNotNull(wait(5, () -> living.first(Event.Kind.DEOPTIMIZED, Sky.MINE, 0, surprise.at())));

            living.ask('g');
            var done = wait(10, () -> living.said("garbage-done", 0));
            assertFalse(living.pauses(living.said("garbage", 0).at()).isEmpty());
            assertTrue(done.number(0) > 1e8);

            var sky = new Sky();
            for (int i = 0; i < living.size(); i++) {
                sky.take(living.get(i), i);
            }
            assertEquals(4, sky.mine(1e9).level);
            assertTrue(sky.classes() > 300);

            living.ask('t');
            assertNotNull(wait(60, () -> living.said("threads-done", 0)));
            var times = living.threads();
            for (int i = 0; i < 2 * Eye.COMETS; i++) {
                assertTrue(times.getAtIndex(java.lang.foreign.ValueLayout.JAVA_INT, i) > 0);
            }

            living.ask('c');
            living.ask('k');
            var measured = wait(60, () -> living.said("measured", 0) != null ? living.said("measured", 0) : living.said("gpu-failed", 0));
            assertEquals("measured", measured.what(), String.join(" ", measured.more()));
            assertTrue(measured.number(4) < 1e-3, "the GPU calculates the same");
        }
    }

    /** Plays a story without a voice, with a clock that runs faster while nothing has to be waited for. */
    private static List<String> play(int tour, Story[] last) throws Exception {
        var said = new java.util.ArrayList<String>();
        try (var living = new Living(Yours.FIRST)) {
            var story = new Story(living, new Sky(), new Narrator(), tour, false);
            last[0] = story;
            boolean calm = false;
            double now = 0;
            long end = System.nanoTime() + 90_000_000_000L;
            while (story.tour() > 0 && System.nanoTime() < end) {
                story.step(0.1, now += 0.1);
                if (story.waits() && !calm) {
                    living.ask('k');
                    calm = living.said("rested", story.asked()) != null;
                }
                var clip = story.clip();
                if (clip != null && (said.isEmpty() || !said.getLast().equals(clip.text()))) {
                    said.add(clip.text());
                }
                Thread.sleep(2);
            }
            assertEquals(0, story.tour(), String.join("\n", said));
        }
        return said;
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void aStoryIsToldToItsEnd(int tour) throws Exception {
        var last = new Story[1];
        var said = play(tour, last);
        assertEquals(tour == 1 ? 13 : tour == 2 ? 6 : 10, said.size(), String.join("\n", said));
        assertNotNull(last[0].result());
        assertTrue(said.getLast().matches(tour == 1 ? "A billion calls, in [\\d,.]+ .*" : tour == 2 ? "All cores together were [\\d.,]+ times .*" : "(The graphics|This time).*"), said.getLast());
    }

    /** Every button at the bottom has something to say, also when it is pressed again. */
    @Test
    void everyMomentIsNarrated() throws Exception {
        try (var living = new Living(Yours.FIRST)) {
            var story = new Story(living, new Sky(), new Narrator(), 0, false);
            double now = 0;
            for (String moment : List.of("s 5 This is called deopt", "s 2 This time, no bet", "g 5 The program made", "t 4 A million threads", "m 4 All cores together", "c 8 (The graphics|This time)", "c 5 (The graphics|This time)")) {
                char wish = moment.charAt(0);
                long end = System.nanoTime() + 60_000_000_000L;
                while (!story.free() && System.nanoTime() < end) {
                    story.step(0.1, now += 0.1);
                    Thread.sleep(2);
                }
                story.tell(wish, false);
                assertTrue(story.tour() > 3, moment);
                var said = new java.util.ArrayList<String>();
                while (story.tour() > 0 && System.nanoTime() < end) {
                    story.step(0.1, now += 0.1);
                    if (story.waits() && living.said("rested", story.asked()) == null && "mc".indexOf(wish) >= 0) {
                        living.ask('k');
                    }
                    var clip = story.clip();
                    if (clip != null && (said.isEmpty() || !said.getLast().equals(clip.text()))) {
                        said.add(clip.text());
                    }
                    Thread.sleep(2);
                }
                assertEquals(Integer.parseInt(moment.substring(2, 3)), said.size(), moment + ": " + String.join("\n", said));
                assertTrue(said.getLast().matches(moment.substring(4) + ".*"), said.getLast());
                assertNotNull(story.result(), moment);
            }
        }
    }

    /** The bits come from the memory of the other JVM, so they must agree with what Java says about the same object. */
    @Test
    void oneFallsIntoARealObject() throws Exception {
        try (var living = new Living(Yours.FIRST)) {
            var sky = new Sky();
            var story = new Story(living, sky, new Narrator(), 0, false);
            double[] now = {0};
            long end = System.nanoTime() + 90_000_000_000L;
            Supplier<Boolean> step = () -> {
                story.step(0.1, now[0] += 0.1);
                return System.nanoTime() < end;
            };
            while (!story.free() && step.get()) {
                Thread.sleep(2);
            }
            story.tell('o', false);
            var said = new java.util.ArrayList<String>();
            while ((story.tour() > 0 || story.fall() == null || !story.fall().arrived()) && step.get()) {
                var clip = story.clip();
                if (clip != null && (said.isEmpty() || !said.getLast().equals(clip.text()))) {
                    said.add(clip.text());
                }
                Thread.sleep(2);
            }
            assertEquals(5, said.size(), String.join("\n", said));
            assertFalse(story.free(), "nothing else happens meanwhile");
            var fall = story.fall();
            assertTrue(living.said("page", 0) != null && fall.address() % 8 == 0 && fall.megabytes() >= 0, "it is in the heap");
            assertTrue(sky.region(fall.megabytes()).startsWith("region "), "in a part that is in use");
            assertEquals("8 5772.0 true", values(fall));
            assertEquals("-", fall.told());
            assertEquals("0", Fall.hash(fall.bytes()), "nobody asked for it");

            for (String touch : List.of("A 9 5772.0 true", "S 9 5772.0 false", "\u0081 11 5772.0 false", "\u00bf 11 -5772.0 false", "\u00c0 11 -5772.0 true")) {
                story.touch(touch.charAt(0), false);
                String wanted = touch.substring(2);
                while (!values(fall).equals(wanted) && step.get()) {
                    Thread.sleep(2);
                }
                assertEquals(wanted, values(fall));
            }
            story.touch('H', false);
            while (fall.told().equals("-") && step.get()) {
                Thread.sleep(2);
            }
            assertEquals(fall.told(), Fall.hash(fall.bytes()), "the header has the same hash code as System.identityHashCode");

            story.touch('L', false);
            while ((fall.bytes()[0] & 3) == 1 && step.get()) {
                Thread.sleep(2);
            }
            assertTrue((fall.bytes()[0] & 3) != 1);
            while ((fall.bytes()[0] & 3) != 1 && step.get()) {
                Thread.sleep(2);
            }
            long before = fall.address();
            int age = Fall.age(fall.bytes());
            story.touch('C', false);
            while (fall.address() == before && step.get()) {
                Thread.sleep(2);
            }
            assertTrue(fall.address() != before && Fall.age(fall.bytes()) == age + 1);
            assertEquals(fall.told(), Fall.hash(fall.bytes()), "it keeps its hash code");
            story.rise();
            while (story.fall() != null && step.get()) {
                Thread.sleep(2);
            }
            assertTrue(story.free());
        }
    }

    private static String values(Fall fall) {
        var inside = fall.inside("", true);
        return inside.planets() + " " + inside.heat() + " " + inside.shines();
    }

    /** @param tip how far the finger tips are from the wrist: 1 for an open hand */
    private static Hands.Hand hand(double x, double y, double tip) {
        float[] at = new float[63];
        for (int p = 1; p < 21; p++) {
            int finger = (p - 1) / 4;
            double[] far = {60, 80, 60 + 60 * tip, 40 + 100 * tip};
            at[3 * p] = (float) (x + (finger - 2) * 18);
            at[3 * p + 1] = (float) (y - far[(p - 1) % 4]);
        }
        at[0] = (float) x;
        at[1] = (float) y;
        return new Hands.Hand(at, 1);
    }

    @Test
    void handsTurnTheSkyAndAFistIsMadeOnce() {
        var grasp = new Grasp();
        assertEquals(4, Grasp.stretched(hand(100, 200, 1)));
        assertEquals(0, Grasp.stretched(hand(100, 200, 0)));
        assertFalse(grasp.step(List.of(hand(300, 200, 0)), 640, 1).fist(), "a hand must be open first");
        double yaw = 0;
        for (int i = 0; i < 20; i++) {
            var move = grasp.step(List.of(hand(100 + 10 * i, 200, 1)), 640, 0.05);
            yaw += move.yaw();
            assertEquals(1, move.zoom());
        }
        assertEquals(-3.4 * 190 / 640, yaw, 0.15);
        assertEquals(0, grasp.step(List.of(hand(100, 200, 1), hand(500, 200, 1)), 640, 0.05).yaw(), "nothing jumps when a hand comes");
        double zoom = 1;
        for (int i = 1; i <= 20; i++) {
            zoom *= grasp.step(List.of(hand(100 + 5 * i, 200, 1), hand(500 - 5 * i, 200, 1)), 640, 0.05).zoom();
        }
        assertEquals(2, zoom, 0.01, "half as far apart, twice as far away");
        int fists = 0;
        for (int i = 0; i < 40; i++) {
            fists += grasp.step(List.of(hand(100, 200, 0)), 640, 0.05).fist() ? 1 : 0;
        }
        assertEquals(1, fists);
        assertFalse(grasp.step(List.of(), 640, 0.05).fist());
    }

    /** A hand whose thumb and index finger touch, or not, while the other fingers are up. */
    private static Hands.Hand pinching(double x, double y, boolean touch) {
        var hand = hand(x, y, 1);
        float[] at = hand.points().clone();
        at[3 * 4] = (float) (x - 40);
        at[3 * 4 + 1] = (float) (y - 70);
        at[3 * 8] = (float) (x - 40 + (touch ? 5 : 40));
        at[3 * 8 + 1] = (float) (y - (touch ? 72 : 140));
        return new Hands.Hand(at, 1);
    }

    @Test
    void twoFingersHoldSomethingUntilTheyOpen() {
        var grasp = new Grasp();
        assertFalse(grasp.step(List.of(pinching(300, 200, false)), 640, 0.05).pinch());
        assertFalse(grasp.step(List.of(hand(300, 200, 0)), 640, 0.05).pinch(), "a fist holds nothing");
        Grasp.Move move = null;
        for (int i = 0; i < 20; i++) {
            move = grasp.step(List.of(pinching(300 + 5 * i, 200, true)), 640, 0.05);
            assertEquals(0, move.yaw(), "the sky stands still while something is held");
            assertFalse(move.fist());
        }
        assertTrue(move.pinch());
        assertEquals(300 + 95 - 37.5, move.at()[0], 12, "between the two fingers");
        assertTrue(grasp.step(List.of(), 640, 0.05).pinch(), "one lost picture does not let go");
        for (int i = 0; i < 6; i++) {
            move = grasp.step(List.of(pinching(395, 200, false)), 640, 0.05);
        }
        assertFalse(move.pinch());
    }

    @Test
    void theMethodHasThreeShapes() throws Exception {
        try (var living = new Living(Yours.FIRST)) {
            var story = new Story(living, new Sky(), new Narrator(), 0, false);
            double now = 0;
            long end = System.nanoTime() + 60_000_000_000L;
            while (!story.free() && System.nanoTime() < end) {
                story.step(0.1, now += 0.1);
                Thread.sleep(2);
            }
            story.tell('d', false);
            while (story.tour() > 0 && System.nanoTime() < end) {
                story.step(0.1, now += 0.1);
                Thread.sleep(2);
            }
            var shapes = story.dive().shapes(true);
            assertEquals(3, shapes.depth(), 0.05, shapes.why());
            assertTrue(shapes.gpu().contains("sqrt(") && shapes.gpu().contains("Far_near") && shapes.gpu().endsWith("}"), shapes.gpu());
            var steps = shapes.steps();
            assertEquals("fload_1", steps.getFirst().code());
            assertEquals("take x", steps.getFirst().what());
            assertEquals("freturn", steps.getLast().code());
            assertEquals(List.of(2, 3), steps.stream().map(Dive.Step::line).distinct().toList(), "the if, and the last return");
            assertTrue(steps.stream().anyMatch(s -> s.code().equals("invokestatic sqrt") && s.line() == 2));
            var jump = steps.stream().filter(s -> s.code().startsWith("ifle")).findFirst().orElseThrow();
            assertTrue(steps.stream().anyMatch(s -> s.line() == 3 && jump.code().equals("ifle " + s.at())), "it goes to where the last line begins");
            story.shape(2);
            for (int i = 0; i < 50; i++) {
                story.step(0.1, now += 0.1);
            }
            assertEquals(2, story.dive().depth(), 0.05);
            story.rise();
            for (int i = 0; i < 60; i++) {
                story.step(0.1, now += 0.1);
            }
            assertNull(story.dive());
            assertTrue(story.free());
        }
    }

    @Test
    void twoJvmsStartAndOneHasACache() throws Exception {
        var twins = Twins.start(new Narrator(), false, news -> { });
        assertTrue(twins.usual.births().size() > 1000);
        assertTrue(twins.usual.births().size() - twins.usual.ready() > 500, "a normal start reads many classes");
        assertTrue(twins.cached.births().size() - twins.cached.ready() < 100, "and one with a cache only a few");
        for (var run : List.of(twins.usual, twins.cached)) {
            assertTrue(run.answered() > 10_000_000 && run.answered() < 10_000_000_000L, run.answered() + " ns");
            assertTrue(run.births().stream().anyMatch(b -> b.name().equals("Dawn")));
        }
        double now = 0;
        double before = 0;
        var said = new java.util.LinkedHashSet<String>();
        while (!twins.over() && now < 200) {
            said.add(twins.caption());
            twins.step(0.1, now += 0.1);
            assertTrue(twins.at() >= before);
            before = twins.at();
        }
        assertTrue(said.size() == 5 || said.size() == 4, String.join("\n", said));
        assertEquals(Math.max(twins.usual.answered(), twins.cached.answered()), twins.at());
        assertEquals(5, twins.result().rows().size());
        twins.close();
        assertNull(twins.result());
    }

    @Test
    void theNetworksFindADrawnHand() throws Exception {
        var files = Hands.files(news -> { });
        try (var hands = new Hands(files[0], files[1])) {
            hands.warm();
            assertEquals(0, hands.find(new byte[3 * 640 * 360], 640, 360).size());
            var found = List.<Hands.Hand>of();
            for (int i = 0; i < 10; i++) {
                found = hands.find(drawn(), 640, 360);
            }
            assertEquals(1, found.size());
            var hand = found.getFirst();
            assertEquals(4, Grasp.stretched(hand));
            assertEquals(320, hand.x(9), 40);
            assertTrue(hand.y(12) < hand.y(9) && hand.y(9) < hand.y(0), "the fingers are up");
        }
    }

    private static byte[] drawn() throws java.io.IOException {
        var picture = new java.awt.image.BufferedImage(640, 360, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g = picture.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new java.awt.Color(0x5b6b78));
        g.fillRect(0, 0, 640, 360);
        int[][] fingers = {{352, 250, 402, 205, 372, 238}, {342, 200, 356, 112, 0, 0}, {322, 195, 324, 95, 0, 0}, {302, 198, 292, 108, 0, 0}, {284, 210, 262, 138, 0, 0}};
        for (int layer = 0; layer < 2; layer++) { // a dark edge, then the skin
            g.setColor(new java.awt.Color(layer == 0 ? 0xb07a55 : 0xe2b48f));
            int edge = layer == 0 ? 4 : 0;
            g.fillRoundRect(272 - edge, 185 - edge, 84 + 2 * edge, 95 + 2 * edge, 46, 46);
            g.fillRoundRect(288 - edge, 250, 52 + 2 * edge, 110, 20, 20);
            g.setStroke(new java.awt.BasicStroke(19 + 2 * edge, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            for (int[] f : fingers) {
                g.drawLine(f[0], f[1], f[2], f[3]);
            }
        }
        byte[] rgb = new byte[3 * 640 * 360];
        for (int i = 0; i < 640 * 360; i++) {
            int dot = picture.getRGB(i % 640, i / 640);
            rgb[3 * i] = (byte) (dot >> 16);
            rgb[3 * i + 1] = (byte) (dot >> 8);
            rgb[3 * i + 2] = (byte) dot;
        }
        return rgb;
    }

    @Test
    void aFistBringsTheCollector() throws Exception {
        try (var living = new Living(Yours.FIRST)) {
            var story = new Story(living, new Sky(), new Narrator(), 0, false);
            assertFalse(story.squeeze(false), "not while the beginning is shown");
            double now = 0;
            long end = System.nanoTime() + 60_000_000_000L;
            while (!story.free() && System.nanoTime() < end) {
                story.step(0.1, now += 0.1);
                Thread.sleep(2);
            }
            long asked = living.now();
            assertTrue(story.squeeze(false));
            while (living.said("squeezed", asked) == null && System.nanoTime() < end) {
                Thread.sleep(2);
            }
            Thread.sleep(300);
            boolean paused = false;
            for (int i = 0; i < living.size(); i++) {
                paused |= living.get(i).at() > asked && living.get(i).kind() == Event.Kind.PAUSE;
            }
            assertTrue(paused, "its log says that the program stood still");
        }
    }

    /** Somebody's program: it is not ours, so it must go on as if nobody had been there. */
    @ParameterizedTest
    @ValueSource(strings = {"-XX:+UseG1GC", "-XX:+UseSerialGC"})
    void aProgramThatRunsIsVisitedAndLeftAlone(String collector, @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var source = java.nio.file.Files.writeString(folder.resolve("Busy.java"), """
                public class Busy {
                    static Object keep;
                    public static void main(String[] a) throws Exception {
                        for (int i = 0;; i++) {
                            keep = new byte[1 << 16];
                            if (i % 20 == 0) { Thread.sleep(1); }
                        }
                    }
                }
                """);
        String command = java.nio.file.Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var program = new ProcessBuilder(command, "-Xmx200m", collector, source.toString(), "secret").redirectErrorStream(true).redirectOutput(folder.resolve("out").toFile()).start();
        try {
            Thread.sleep(2500);
            var process = program.toHandle();
            // the tests started it, so it is not in the list, but it can be asked by its number
            assertTrue(Visit.programs().stream().noneMatch(p -> p.pid() == process.pid()));
            assertEquals("Busy.java", Visit.name("jdk.compiler/com.sun.tools.javac.launcher.SourceLauncher", source + " secret"));
            assertEquals("tool.jar", Visit.name("/opt/some/tool.jar", "--password x"));
            try (var living = new Living(process.pid(), "Busy.java")) {
                assertTrue(living.count(Event.Kind.CLASS, living.came()) > 400);
                assertEquals(collector.contains("G1") ? "G1" : "Serial", living.collector());
                assertEquals(200, living.megabytes("Heap Max Capacity"));
                assertEquals("Our look cost it", living.setup().get(1)[0]);
                assertTrue(living.setting("Version").startsWith(String.valueOf(Runtime.version().feature())), living.setting("Version"));
                var sky = new Sky();
                var story = new Story(living, sky, new Narrator(), false);
                double now = 0;
                long end = System.nanoTime() + 60_000_000_000L;
                while (!(story.free() && story.tour() == 0) && System.nanoTime() < end) {
                    story.step(0.1, now += 0.1);
                    Thread.sleep(2);
                }
                assertTrue(sky.installed() > 20);
                assertTrue(sky.about(sky.place(Sky.THREADS), now).endsWith("when we came"));
                story.tell('g', false);
                assertEquals(0, story.tour(), "nobody makes garbage in a program that is not ours");
                story.tell('p', false);
                while (story.result() == null && System.nanoTime() < end) {
                    story.step(0.02, now += 0.02);
                    Thread.sleep(20);
                }
                assertEquals("One pause", story.result().title());
            }
            assertTrue(program.isAlive());
            var log = new ProcessBuilder(command.replaceAll("java$", "jcmd"), String.valueOf(process.pid()), "VM.log", "list").start();
            assertFalse(new String(log.getInputStream().readAllBytes()).contains("jvm.log"), "its log is over");
        } finally {
            program.destroyForcibly();
        }
    }

    @Test
    void theNarratorKnowsHowEverythingSounds() {
        var narrator = new Narrator();
        for (var line : narrator.lines().entrySet()) {
            var check = new java.util.zip.CRC32();
            check.update(line.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertEquals("%08x".formatted(check.getValue()), narrator.checks().get(line.getKey()), "run scripts/speak.py: " + line.getKey());
            assertEquals(line.getValue().contains("{n}"), narrator.sounds().get(line.getKey()).contains("#"));
            assertEquals(!line.getValue().contains("{n}"), narrator.made(line.getKey()), "run scripts/voice.sh: " + line.getKey());
        }
        assertEquals("seven hundred forty two", String.join(" ", Narrator.words("742")));
        assertEquals("zero point seven", String.join(" ", Narrator.words("0.7")));
        assertEquals("twelve thousand three hundred", String.join(" ", Narrator.words("12,300")));
        for (int i = 0; i < 100_000; i += 7) {
            for (String word : Narrator.words(Narrator.shown(i / 10.0))) {
                assertTrue(narrator.sounds().containsKey("=" + word), word);
            }
        }
    }

    /** A small jar with a program, a library class, and one that needs something that is not there. */
    private static java.nio.file.Path jar(java.nio.file.Path folder, String main) throws Exception {
        var source = folder.resolve("Hello.java");
        java.nio.file.Files.writeString(source, """
                package hi;
                public class Hello {
                    static { System.out.println("static code ran"); }
                    public static void main(String[] a) { System.out.println("hello " + String.join("|", a)); new Other().say(); }
                }
                class Other { void say() { System.out.println("other"); } }
                """);
        assertEquals(0, javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", folder.toString(), source.toString()));
        var manifest = new java.util.jar.Manifest();
        manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
        if (main != null) {
            manifest.getMainAttributes().putValue("Main-Class", main);
        }
        var file = folder.resolve("hello.jar");
        try (var out = new java.util.jar.JarOutputStream(java.nio.file.Files.newOutputStream(file), manifest)) {
            for (String name : new String[] {"hi/Hello.class", "hi/Other.class"}) {
                out.putNextEntry(new java.util.jar.JarEntry(name));
                out.write(java.nio.file.Files.readAllBytes(folder.resolve(name)));
            }
        }
        return file;
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aJarUnfolds(boolean run, @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var file = jar(folder, "hi.Hello");
        var what = Thrown.look("hello.jar", file);
        assertEquals("hi.Hello", what.main());
        assertEquals(2, what.classes());
        try (var living = new Living(file, run, "one \"two words\"")) {
            var sky = new Sky();
            var story = new Story(living, sky, new Narrator(), what, run);
            long end = System.nanoTime() + 30_000_000_000L;
            for (double now = 0; story.result() == null && System.nanoTime() < end; Thread.sleep(2)) {
                story.step(0.1, now += 0.1);
            }
            assertNotNull(story.result());
            assertEquals(2, sky.classesThrown());
            String said = String.join("\n", living.output());
            assertEquals(run, said.contains("static code ran"), said);
            assertEquals(run, said.contains("hello one|two words"), said);
            assertEquals(!run, said.contains("Looked at 2 classes. All of them could be loaded."), said);
        }
    }

    @Test
    void whatIsNoJarIsRefused(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        var file = java.nio.file.Files.writeString(folder.resolve("a.jar"), "no jar");
        assertThrows(Yours.Broken.class, () -> Thrown.look("a.jar", file));
        assertEquals("", Thrown.look("b.jar", jar(folder, null)).main());
    }

    @Test
    void understandsWhatThePageSends() {
        var json = new tools.jackson.databind.ObjectMapper();
        for (String wish : new String[] {"{\"look\":{\"yaw\":0,\"pitch\":0.2,\"zoom\":1,\"side\":0}}", "{\"again\":true}", "{\"run\":\"x\",\"tour\":1,\"voice\":true}", "{\"pick\":[0.1,0.2]}", "{\"jar\":\"look\",\"arguments\":\"\"}"}) {
            assertNotNull(json.readValue(wish, SkySocket.Wish.class));
        }
    }

    @Test
    void aLostBetTakesTheMachineCodeAway() {
        var reader = new Reader();
        var sky = new Sky();
        String[] log = {
            "[100ns][class,load     ] Yours source: file:/x/",
            "[200ns][jit,compilation]   10       3       Yours::mine (26 bytes)",
            "[210ns][nmethod,install] Installing method (3) Yours.mine(F)F ",
            "[220ns][jit,compilation]   11       4       Yours::mine (26 bytes)",
            "[230ns][jit,compilation]   10       3       Yours::mine (26 bytes)   made not entrant: not used",
            "[240ns][nmethod,install] Installing method (4) Yours.mine(F)F ",
            "[300ns][deoptimization ] cid=  11     level=4 Yours.mine(F)F trap_bci=4 unstable_if reinterpret pc=0x1 relative_pc=0x2",
            "[310ns][jit,compilation]   11       4       Yours::mine (26 bytes)   made not entrant: uncommon trap"};
        int[] levels = {0, 0, 3, 3, 0, 4, 4, 0};
        for (int i = 0; i < log.length; i++) {
            sky.take(reader.read(log[i]), 10 * i);
            var mine = sky.mine(10 * i + 9);
            assertEquals(levels[i], mine == null ? 0 : mine.level, log[i]);
        }
        assertNull(reader.read("[320ns][jit,inlining   ]    @ 20   Yours::mine (26 bytes)   inline"));
        assertNull(reader.read("nonsense"));
    }

    @Test
    void readsTheHeapAndItsPauses() {
        var reader = new Reader();
        assertEquals("EDEN", reader.read("[1ns][gc,region  ] G1HR  127 ALLOC(EDEN) [0x1, 0x2, 0x3]").name());
        assertEquals("FREE", reader.read("[1ns][gc,region  ] GC(0) G1HR   81 EVAC-RECLAIM(EDEN) [0x1, 0x2, 0x3]").name());
        assertNull(reader.read("[1ns][gc,region  ] GC(0) G1HR   81 CSET(EDEN) [0x1, 0x2, 0x3]"));
        assertEquals(1318375, reader.read("[9ns][safepoint ] Safepoint \"G1CollectForAllocation\", Time since last: 1 ns, Reaching safepoint: 3 ns, At safepoint: 4 ns, Leaving safepoint: 2 ns, Total: 1318375 ns, Threads: 0 runnable, 10 total").size());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "float mine(float x) { return System.nanoTime(); }", "float mine(float x) { while (true) { } }", "float mine(float x) { return mine(x); }",
        "float other(float x) { return x; }", "float mine(float x) { return x }", "float mine(float x) { return \\u0041; }", "float mine(float x) { return y; }", "} class A {"})
    void otherCodeDoesNotRun(String text) {
        assertThrows(Yours.Broken.class, () -> new Living(text).close());
    }
}
