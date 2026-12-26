package demo.bigjarbang;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;

/**
 * Two JVMs start the same small web service. One of them has a cache from an earlier run (JEP 483, 514 and 515, out of Project Leyden). Both ran before one sees them, several times and one after the
 * other, so that they did not disturb each other. What is shown is the run of each that was neither its best nor its worst, side by side.
 */
final class Twins {

    /** A class that was loaded. @param at nanoseconds since its JVM started @param ready it came out of a file that has it in the form that the JVM needs */
    record Birth(long at, String name, boolean ready, String line) {
    }

    /** One start. @param answered nanoseconds until the first question was answered */
    record Run(long answered, List<Birth> births) {
        long ready() {
            return births.stream().filter(Birth::ready).count();
        }
    }

    /** What is said, and until when. @param to nanoseconds */
    private record Scene(Narrator.Clip clip, double to) {
    }

    private static final int RUNS = 5;
    private static final Pattern LINE = Pattern.compile("\\[(\\d+)ns]\\[(\\d+)ns]\\[class,load *] (\\S+) source: (.*)");
    private static final double[] READY = {0.6, 0.85, 1.5};
    private static final double[] READ = {2.3, 0.95, 0.35};
    private static final double SIDE = 9.2; // of each galaxy, from the middle
    private static final double PAUSE = 0.9;
    static final Story.View VIEW = new Story.View(0, 0, -1.6, 30);

    final Run usual;
    final Run cached;
    private final double practice; // seconds that it took to make the cache
    private final long size; // of the cache
    private final Map<String, Integer> places = new HashMap<>(); // a class has the same place on both sides
    private final double[][] births; // when each star appeared here, in our seconds
    private final double[] answers = {-1, -1};
    private final List<Scene> scenes = new ArrayList<>();
    private int scene;
    private double spoken;
    private double at;
    private double pace;
    private boolean closed;

    /** Starts the JVMs, which takes a few seconds. @param news how far it is */
    static Twins start(Narrator narrator, boolean voice, Consumer<String> news) throws Yours.Broken, IOException, InterruptedException {
        var folder = Files.createTempDirectory("big-jar-bang");
        try {
            Yours.compileDawn(folder);
            var jar = folder.resolve("dawn.jar"); // a cache needs a jar
            try (var out = new java.util.jar.JarOutputStream(Files.newOutputStream(jar)); var files = Files.list(folder)) {
                for (var file : files.filter(f -> f.toString().endsWith(".class")).sorted().toList()) {
                    out.putNextEntry(new java.util.jar.JarEntry(file.getFileName().toString()));
                    Files.copy(file, out);
                    out.closeEntry();
                }
            }
            news.accept("A practice run: Java writes down what this program needs.");
            long begin = System.nanoTime();
            run(folder, "-XX:AOTCacheOutput=dawn.aot");
            double practice = (System.nanoTime() - begin) / 1e9;
            var cache = folder.resolve("dawn.aot");
            if (!Files.exists(cache)) {
                throw new Yours.Broken("This Java did not make a cache. It needs JDK 25 or newer");
            }
            var usual = new ArrayList<Run>();
            var cached = new ArrayList<Run>();
            for (int i = 0; i < RUNS; i++) {
                news.accept("Both of them start, one after the other: " + (i + 1) + " of " + RUNS + ".");
                usual.add(run(folder, null));
                cached.add(run(folder, "-XX:AOTCache=dawn.aot"));
            }
            return new Twins(middle(usual), middle(cached), practice, Files.size(cache), narrator, voice);
        } finally {
            try (var files = Files.walk(folder)) {
                for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(file);
                }
            }
        }
    }

    private static Run middle(List<Run> runs) {
        return runs.stream().sorted(Comparator.comparingLong(Run::answered)).toList().get(runs.size() / 2);
    }

    private static Run run(Path folder, String option) throws IOException, InterruptedException, Yours.Broken {
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xlog:disable", "-Xlog:class+load:file=dawn.log:timenanos,uptimenanos,tags:filecount=0"));
        if (option != null) {
            command.add(option);
        }
        command.addAll(List.of("-cp", "dawn.jar", "Dawn"));
        var out = folder.resolve("dawn.txt");
        var process = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true).redirectOutput(out.toFile()).start();
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new Yours.Broken("The small program did not end");
        }
        var said = Files.readAllLines(out).stream().filter(l -> l.matches("\\d+")).findFirst();
        if (process.exitValue() != 0 || said.isEmpty()) {
            throw new Yours.Broken("The small program did not work: " + Files.readString(out).lines().findFirst().orElse("it said nothing"));
        }
        return read(Files.readAllLines(folder.resolve("dawn.log"), StandardCharsets.UTF_8), Long.parseLong(said.get()));
    }

    /** @param answered on the clock of System.nanoTime, which the log has too, next to the time since the JVM started */
    static Run read(List<String> log, long answered) throws IOException {
        var births = new ArrayList<Birth>();
        long zero = 0;
        for (String line : log) {
            var m = LINE.matcher(line);
            if (m.matches()) {
                long at = Long.parseLong(m.group(2)); // the clock comes first, whatever the order in the option is
                zero = zero == 0 ? Long.parseLong(m.group(1)) - at : zero;
                births.add(new Birth(at, m.group(3), m.group(4).startsWith("shared objects file"), line));
            }
        }
        if (births.isEmpty()) {
            throw new IOException("the JVM wrote no log");
        }
        long end = answered - zero;
        return new Run(end, births.stream().filter(b -> b.at <= end).toList()); // what comes after that is the end of the program
    }

    Twins(Run usual, Run cached, double practice, long size, Narrator narrator, boolean voice) {
        this.usual = usual;
        this.cached = cached;
        this.practice = practice;
        this.size = size;
        for (var run : List.of(usual, cached)) {
            run.births.forEach(b -> places.putIfAbsent(b.name, places.size()));
        }
        births = new double[][] {new double[usual.births.size()], new double[cached.births.size()]};
        double first = Math.min(usual.answered, cached.answered);
        double last = Math.max(usual.answered, cached.answered);
        double faster = usual.answered / (double) cached.answered;
        boolean helped = faster >= 1.05;
        double start = Math.min(usual.births.getFirst().at, cached.births.getFirst().at) * 0.9; // nothing to see before that
        scenes.add(new Scene(narrator.clip("bangs.start", 0, voice), start));
        scenes.add(new Scene(narrator.clip("bangs.left", 0, voice), start + (first - start) * 0.22));
        scenes.add(new Scene(narrator.clip("bangs.right", 0, voice), first));
        if (helped) {
            scenes.add(new Scene(narrator.clip("bangs.first", 0, voice), last));
        }
        scenes.add(new Scene(helped ? narrator.clip("bangs.end", faster, voice) : narrator.clip("bangs.same", 0, voice), last));
        again();
    }

    void again() {
        scene = 0;
        spoken = 0;
        at = 0;
        closed = false;
        for (double[] side : births) {
            java.util.Arrays.fill(side, -1);
        }
        answers[0] = answers[1] = -1;
    }

    void skip() {
        scene = scenes.size();
        at = Math.max(usual.answered, cached.answered);
    }

    void close() {
        closed = true;
    }

    boolean over() {
        return scene >= scenes.size();
    }

    double at() {
        return at;
    }

    void step(double seconds, double now) {
        if (!over()) {
            var s = scenes.get(scene);
            spoken += s.clip.seconds().isDone() ? seconds : 0;
            double left = s.clip.lasts() + PAUSE - spoken;
            double before = at;
            at = left <= 0 ? s.to : Math.min(s.to, at + (s.to - at) * Math.min(1, seconds / left));
            pace = (at - before) / 1e9 / seconds;
            if (left <= 0) {
                scene++;
                spoken = 0;
            }
        } else {
            pace = 0;
        }
        for (int side = 0; side < 2; side++) {
            var run = side == 0 ? usual : cached;
            for (int i = 0; i < births[side].length; i++) {
                if (births[side][i] < 0 && run.births.get(i).at <= at) {
                    births[side][i] = now;
                }
            }
            if (answers[side] < 0 && at >= run.answered) {
                answers[side] = now;
            }
        }
    }

    /** The place of a star: from the middle outwards, in the order in which the classes are needed. */
    private double[] place(int side, int order, double age, double now) {
        double out = 5.2 * Math.sqrt((order + 0.5) / places.size());
        double turn = order * 2.399963 + 0.05 * now * (side == 0 ? 1 : -1);
        double arrived = 1 - Math.pow(1 - Math.clamp(age / 1.1, 0, 1), 3);
        double tilt = 0.42;
        double x = out * arrived * Math.cos(turn);
        double y = out * arrived * Math.sin(turn);
        double z = 0.5 * Math.exp(-out * 0.6) * Math.sin(order * 7.3);
        return new double[] {(side == 0 ? -SIDE : SIDE) + x, y * Math.sin(tilt) + z, y * Math.cos(tilt) + z};
    }

    /** Adds both galaxies to the picture. @param n sprites and strokes that are there already */
    void fill(FloatArray sprites, FloatArray strokes, int[] n, double now) {
        for (int side = 0; side < 2; side++) {
            var run = side == 0 ? usual : cached;
            double[] middle = {side == 0 ? -SIDE : SIDE, 0, 0};
            for (int i = 0; i < births[side].length && n[0] < Sky.MOST - 8; i++) {
                if (births[side][i] < 0) {
                    continue;
                }
                double age = now - births[side][i];
                var birth = run.births.get(i);
                double light = 0.62 + 4 * Math.exp(-2.4 * age);
                put(sprites, n, place(side, places.get(birth.name), age, now), birth.ready ? 0.04 : 0.052, birth.ready ? READY : READ, light, 0);
            }
            if (at > 0) { // the first light of a JVM
                put(sprites, n, middle, 0.16, READY, 1.2, 0.5);
            }
            if (answers[side] >= 0) { // it answered: a wave goes out
                double age = now - answers[side];
                put(sprites, n, middle, 0.35, new double[] {0.7, 2.2, 0.9}, 0.9 + 6 * Math.exp(-1.6 * age), 1);
                double wide = 5.7 * (1 - Math.exp(-2.2 * age));
                double light = 0.35 + 1.8 * Math.exp(-1.2 * age);
                double[] before = null;
                for (int k = 0; k <= 72 && n[1] < Sky.MOST; k++) {
                    double a = k * Math.PI / 36;
                    double[] p = {middle[0] + wide * Math.cos(a), wide * Math.sin(a) * Math.sin(0.42), wide * Math.sin(a) * Math.cos(0.42)};
                    if (before != null) {
                        int s = Sky.STROKE * n[1]++;
                        for (int c = 0; c < 3; c++) {
                            strokes.set(s + c, (float) before[c]);
                            strokes.set(s + 3 + c, (float) p[c]);
                            strokes.set(s + 6 + c, (float) (light * new double[] {0.35, 1.1, 0.45}[c]));
                        }
                    }
                    before = p;
                }
            }
        }
    }

    private static void put(FloatArray sprites, int[] n, double[] at, double size, double[] color, double light, double spikes) {
        int s = Sky.SPRITE * n[0]++;
        for (int i = 0; i < 3; i++) {
            sprites.set(s + i, (float) at[i]);
            sprites.set(s + 4 + i, (float) (color[i] * light));
        }
        sprites.set(s + 3, (float) size);
        sprites.set(s + 7, (float) spikes);
    }

    /** The star next to a place. @param project where a point is on the picture @return what it is, or null */
    Universe.Found find(java.util.function.Function<double[], double[]> project, double x, double y, double least, double now) {
        Universe.Found best = null;
        for (int side = 0; side < 2; side++) {
            for (int i = 0; i < births[side].length; i++) {
                if (births[side][i] >= 0) {
                    var birth = (side == 0 ? usual : cached).births.get(i);
                    double[] p = project.apply(place(side, places.get(birth.name), now - births[side][i], now));
                    double d = Math.hypot((p[0] - x) * Universe.WIDTH, (p[1] - y) * Universe.HEIGHT);
                    if (p[2] > 0.25 && d < least) {
                        least = d;
                        best = new Universe.Found(birth.name, !birth.ready ? "A class that had to be found, read and checked" : side == 0 ? "A class that every Java has ready, in its own archive" : "A class that was ready in the cache", birth.at, List.of(birth.line));
                    }
                }
            }
        }
        return best;
    }

    /** What stands under a side. */
    String about(int side) {
        var run = side == 0 ? usual : cached;
        long here = run.births.stream().filter(b -> b.at <= at).count();
        long read = run.births.stream().filter(b -> b.at <= at && !b.ready).count();
        String classes = String.format(Locale.ENGLISH, "%,d classes, %,d of them read and checked", here, read);
        return at >= run.answered ? String.format(Locale.ENGLISH, "answered after %.0f ms. ", run.answered / 1e6) + classes : classes;
    }

    static double[] under(int side) {
        return new double[] {side == 0 ? -SIDE : SIDE, 0, -6.1};
    }

    String caption() {
        return over() ? "" : scenes.get(scene).clip.text();
    }

    String voice() {
        return over() || !scenes.get(scene).clip.seconds().isDone() ? "" : scenes.get(scene).clip.key();
    }

    String pace() {
        return over() ? "both have answered" : pace <= 0 ? "time stands still" : String.format(Locale.ENGLISH, "%,d× slower than real", Math.round(1 / pace));
    }

    Story.Result result() {
        if (!over() || closed) {
            return null;
        }
        double faster = usual.answered / (double) cached.answered;
        return new Story.Result(faster >= 1.05 ? "The cache made it " + Narrator.shown(faster) + " times as fast" : "The cache did not help this time",
                List.of(new String[] {"First answer, usual start", ms(usual.answered)}, new String[] {"First answer, with the cache", ms(cached.answered)},
                        new String[] {"Classes to read and check", String.format(Locale.ENGLISH, "%,d and %,d", usual.births.size() - usual.ready(), cached.births.size() - cached.ready())},
                        new String[] {"The practice run, once", String.format(Locale.ROOT, "%.1f s", practice)}, new String[] {"Size of the cache", String.format(Locale.ROOT, "%.0f MB", size / 1e6)}),
                "The middle one of " + RUNS + " runs each, in turns, before you saw them. Both wrote a log, which makes them a little slower. A larger program will give other numbers.");
    }

    private static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.0f ms", nanos / 1e6);
    }
}
