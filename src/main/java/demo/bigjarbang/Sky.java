package demo.bigjarbang;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;

/**
 * The map of the JVM. Every part has its place: classes come in through the class loader, a method begins in the interpreter,
 * a hot one goes to a compiler, and its machine code to the code cache. Below them is the heap. A part appears when the JVM says
 * that it has it. What moves, and when, is real; the way that it takes from one place to the next is ours.
 */
final class Sky {

    static final int MOST = 16384;
    static final int SPRITE = 8; // x, y, z, size, red, green, blue, spikes
    static final int STROKE = 9; // from, to, color
    static final int REGIONS = 2048; // places in the picture of the heap, for a megabyte each, or more in a very large heap
    private static final int MOST_REGIONS = 1 << 15;
    static final int REGION = 4; // red, green, blue, light

    static final String MINE = "Yours::mine";
    static final String LOADER = "Class loader";
    static final String INTERPRETER = "Interpreter";
    static final String C1 = "C1";
    static final String C2 = "C2";
    static final String CODE = "Code cache";
    static final String THREADS = "Threads";
    static final String HEAP = "Heap";
    static final String COLLECTOR = "Garbage collector";
    static final String NATIVE = "Native memory";
    static final String TORNADO = "TornadoVM";
    static final String GPU = "GPU";
    static final String JAR = "Your jar";

    private static final double[] GREY = {0.62, 0.66, 0.78};
    private static final double[] BLUE = {0.28, 0.75, 2.3};
    private static final double[] GOLD = {2.3, 1.25, 0.3};
    private static final double[] LIME = {0.75, 2.2, 0.55};
    private static final double[] CORAL = {2.2, 0.95, 0.55};
    private static final double[] PINK = {2.2, 0.5, 1.25};
    private static final double HOP = 0.75; // seconds from one place to the next
    private static final double FLIGHT = 1.7; // and for a class

    /** A part of the JVM. */
    static final class Place {
        final String name;
        final double[] at;
        final double radius;
        final double[] color;
        double since = Double.NaN; // our seconds, when it appeared
        double busy = -1e9; // when it last did something
        String line = ""; // what the JVM wrote when it was there

        Place(String name, double x, double y, double z, double radius, double[] color) {
            this.name = name;
            this.at = new double[] {x, y, z};
            this.radius = radius;
            this.color = color;
        }

        boolean here() {
            return !Double.isNaN(since);
        }
    }

    /** One way from here to there. */
    private record Leg(double[] from, double[] to, double begin, double seconds) {
    }

    /** A class, or the machine code of a method. */
    static final class Star {
        final String name;
        final int id; // of the compilation, or 0 for a class
        final int level; // of a compiler, or -1 for a class out of a jar
        final Star near; // a line goes there
        final double since;
        final long at; // when it really appeared
        final List<String> lines;
        final Deque<Leg> legs = new ArrayDeque<>();
        double landed = Double.MAX_VALUE; // our seconds, when it got to the code cache
        double gone = Double.MAX_VALUE;
        long bytes;
        double shownX;
        double shownY;
        double depth;
        double[] pull; // where somebody holds it, or null
        double grip; // how far it is on its way there, 0 to 1

        Star(String name, int id, int level, Star near, double since, long at, List<String> lines) {
            this.name = name;
            this.id = id;
            this.level = level;
            this.near = near;
            this.since = since;
            this.at = at;
            this.lines = lines;
        }

        boolean method() {
            return id > 0;
        }

        boolean mine() {
            return name.equals(MINE);
        }

        /** Goes on to a place, after it got to the last one. @return when it will be there */
        double go(double[] to, double now, double seconds) {
            var last = legs.peekLast();
            double begin = last == null ? now : Math.max(now, last.begin + last.seconds);
            legs.add(new Leg(last == null ? to : last.to, to, begin, seconds));
            return begin + seconds;
        }

        double[] place(double now) {
            while (legs.size() > 1 && now > legs.peek().begin + legs.peek().seconds) {
                legs.poll();
            }
            var leg = legs.peek();
            double left = 1 - Math.clamp((now - leg.begin) / leg.seconds, 0, 1);
            double part = method() ? 1 - left * left * (3 - 2 * left) : 1 - left * left * left;
            double[] p = new double[3];
            for (int i = 0; i < 3; i++) {
                p[i] = leg.from[i] + (leg.to[i] - leg.from[i]) * part;
            }
            if (method()) { // on a bow, so that one sees where it comes from
                p[2] += 0.18 * Math.abs(leg.to[0] - leg.from[0]) * 4 * part * (1 - part);
            }
            for (int i = 0; pull != null && i < 3; i++) {
                p[i] += (pull[i] - p[i]) * grip;
            }
            return p;
        }

        boolean flies(double now) {
            var leg = legs.peekLast();
            return now < leg.begin + leg.seconds;
        }

        double[] target() {
            return legs.peekLast().to;
        }
    }

    private static final class Region {
        final double[] middle;
        final List<Star> stars = new ArrayList<>();

        Region(double[] middle) {
            this.middle = middle;
        }
    }

    private final Map<String, Place> places = new LinkedHashMap<>();
    private final Map<String, Star> classes = new HashMap<>();
    private final Map<Integer, Star> code = new LinkedHashMap<>();
    private final Map<String, List<String>> lines = new HashMap<>();
    private final Map<String, Region> regions = new HashMap<>();
    private final String[] use = new String[MOST_REGIONS];
    private final double[] changed = new double[MOST_REGIONS];
    private int end; // regions that were ever there
    private int regionSize = 1; // megabytes
    private String collector = "";
    private final int[] used = new int[2]; // regions in use, and regions that are there
    private final java.util.Set<String> jarred = new java.util.HashSet<>(); // packages that are in the jar
    private int near; // packages around the class loader, and
    private int far; // around TornadoVM
    private int thrown; // packages around the jar
    private int classesThrown;
    private int compiled;
    private final java.util.Set<Integer> installed = new java.util.HashSet<>(); // numbers of the compilations whose machine code can be used
    private int visited; // Java threads, when we came to somebody's program, or 0
    private int loaded;
    private int collections;
    private double lastPause;
    private String lastCollected = "";
    private Star newest;
    private double fell = -1e9;
    private double[] runner = {0, 0, 0};
    private Place latest;
    private double lastEvent;
    private int threads; // that work together now

    Sky() {
        clear();
    }

    void clear() {
        places.clear();
        for (var place : List.of(new Place(LOADER, -6.4, 0, 1.7, 0.62, new double[] {0.9, 0.95, 1.3}), new Place(THREADS, 1.1, 0, 4.1, 0.6, new double[] {1.2, 1.3, 1.5}),
                new Place(INTERPRETER, 1.1, 0, 0.5, 0.85, GREY), new Place(C1, 5.2, 0, 3.5, 0.75, BLUE), new Place(C2, 5.2, 0, 0.3, 0.75, GOLD), new Place(CODE, 9.7, 0, 1.9, 2.0, new double[] {0.8, 0.8, 0.95}),
                new Place(HEAP, 0, 0, -4.2, 0, new double[] {0.35, 1.5, 1.35}), new Place(COLLECTOR, -11.7, 0, -4.2, 0.62, PINK), new Place(NATIVE, 14.6, 0, -1.3, 0.8, new double[] {0.7, 0.95, 1.2}),
                new Place(TORNADO, 20.5, 0, 1.6, 0.62, LIME), new Place(GPU, 31, 0, 0.4, 1.2, LIME), new Place(JAR, -18.5, 0, 1.7, 0.9, CORAL))) {
            places.put(place.name, place);
        }
        classes.clear();
        code.clear();
        lines.clear();
        regions.clear();
        jarred.clear();
        java.util.Arrays.fill(use, "");
        java.util.Arrays.fill(changed, -1e9);
        used[0] = 0;
        used[1] = 0;
        near = 0;
        far = 0;
        thrown = 0;
        classesThrown = 0;
        compiled = 0;
        installed.clear();
        visited = 0;
        loaded = 0;
        collections = 0;
        end = 0;
        lastPause = 0;
        lastCollected = "";
        newest = null;
        fell = -1e9;
        runner = place(INTERPRETER).at.clone();
        latest = null;
    }

    Place place(String name) {
        return places.get(name);
    }

    /** The part that appeared last. */
    Place latest() {
        return latest;
    }

    void appear(String name, double now, String line) {
        var place = places.get(name);
        if (!place.here()) {
            place.since = now;
            place.busy = now;
            place.line = line;
            latest = place;
        }
    }

    /** When the last thing happened, in nanoseconds. */
    double lastEvent() {
        return lastEvent;
    }

    /** @param now our seconds */
    void take(Event event, double now) {
        lastEvent = event.at();
        switch (event.kind()) {
            case GENESIS -> { }
            case PART -> {
                appear(event.name(), now, event.line());
                if (event.name().equals(HEAP)) {
                    places.get(COLLECTOR).since = now;
                    places.get(COLLECTOR).line = event.line();
                    collector = collector(event);
                }
            }
            case CLASS -> load(event, now);
            case COMPILING -> {
                note(event);
                var compiler = places.get(event.level() == 4 ? C2 : C1);
                compiler.busy = now;
                if (code.size() >= MOST / 3 && visited > 0) { // the oldest makes room
                    code.remove(code.keySet().iterator().next());
                }
                if (code.size() < MOST / 3) {
                    var star = new Star(event.name(), event.id(), event.level(), null, now, event.at(), lines.get(event.name()));
                    star.bytes = event.size();
                    var owner = classes.get(event.name().substring(0, event.name().indexOf("::")));
                    boolean here = event.name().startsWith("Yours::") || event.name().startsWith("Life::");
                    star.go(here ? places.get(INTERPRETER).at : owner == null ? places.get(LOADER).at : owner.target(), now, 1e-3);
                    double[] by = direction(event.name() + event.id());
                    double r = compiler.radius * 0.6;
                    star.go(star.mine() ? compiler.at : add(compiler.at, by[0] * r * 0.4, by[1] * r, by[2] * r), now, HOP);
                    code.put(event.id(), star);
                }
                compiled++;
            }
            case THERE -> {
                installed.add(event.id());
                if (event.size() > 0) {
                    note(event);
                    var star = new Star(event.name(), event.id(), event.level(), null, now, event.at(), lines.get(event.name()));
                    star.go(places.get(event.level() == 4 ? C2 : C1).at, now, 1e-3);
                    star.landed = star.go(slot(star), now, HOP + 1.2 * part(event.name(), 5));
                    code.put(event.id(), star);
                }
            }
            case INSTALLED -> {
                note(event);
                installed.add(event.id());
                var star = code.get(event.id());
                if (star != null) {
                    star.landed = star.go(slot(star), now, HOP);
                }
            }
            case GONE -> {
                note(event);
                installed.remove(event.id());
                var star = code.get(event.id());
                if (star != null && star.landed != Double.MAX_VALUE) {
                    star.gone = Math.max(now, star.landed);
                } else if (star != null) {
                    star.gone = now;
                }
            }
            case DEOPTIMIZED -> {
                note(event);
                if (event.name().equals(MINE)) {
                    fell = now;
                }
            }
            case REGION -> region(event, now);
            case SETTING -> {
                if (event.name().startsWith("Java threads: ")) {
                    visited = Integer.parseInt(event.name().substring(14));
                }
                if (event.name().matches("Heap Region Size: \\d+M")) {
                    regionSize = Integer.parseInt(event.name().replaceAll("\\D", ""));
                }
            }
            case PAUSE -> {
                if (event.collects()) {
                    collections++;
                    lastPause = event.size() / 1e6;
                    places.get(COLLECTOR).busy = now;
                }
            }
            case COLLECTED -> lastCollected = event.name();
        }
    }

    /** The name of the collector, out of the line that tells about the heap. */
    static String collector(Event heap) {
        int at = heap.line().indexOf("Using ");
        return at < 0 ? Visit.collector(heap.line()) : heap.line().substring(at + 6);
    }

    private void note(Event event) {
        var list = lines.computeIfAbsent(event.name(), n -> new ArrayList<>());
        if (list.size() < 60) {
            list.add(event.line());
        }
    }

    private void region(Event event, double now) {
        int i = event.id();
        if (i >= MOST_REGIONS || use[i].equals(event.name())) {
            return;
        }
        boolean before = !use[i].isEmpty() && !use[i].equals("FREE");
        boolean after = !event.name().isEmpty() && !event.name().equals("FREE");
        used[0] += (after ? 1 : 0) - (before ? 1 : 0);
        used[1] += (event.name().isEmpty() ? 0 : 1) - (use[i].isEmpty() ? 0 : 1);
        use[i] = event.name();
        end = Math.max(end, i + 1);
        changed[i] = now;
    }

    private static String owner(String name) {
        int hidden = name.indexOf('/');
        int dot = (hidden < 0 ? name : name.substring(0, hidden)).lastIndexOf('.');
        return dot < 0 ? "" : name.substring(0, dot);
    }

    /** Whether a class came out of somebody's jar. */
    static boolean thrown(Event event) {
        return event.line().contains(Thrown.FILE);
    }

    int classesThrown() {
        return classesThrown;
    }

    int installed() {
        return installed.size();
    }

    private void load(Event event, double now) {
        String name = event.name();
        appear(LOADER, now, event.line());
        boolean theirs = thrown(event) || jarred.contains(owner(name));
        if (thrown(event)) {
            appear(JAR, now, event.line());
            jarred.add(owner(name));
            classesThrown++;
        }
        if (classes.containsKey(name)) {
            return;
        }
        loaded++;
        if (classes.size() >= MOST / 2 || event.level() == Event.COUNTED) {
            return;
        }
        boolean abroad = name.startsWith("uk.ac.manchester.tornado");
        if (abroad) {
            appear(TORNADO, now, event.line());
        }
        var gate = places.get(theirs ? JAR : abroad ? TORNADO : LOADER);
        gate.busy = now;
        var region = regions.computeIfAbsent(owner(name), r -> new Region(theirs ? thrown++ == 0 ? add(gate.at, -1.6, -0.4, 0.4) : home(gate.at, thrown - 2, false) : r.isEmpty() ? places.get(INTERPRETER).at : home(gate.at, abroad ? far++ : near++, abroad)));
        double[] by = direction(name);
        double r = region.middle == places.get(INTERPRETER).at ? 1.35 + 0.25 * part(name, 7) : 0.1 + 0.235 * Math.cbrt(region.stars.size() + 0.5);
        double[] to = add(region.middle, by[0] * r, by[1] * r, by[2] * r);
        Star friend = null;
        double best = Double.MAX_VALUE;
        for (var other : region.stars) {
            double d = distance(other.target(), to);
            if (d < best) {
                best = d;
                friend = other;
            }
        }
        var star = new Star(name, 0, theirs ? -1 : 0, friend, now, event.at(), List.of(event.line()));
        star.go(gate.at, now, 1e-3);
        star.go(to, now, FLIGHT);
        region.stars.add(star);
        classes.put(name, star);
        newest = star;
    }

    /** Packages go around their gate in the order in which the JVM needs them. */
    private static double[] home(double[] gate, int i, boolean abroad) {
        int turn = (i * 19 + 24) % 48;
        double z = 1 - (turn + 0.5) / 24;
        double angle = turn * 2.399963 + i / 48;
        double flat = Math.sqrt(1 - z * z);
        double far = (abroad ? 2.1 : 2.5) + 0.028 * Math.min(i, 60);
        return add(gate, far * flat * Math.cos(angle) * 1.25, far * flat * Math.sin(angle) * 1.1, far * z * 0.85);
    }

    /** Where machine code stays. */
    private double[] slot(Star star) {
        var cache = places.get(CODE);
        if (star.mine()) {
            return add(cache.at, 0, -0.4, 0);
        }
        double[] by = direction(star.name + star.id);
        double r = 0.75 + 1.0 * Math.cbrt(part(star.name, star.id));
        return add(cache.at, by[0] * r, by[1] * r, by[2] * r);
    }

    private static double[] add(double[] a, double x, double y, double z) {
        return new double[] {a[0] + x, a[1] + y, a[2] + z};
    }

    private static double part(String name, int seed) {
        int h = name.hashCode() * 31 + seed * 0x9E3779B9;
        h = (h ^ (h >>> 15)) * 0x85EBCA6B;
        h = (h ^ (h >>> 13)) * 0xC2B2AE35;
        return ((h ^ (h >>> 16)) & 0xffffff) / (double) 0x1000000;
    }

    private static double[] direction(String name) {
        double z = 2 * part(name, 1) - 1;
        double angle = 2 * Math.PI * part(name, 2);
        double flat = Math.sqrt(1 - z * z);
        return new double[] {flat * Math.cos(angle), flat * Math.sin(angle), z};
    }

    private static double distance(double[] a, double[] b) {
        return Math.hypot(Math.hypot(a[0] - b[0], a[1] - b[1]), a[2] - b[2]);
    }

    int classes() {
        return loaded;
    }

    Star newest() {
        return newest;
    }

    Star star(String name) {
        return classes.get(name);
    }

    /** The best machine code of somebody's method that got to the code cache, or null. */
    Star mine(double now) {
        Star best = null;
        for (var star : code.values()) {
            if (star.mine() && now >= star.landed && now < star.gone && (best == null || star.level > best.level)) {
                best = star;
            }
        }
        return best;
    }

    /** What a compiler works on right now, or null. */
    private Star underway(boolean second, double now) {
        Star last = null;
        for (var star : code.values()) {
            if ((star.level == 4) == second && star.landed == Double.MAX_VALUE && now < star.gone && (last == null || !last.mine())) {
                last = star;
            }
        }
        return last;
    }

    List<Star> all() {
        var all = new ArrayList<Star>(classes.size() + code.size());
        all.addAll(classes.values());
        all.addAll(code.values());
        return all;
    }

    Iterable<Place> places() {
        return places.values();
    }

    /** A few words about a part, for under its name. */
    String about(Place place, double now) {
        return switch (place.name) {
            case LOADER -> String.format("%,d classes%s", loaded, loaded < 1.5 * classes.size() ? "" : ", a star for every " + Narrator.nth(Math.round(loaded / (double) classes.size())));
            case THREADS -> visited > 0 ? visited + " when we came" : threads > 1 ? "main and " + threads + " more" : "main";
            case INTERPRETER -> mine(now) == null && classes.containsKey("Yours") ? "runs your method" : "runs what is not compiled";
            case C1, C2 -> {
                var star = underway(place.name.equals(C2), now);
                yield star == null ? place.name.equals(C1) ? "compiles fast" : "compiles for speed" : star.mine() ? "compiles your method" : "compiles " + brief(star.name);
            }
            case CODE -> String.format("%,d pieces of machine code", installed.size());
            case HEAP -> used[1] == 0 ? "" : String.format("%,d of %,d MB in use", used[0] * regionSize, used[1] * regionSize);
            case COLLECTOR -> collector + (collections == 0 ? ", no pause yet" : String.format(java.util.Locale.ROOT, ", %d %s, last %.1f ms%s", collections, collections == 1 ? "pause" : "pauses", lastPause, lastCollected.isEmpty() ? "" : ", " + lastCollected));
            case JAR -> String.format("%,d of its classes", classesThrown);
            case NATIVE -> "outside of the heap";
            case TORNADO -> "compiles Java for the GPU";
            default -> "";
        };
    }

    static String brief(String name) {
        int method = name.indexOf("::");
        String type = method < 0 ? name : name.substring(0, method);
        int hidden = type.indexOf('/');
        type = hidden < 0 ? type : type.substring(0, hidden);
        return type.substring(type.lastIndexOf('.') + 1) + (method < 0 ? "" : "." + name.substring(method + 2));
    }

    /** What a moment adds to the picture. @param seed light of Genesis @param copies megabytes on their way: parts of the way, negative for the way back @param kernel the GPU works @param orbit seconds that Java threads could run @param veil how much of the sky is hidden, 0 to 1 @param close how close one is to the heap, 0 to 1 */
    record Extra(double seed, double[] copies, boolean kernel, double orbit, boolean paused, double cold, Story.Crew crew, double at, double veil, double close) {
    }

    /** Fills what the GPU needs for one picture. @return number of sprites and of strokes */
    int[] fill(FloatArray sprites, FloatArray strokes, FloatArray heap, double now, double seconds, Extra extra) {
        code.values().removeIf(s -> now > s.gone + 1.5);
        var out = new Out(sprites, strokes);
        out.cold = extra.cold;
        out.clear = 1 - extra.veil;
        if (extra.seed > 0) {
            out.put(places.get(LOADER).at, 0.3 + 0.8 * extra.seed, 2.4 * extra.seed, 2.1 * extra.seed, 2.6 * extra.seed, extra.seed);
        }
        ways(out, now);
        for (var place : places.values()) {
            if (place.here() && place.radius > 0) {
                boolean busy = place.name.equals(C1) && underway(false, now) != null || place.name.equals(C2) && underway(true, now) != null || place.name.equals(COLLECTOR) && extra.paused || place.name.equals(GPU) && extra.kernel;
                double light = 0.30 + 1.2 * Math.exp(-1.1 * (now - place.since)) + (busy ? 0.8 + 0.25 * Math.sin(now * 9) : 0.35 * Math.exp(-3 * (now - place.busy)));
                out.cold = place.name.equals(COLLECTOR) ? 0 : extra.cold; // while time stands still, everything else turns to ice
                ring(out, place, light);
                out.cold = extra.cold;
            }
        }
        for (var star : classes.values()) {
            double age = now - star.since;
            double[] at = star.place(now);
            double born = Math.exp(-2.2 * age);
            double flash = 1 + 5 * born;
            if (star.level < 0) { // out of the jar
                out.put(at, 0.044, 1.1 * flash, 0.5 * flash, 0.3 * flash, 0);
            } else {
                out.put(at, 0.034, 0.5 * flash, 0.56 * flash, 0.68 * flash, 0);
            }
            if (age < FLIGHT) { // it leaves a trail
                out.stroke(star.place(now - 0.09), at, 0.4 * born, 0.45 * born, 0.7 * born);
            }
            if (star.near != null && age > FLIGHT * 0.6) {
                double b = Math.min(1, (age - FLIGHT * 0.6) * 1.2) * 0.075;
                out.stroke(at, star.near.place(now), 0.55 * b, 0.75 * b, 1.25 * b);
            }
        }
        code(out, now);
        mine(out, now, seconds, extra);
        if (extra.kernel) {
            out.put(places.get(GPU).at, 0.3, 4 * LIME[0], 4 * LIME[1], 4 * LIME[2], 1);
        } else if (places.get(GPU).here()) {
            out.put(places.get(GPU).at, 0.13, LIME[0], LIME[1], LIME[2], 0.8);
        }
        for (double way : extra.copies) {
            double part = Math.abs(way);
            double[] from = places.get(NATIVE).at;
            double[] to = places.get(GPU).at;
            double[] p = {from[0] + (to[0] - from[0]) * part, 0, from[2] + (to[2] - from[2]) * part - 7 * part * (1 - part)};
            out.put(p, 0.13, way > 0 ? 1.6 : LIME[0], way > 0 ? 2.0 : LIME[1], way > 0 ? 2.8 : LIME[2], 0.35);
        }
        int[] there = new int[used[1]]; // one region lies far behind the others, so only those that are there get a place
        for (int i = 0, n = 0; i < end && n < there.length; i++) {
            if (!use[i].isEmpty()) {
                there[n++] = i;
            }
        }
        int unit = unit(there.length);
        for (int place = 0; place < REGIONS; place++) {
            int n = (int) ((long) place * unit / regionSize);
            int i = n < there.length ? there[n] : MOST_REGIONS - 1;
            double[] c = switch (use[i]) {
                case "" -> new double[] {0, 0, 0, 0};
                case "FREE" -> new double[] {0.5, 0.75, 1.1, 0.05};
                case "EDEN" -> new double[] {0.2, 1.5, 1.35, 0.36};
                case "SURV" -> new double[] {2.2, 0.4, 1.2, 0.8};
                default -> new double[] {0.75, 0.32, 1.9, 0.26};
            };
            double flash = use[i].isEmpty() ? 0 : Math.exp(-2.5 * (now - changed[i]));
            for (int k = 0; k < 3; k++) {
                heap.set(REGION * place + k, (float) c[k]);
            }
            heap.set(REGION * place + 3, (float) (c[3] * (1 + 2.5 * flash) * out.clear * (1 + 9 * extra.close)));
        }
        return new int[] {out.sprites, out.strokes};
    }

    /** Megabytes for one place in the picture of the heap. */
    private int unit(int regions) {
        int unit = 1;
        while ((long) regions * regionSize > (long) REGIONS * unit) {
            unit *= 2;
        }
        return unit;
    }

    /** Where a part of the heap is on the map. The same as Eye.dust does. @param megabytes from the beginning of the heap, or less than 0 if nobody knows */
    double[] inHeap(double megabytes) {
        int region = (int) (megabytes / regionSize);
        if (megabytes < 0 || region >= MOST_REGIONS || use[region].isEmpty()) {
            return places.get(HEAP).at.clone();
        }
        int before = 0;
        for (int i = 0; i < region; i++) {
            before += use[i].isEmpty() ? 0 : 1;
        }
        int place = (int) ((before * (long) regionSize + megabytes % regionSize) / unit(used[1]));
        return new double[] {-10.4 + 21.2 * Math.pow(((place >> 4) + 0.5) / 128, 0.6), -1.7 + 3.4 * ((place & 15) + 0.5) / 16, -4.2};
    }

    /** What the collector uses a part of the heap for, in words, or "". */
    String region(double megabytes) {
        int region = (int) (megabytes / regionSize);
        return megabytes < 0 || region >= MOST_REGIONS || use[region].isEmpty() ? "" : "region " + region + switch (use[region]) {
            case "EDEN" -> ", for new objects";
            case "SURV" -> ", for survivors";
            case "OLD" -> ", for old objects";
            default -> "";
        };
    }

    /** Faint lines, for the ways that things take. */
    private void ways(Out out, double now) {
        String[][] ways = {{JAR, LOADER}, {LOADER, INTERPRETER}, {THREADS, INTERPRETER}, {INTERPRETER, C1}, {INTERPRETER, C2}, {C1, CODE}, {C2, CODE}, {NATIVE, GPU}, {TORNADO, GPU}};
        for (var way : ways) {
            var a = places.get(way[0]);
            var b = places.get(way[1]);
            if (a.here() && b.here()) {
                double far = distance(a.at, b.at);
                double light = 0.10 * Math.min(1, now - Math.max(a.since, b.since));
                double from = a.radius / far;
                double to = 1 - b.radius / far;
                int dashes = 14;
                for (int i = 0; i < dashes; i++) {
                    double p = from + (to - from) * (i + 0.2) / dashes;
                    double q = from + (to - from) * (i + 0.7) / dashes;
                    out.stroke(between(a.at, b.at, p), between(a.at, b.at, q), light, light * 1.1, light * 1.5);
                }
            }
        }
    }

    private static double[] between(double[] a, double[] b, double part) {
        return new double[] {a[0] + (b[0] - a[0]) * part, a[1] + (b[1] - a[1]) * part, a[2] + (b[2] - a[2]) * part};
    }

    private static void ring(Out out, Place place, double light) {
        int parts = 56;
        for (int k = 0; k < 2; k++) { // two rings, a little tilted, so that they look round from everywhere
            double r = place.radius * (1 + 0.07 * k);
            double b = light * (k == 0 ? 0.55 : 0.2);
            double[] last = null;
            for (int i = 0; i <= parts; i++) {
                double angle = 2 * Math.PI * i / parts;
                double[] at = add(place.at, r * Math.cos(angle) * 0.96, r * Math.cos(angle) * (0.28 - 0.5 * k), r * Math.sin(angle));
                if (last != null) {
                    out.stroke(last, at, place.color[0] * b, place.color[1] * b, place.color[2] * b);
                }
                last = at;
            }
        }
    }

    private void code(Out out, double now) {
        double crowd = Math.min(1, Math.sqrt(160.0 / Math.max(1, code.size())));
        for (var star : code.values()) {
            double[] at = star.place(now);
            double[] c = star.level == 4 ? GOLD : BLUE;
            boolean there = now >= star.landed;
            double left = now < star.gone ? 1 : Math.exp(-4 * (now - star.gone));
            double power = (there ? 1 + (star.mine() ? 8 : 3) * Math.exp(-2.2 * (now - star.landed)) : 0.9 + 0.4 * Math.sin(now * 17)) * left * (star.mine() ? 1 : crowd);
            double size = star.mine() ? 0.115 * (1 + (there ? 1.4 * Math.exp(-2.6 * (now - star.landed)) : 0)) : 0.032 + 0.003 * Math.sqrt(Math.min(400, star.bytes));
            out.put(at, size, c[0] * power, c[1] * power, c[2] * power, star.mine() ? there ? 1 : 0.4 : star.level == 4 ? 0.4 : 0);
            if (star.flies(now)) {
                double b = (star.mine() ? 0.8 : 0.35 * crowd) * left;
                double[] a = at;
                for (int i = 1; i <= 4; i++) { // a tail
                    double[] before = behind(star, now - 0.035 * i, at);
                    out.stroke(before, a, c[0] * b / i, c[1] * b / i, c[2] * b / i);
                    a = before;
                }
            }
        }
    }

    /** Where it was a moment ago, on its present leg. */
    private static double[] behind(Star star, double then, double[] now) {
        return then < star.legs.peek().begin ? now : star.place(then);
    }

    /** The method itself in the interpreter, and the main thread, which goes around the code that it runs. */
    private void mine(Out out, double now, double seconds, Extra extra) {
        if (!classes.containsKey("Yours")) {
            return;
        }
        var best = mine(now);
        double[] home = places.get(INTERPRETER).at;
        double fall = 5 * Math.exp(-1.6 * (now - fell));
        double light = best == null ? 1.5 : 0.35;
        double born = 4 * Math.exp(-2 * (now - classes.get("Yours").since));
        out.put(home, 0.1, (0.9 + born) * light + 2 * fall, (0.9 + born) * light + 0.5 * fall, (1.0 + born) * light + 0.4 * fall, best == null ? 0.5 : 0);
        if (fall > 0.05) {
            out.put(places.get(CODE).at, 0.25, 2 * fall, 0.4 * fall, 0.25 * fall, 1);
        }
        double[] to = best == null ? home : places.get(CODE).at;
        double follow = 1 - Math.exp(-3.5 * seconds);
        for (int i = 0; i < 3; i++) {
            runner[i] += (to[i] - runner[i]) * follow;
        }
        threads = extra.crew == null ? 1 : extra.crew.workers();
        if (extra.crew != null) {
            crew(out, extra);
            if (threads > 1) {
                return; // the main thread waits for them
            }
        }
        double[] last = null;
        for (int i = 0; i < 16; i++) {
            double angle = extra.orbit * 3.2 - i * 0.075;
            double[] at = add(runner, 0.5 * Math.cos(angle), 0.5 * Math.sin(angle), 0.17 * Math.sin(angle + 0.6));
            if (last == null) {
                out.put(at, 0.05, 3, 3, 3.2, 0.3);
            } else {
                double b = 1.1 * (1 - i / 16.0);
                out.stroke(last, at, b, b, 1.15 * b);
            }
            last = at;
        }
    }

    /** Threads around the method, and a spark for every part that is done. */
    private void crew(Out out, Extra extra) {
        var crew = extra.crew;
        double[] middle = places.get(CODE).at;
        int parts = crew.end().length;
        for (int i = 0; i < parts; i++) {
            double angle = 2 * Math.PI * (0.25 - i / (double) parts);
            double[] at = add(middle, 1.62 * Math.cos(angle), -1.3, 1.62 * Math.sin(angle));
            if (extra.at >= crew.end()[i]) {
                double fresh = Math.exp(-6 * (extra.at - crew.end()[i]) / Math.max(1, crew.end()[i] - crew.begin()[i]));
                out.put(at, 0.05, 1.7 + 4 * fresh, 1.15 + 3 * fresh, 0.45 + 2 * fresh, 0.15 + 0.6 * fresh);
            } else if (extra.at >= crew.begin()[i]) {
                out.put(at, 0.04, 0.7, 0.9, 1.4, 0);
            } else {
                out.put(at, 0.02, 0.25, 0.28, 0.36, 0);
            }
        }
        int n = crew.workers();
        if (n < 2 || extra.at > crew.to()) {
            return;
        }
        double[] home = places.get(THREADS).at;
        for (int w = 0; w < n; w++) {
            double mine = crew.from(); // its first part
            for (int i = 0; i < parts; i++) {
                if (crew.who()[i] == w) {
                    mine = crew.begin()[i];
                    break;
                }
            }
            double lead = Math.max(1, crew.to() - crew.from()) * 0.35;
            double there = Math.clamp(1 + (extra.at - mine) / lead, 0, 1);
            there = there * there * (3 - 2 * there);
            double[] last = null;
            for (int i = 0; i < 12; i++) {
                double angle = extra.orbit * (3.6 - 0.1 * w) + 2 * Math.PI * w / n - i * 0.07;
                double r = 0.45 + 0.75 * (w % 4) / 4.0;
                double tilt = (w % 3 - 1) * 0.5;
                double[] orbit = add(middle, r * Math.cos(angle), r * Math.sin(angle) * 0.8 - 0.3, r * Math.sin(angle) * (0.45 + 0.2 * tilt) + r * Math.cos(angle) * tilt);
                double[] at = between(home, orbit, Math.max(0, there - i * 0.012 * (1 - there)));
                if (last == null) {
                    out.put(at, 0.045, 3, 3, 3.2, 0.25);
                } else {
                    double b = 1.0 * (1 - i / 12.0);
                    out.stroke(last, at, b, b, 1.15 * b);
                }
                last = at;
            }
        }
    }

    /** Writes into the arrays for the GPU, as long as there is room. */
    private static final class Out {
        final FloatArray sprite;
        final FloatArray stroke;
        int sprites;
        int strokes;
        double cold;
        double clear = 1;

        Out(FloatArray sprite, FloatArray stroke) {
            this.sprite = sprite;
            this.stroke = stroke;
        }

        void put(double[] at, double size, double red, double green, double blue, double spikes) {
            if (sprites < MOST && clear > 0) {
                red *= clear;
                green *= clear;
                blue *= clear;
                double grey = (red + green + blue) * 0.3 * cold;
                red = red * (1 - cold) + 0.4 * grey;
                green = green * (1 - cold) + 0.7 * grey;
                blue = blue * (1 - cold) + 1.3 * grey;
                int s = SPRITE * sprites++;
                sprite.set(s, (float) at[0]);
                sprite.set(s + 1, (float) at[1]);
                sprite.set(s + 2, (float) at[2]);
                sprite.set(s + 3, (float) size);
                sprite.set(s + 4, (float) red);
                sprite.set(s + 5, (float) green);
                sprite.set(s + 6, (float) blue);
                sprite.set(s + 7, (float) spikes);
            }
        }

        void stroke(double[] from, double[] to, double red, double green, double blue) {
            if (strokes < MOST && clear > 0) {
                red *= clear;
                green *= clear;
                blue *= clear;
                double grey = (red + green + blue) * 0.3 * cold;
                red = red * (1 - cold) + 0.4 * grey;
                green = green * (1 - cold) + 0.7 * grey;
                blue = blue * (1 - cold) + 1.3 * grey;
                int s = STROKE * strokes++;
                for (int i = 0; i < 3; i++) {
                    stroke.set(s + i, (float) from[i]);
                    stroke.set(s + 3 + i, (float) to[i]);
                }
                stroke.set(s + 6, (float) red);
                stroke.set(s + 7, (float) green);
                stroke.set(s + 8, (float) blue);
            }
        }
    }
}
