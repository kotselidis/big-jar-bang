package demo.bigjarbang;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * The clock. It decides which moment of the watched JVM is on the screen, and how slowly time goes by there.
 * Every speed is on the page, and no moment is left out: between two slow scenes, time goes faster.
 */
final class Story {

    private static final long BEHIND = 200_000_000; // live is so many nanoseconds ago
    private static final double FASTEST = 25;
    private static final double PAUSE = 1.0; // seconds between two lines

    /** Where one looks at, and from how far. */
    record View(double x, double y, double z, double distance) {
    }

    private static final View ALL = new View(-0.6, 0, -0.5, 27.5);
    private static final View JAR = new View(-8.5, 0, 0, 37);
    private static final View OPENING = new View(-13.5, 0, 1.0, 21);
    private static final View METHOD = new View(6.4, 0, 0.9, 16.5);
    private static final View HEAP = new View(-0.6, 0, -2.0, 20);
    private static final View FLOCK = new View(0, 0, 0, 30);
    private static final View ACROSS = new View(10.3, 0, 0, 48);
    private static final View BRIDGE = new View(22.8, 0, 0, 22);

    /** A scene in slow motion. @param to its end, which may not be known yet @param slower so many times @param hold seconds that the last picture stays @param clip what the narrator says, or null */
    private record Scene(double from, DoubleSupplier to, double slower, View view, double hold, Supplier<String> caption, Narrator.Clip clip) {
        Scene(double from, DoubleSupplier to, double slower, View view, double hold, Supplier<String> caption) {
            this(from, to, slower, view, hold, caption, null);
        }
    }

    /** A run on the CPU. @param workers threads @param begin of each part, on the clock of the watched JVM @param who worked on it */
    record Crew(double from, double to, int workers, double[] begin, double[] end, int[] who) {
    }

    /** Numbers of a moment. @param note what one has to know about them */
    record Result(String title, List<String[]> rows, String note) {
    }

    private final Living living;
    private final Sky sky;
    private final Deque<Scene> scenes = new ArrayDeque<>();
    private Scene scene; // the one that runs
    private double spoken; // seconds since its line began
    private double held; // seconds that its last picture is on the screen
    private boolean begun;
    private boolean live;
    private double at; // nanoseconds in the life of the watched JVM
    private double speed; // of its nanoseconds in one of ours
    private int next; // event
    private double orbit; // our seconds in which Java threads could run
    private boolean paused;
    private Event genesis;
    private Event object;
    private Event yours;
    private Event gold;

    private char wish; // the moment that somebody asked for
    private long asked; // when, in the life of the watched JVM
    private boolean prepared; // its scenes are known
    private Result result;
    private Result coming; // what to show when the scenes are over
    private String told = "";
    private double toldSince;
    private Living.Said flock; // the million threads
    private final List<Living.Said> runs = new ArrayList<>(); // on the GPU

    private final Narrator narrator;
    private boolean voice;
    private int tour; // 1 for one core, 2 for all of them, 3 for the GPU, more for a moment that somebody asked for, 0 for none
    private final Deque<Supplier<Narrator.Clip>> agenda = new ArrayDeque<>(); // what is left of the story; null asks for the moment
    private Narrator.Clip talk; // what she says while time goes by as usual
    private double talked;
    private Narrator.Clip verdict;
    private Crew one;
    private Crew all;
    private final Thrown jar; // or null
    private final boolean jarRuns;
    private boolean jarOver;
    private Fall fall; // into an object, or null
    private Dive dive; // into the method, or null
    private final java.util.Set<String> spokenOf = new java.util.HashSet<>(); // what happened to the object before

    /** The story of a jar. @param runs false if its classes are only loaded */
    Story(Living living, Sky sky, Narrator narrator, Thrown jar, boolean runs) {
        this.living = living;
        this.sky = sky;
        this.narrator = narrator;
        this.voice = false;
        this.jar = jar;
        this.jarRuns = runs;
        sky.clear();
    }

    /** @param tour a story with a narrator, or 0 @param voice false to read her words only */
    Story(Living living, Sky sky, Narrator narrator, int tour, boolean voice) {
        this.living = living;
        this.narrator = narrator;
        this.tour = tour;
        this.voice = voice;
        this.jar = null;
        this.jarRuns = false;
        switch (tour) {
            case 1 -> plan("one.work", '1');
            case 2 -> plan("all.work", 'm');
            case 3 -> plan("gpu.work", 'c');
            default -> { }
        }
        this.sky = sky;
        sky.clear();
    }

    private static final String MOMENTS = "sgtmcpod";
    /** The number of one more story: a visit to somebody's program. */
    static final int VISIT = 20;
    static final int TWINS = 21;

    /** A visit to a program that already runs. */
    Story(Living living, Sky sky, Narrator narrator, boolean voice) {
        this.living = living;
        this.sky = sky;
        this.narrator = narrator;
        this.voice = voice;
        this.jar = null;
        this.jarRuns = false;
        sky.clear();
        tour = VISIT;
        agenda.add(() -> clip("inside.live", 0));
    }

    /** The number of the story that is told about a moment, or 0. */
    static int moment(char wish) {
        return MOMENTS.indexOf(wish) < 0 ? 0 : 4 + MOMENTS.indexOf(wish);
    }

    /** Tells about a moment while it happens. */
    void tell(char wish, boolean voice) {
        if (!free() || tour != 0 || moment(wish) == 0 || wish == 'p' != (living.visit() != null)) {
            return;
        }
        this.voice = voice;
        tour = moment(wish);
        result = null;
        if (wish == 'o' || wish == 'd') {
            if (wish == 'o') {
                fallIn();
            } else {
                diveIn();
            }
            return;
        }
        plan(switch (wish) {
            case 's' -> "bet.work";
            case 'g' -> "garbage.work";
            case 't' -> "million.work";
            case 'm' -> "all.work";
            case 'p' -> "pause.work";
            default -> "gpu.work";
        }, wish);
    }

    private void plan(String before, char wish) {
        agenda.add(() -> clip(before, 0));
        agenda.add(() -> {
            ask(wish);
            return null;
        });
        agenda.add(() -> verdict);
    }

    /** One line for each step of the way down. */
    private void fallIn() {
        agenda.add(() -> clip("deep.work", 0));
        agenda.add(() -> {
            ask('o');
            return null;
        });
        String[] lines = {"deep.heap", "deep.page", "deep.bits"};
        for (int i = 0; i < lines.length; i++) {
            int level = i + 1;
            agenda.add(() -> {
                if (fall == null) {
                    return null; // it did not work
                }
                fall.to(level);
                return clip(lines[level - 1], 0);
            });
        }
        agenda.add(() -> fall == null ? null : clip("deep.fields", 0));
    }

    /** One line for each shape of the method. */
    private void diveIn() {
        agenda.add(() -> clip("code.work", 0));
        agenda.add(() -> {
            ask('w');
            return null;
        });
        String[] lines = {"code.java", "code.bytes", "code.gpu"};
        for (int i = 0; i < lines.length; i++) {
            int level = i + 1;
            agenda.add(() -> {
                if (dive == null || level == Dive.GPU && !dive.hasGpu()) {
                    return null;
                }
                dive.to(level);
                return clip(lines[level - 1], 0);
            });
        }
        agenda.add(() -> dive == null ? null : clip(dive.hasGpu() ? "code.end" : "code.none", 0));
    }

    /** Shows one shape of the method. */
    void shape(int level) {
        if (dive != null && tour == 0) {
            dive.to(Math.clamp(level, 1, dive.hasGpu() ? Dive.GPU : 2));
        }
    }

    Dive dive() {
        return dive;
    }

    /** Asks the watched program to do something with the object. @param what a letter that Star.java knows, or 128 and more for a bit */
    void touch(char what, boolean voice) {
        if (fall != null && fall.arrived() && tour == 0) {
            this.voice = voice;
            living.ask(what);
        }
    }

    /** Back to the sky. */
    void rise() {
        if (fall != null) {
            endTour();
            fall.to(0);
        } else if (dive != null) {
            endTour();
            dive.to(0);
        }
    }

    /** Somebody made a fist in front of the camera. @return whether something happens */
    boolean squeeze(boolean voice) {
        if (fall != null) {
            touch('C', voice);
            return fall.arrived() && tour == 0;
        }
        if (!free() || tour != 0 || living.visit() != null) {
            return false;
        }
        living.ask('f');
        remark("hands.fist", voice);
        return true;
    }

    /** Says something that belongs to no story, and only the first time aloud. */
    void remark(String line, boolean voice) {
        if (tour == 0) {
            talked = 0;
            talk = narrator.clip(line, 0, voice && spokenOf.add(line));
        }
    }

    Fall fall() {
        return fall;
    }

    /** What happened to the object. She says it once, and after that one can read it. */
    private void tellTouch(String why) {
        if (tour != 0 || !fall.arrived()) {
            return;
        }
        String line = switch (why) {
            case "planet", "bit", "on", "off", "locked", "hash", "again", "moved", "stayed" -> "deep." + why;
            case "moved-only" -> sky.region(fall.megabytes()).endsWith("old objects") ? "deep.old" : null;
            default -> null;
        };
        talked = 0;
        talk = line == null ? null : narrator.clip(line, 0, voice && spokenOf.add(line));
    }

    private Narrator.Clip clip(String id, double number) {
        return narrator.clip(id, number, voice);
    }

    private void endTour() {
        tour = 0;
        agenda.clear();
        talk = null;
    }

    void again() {
        endTour();
        fall = null;
        dive = null;
        jarOver = false;
        sky.clear();
        next = 0;
        begun = false;
        live = false;
        scene = null;
        scenes.clear();
        wish = 0;
        result = null;
        coming = null;
        flock = null;
        told = "";
    }

    void skip() {
        endTour();
        if (fall != null) {
            fall.to(Fall.BITS);
        }
        if (dive != null) {
            dive.to(dive.hasGpu() ? Dive.GPU : 2);
        }
        scene = null;
        scenes.clear();
        if (coming != null) {
            finish();
        }
    }

    int tour() {
        return tour;
    }

    /** What the narrator says now, or null. */
    Narrator.Clip clip() {
        var clip = scene != null && at >= scene.from ? scene.clip : scene == null ? talk : null;
        return clip != null && clip.seconds().isDone() ? clip : null; // a number is spoken when its sound is ready
    }

    /** The run on the CPU that is on the screen, or null. */
    Crew crew() {
        if (scene == null || wish != 'm' && wish != '1' || one == null) {
            return null;
        }
        return all != null && at > one.to + (all.from - one.to) / 2 ? all : one;
    }

    /** Scenes that last as long as the narrator speaks. They share the time between two moments, so that it goes by evenly. */
    private void tell(double from, double to, View view, String... ids) {
        var clips = new ArrayList<Narrator.Clip>();
        for (String id : ids) {
            clips.add(clip(id, id.equals("jvm.heap") ? living.megabytes("Heap Max Capacity") / 1024.0 : 0));
        }
        double seconds = clips.stream().mapToDouble(c -> c.lasts() + PAUSE).sum();
        double slower = round(seconds * 1e9 / Math.max(1, to - from));
        double begin = from;
        for (var clip : clips) {
            double end = clip == clips.getLast() ? to : begin + (to - from) * (clip.lasts() + PAUSE) / seconds;
            scenes.add(new Scene(begin, () -> end, slower, view, 0, clip::text, clip));
            begin = end;
        }
    }

    /** These lines, and one about what this JVM runs with. */
    private String[] setup(String... ids) {
        boolean known = living.collector().equals("G1") && living.megabytes("Heap Max Capacity") > 0;
        return known ? java.util.stream.Stream.concat(java.util.Arrays.stream(ids), java.util.stream.Stream.of("jvm.heap")).toArray(String[]::new) : ids;
    }

    /** Time stands almost still while she speaks. */
    private void tellAt(double moment, View view, Narrator.Clip clip) {
        scenes.add(new Scene(moment, () -> moment, 1e6, view, clip.lasts() + PAUSE, clip::text, clip));
    }

    /** Whether somebody may ask for a moment. */
    boolean free() {
        return begun && live && wish == 0 && living.alive() && jar == null && fall == null && dive == null;
    }

    void ask(char wish) {
        if (free()) {
            this.wish = wish;
            asked = living.now();
            prepared = false;
            result = null;
            coming = null;
            verdict = null;
            told = "";
            living.ask(wish);
        }
    }

    private static double round(double slower) {
        double unit = Math.max(1, Math.pow(10, Math.floor(Math.log10(Math.max(1, slower))) - 1));
        return Math.max(1, Math.round(slower / unit) * unit);
    }

    /** A scene that takes so many of our seconds. */
    private static Scene scene(double from, double to, double seconds, View view, double hold, Supplier<String> caption) {
        return new Scene(from, () -> to, round(seconds * 1e9 / Math.max(1, to - from)), view, hold, caption);
    }

    /** The whole beginning has to be over, to know how slowly to show it. */
    private void begin() {
        var first = living.size() == 0 ? null : living.get(0);
        object = living.first(Event.Kind.CLASS, "java.lang.Object", 0, 0);
        genesis = living.first(Event.Kind.GENESIS, null, 0, 0);
        if (jar != null) {
            open();
            return;
        }
        if (living.visit() != null) {
            at = living.came();
            begun = true;
            if (tour == VISIT) {
                int classes = (int) living.count(Event.Kind.CLASS, living.came());
                tellAt(at, ALL, clip("inside.here", classes < 1000 ? classes : Math.round(classes / 100.0) * 100));
                tellAt(at, ALL, clip("inside.work", 0));
            }
            return;
        }
        yours = living.first(Event.Kind.CLASS, "Yours", 0, 0);
        gold = living.first(Event.Kind.INSTALLED, Sky.MINE, 4, 0);
        if (object == null || yours == null || gold == null && living.now() < yours.at() + 1_500_000_000L) {
            return;
        }
        at = first.at() - 0.15e6;
        begun = true;
        double end = gold == null ? yours.at() + 3e6 : gold.at();
        if (tour > 1) { // the short way
            tell(at, end, ALL, setup(tour == 2 ? "all.birth" : "gpu.birth"));
            return;
        }
        if (tour == 1) {
            var compilers = living.first(Event.Kind.PART, Sky.INTERPRETER, 0, object.at());
            var fast = living.first(Event.Kind.COMPILING, Sky.MINE, 0, yours.at());
            var blue = living.first(Event.Kind.INSTALLED, Sky.MINE, 0, yours.at());
            tell(at, object.at(), ALL, setup("one.birth", "one.parts"));
            if (compilers != null && compilers.at() < yours.at()) {
                tell(object.at(), yours.at(), ALL, "one.classes", "one.compilers");
            } else {
                tell(object.at(), yours.at(), ALL, "one.classes");
            }
            if (fast != null && blue != null && gold != null && fast.at() < blue.at() && blue.at() < gold.at()) {
                tell(yours.at(), fast.at(), METHOD, "one.method");
                tell(fast.at(), blue.at(), METHOD, "one.blue");
                tell(blue.at(), gold.at(), METHOD, "one.hot");
                tellAt(gold.at(), METHOD, clip("one.gold", (gold.at() - yours.at()) / 1e6));
            } else {
                tell(yours.at(), end, METHOD, "one.method");
            }
            return;
        }
        scenes.add(scene(at, object.at(), 7, ALL, 0, this::parts));
        scenes.add(scene(object.at(), yours.at(), 12, ALL, 0, this::parts));
        scenes.add(scene(yours.at(), end, 10, METHOD, 4.5, this::method));
    }

    /** The same for a jar: until most of what it loads at first is there. */
    private void open() {
        var out = living.thrown();
        long now = living.now();
        boolean over = !living.alive();
        if (object == null || out.isEmpty() && !over || !out.isEmpty() && !over && now < out.getFirst().at() + 2_500_000_000L) {
            return;
        }
        at = living.get(0).at() - 0.15e6;
        begun = true;
        if (out.isEmpty()) {
            yours = living.get(living.size() - 1);
            scenes.add(scene(at, yours.at(), 10, ALL, 1, this::parts));
            return;
        }
        yours = out.getFirst();
        long limit = yours.at() + 2_500_000_000L;
        var first = out.stream().filter(e -> e.at() <= limit).toList();
        double end = Math.max(yours.at() + 2e6, first.get((int) ((first.size() - 1) * 0.95)).at());
        scenes.add(scene(at, object.at(), 4, ALL, 0, this::parts));
        scenes.add(scene(object.at(), yours.at(), 6, ALL, 0, this::parts));
        scenes.add(scene(yours.at(), end, 18, OPENING, 1, () -> jarRuns ? "Your jar unfolds. Every coral star is one of its classes, and it appears when the program needs it."
                : "Your jar unfolds. Every coral star is one of its classes. They are loaded, but nothing of your jar runs."));
    }

    /** The numbers of a jar: when its program ended, or when all of its classes are there. */
    private void sum() {
        double end = sky.lastEvent();
        boolean over = !living.alive() && next >= living.size();
        if (jarOver || jarRuns && !over || !jarRuns && !over && living.output().isEmpty()) {
            return;
        }
        jarOver = true;
        var rows = new ArrayList<String[]>();
        rows.add(new String[] {"Classes from your jar", String.format(Locale.ENGLISH, "%,d of %,d", sky.classesThrown(), Math.max(jar.classes(), sky.classesThrown()))});
        rows.add(new String[] {"Pieces of machine code", String.format(Locale.ENGLISH, "%,d", sky.installed())});
        var pauses = living.pauses(0).stream().filter(Event::collects).toList();
        rows.add(new String[] {"Pauses of the garbage collector", pauses.isEmpty() ? "none" : String.format(Locale.ROOT, "%d, together %.1f ms", pauses.size(), pauses.stream().mapToLong(Event::size).sum() / 1e6)});
        if (jarRuns) {
            rows.add(new String[] {"Last sign of life after", String.format(Locale.ROOT, "%.2f s", end / 1e9)});
        }
        boolean many = sky.classesThrown() + 500 > Sky.MOST / 2;
        String said = living.lastWords().isEmpty() ? "" : "It ended with: " + living.lastWords() + " ";
        result = new Result(jar.name(), rows, said + (jarRuns ? "The program ended. Java loads a class when it is needed for the first time, so not all of them had to come." : living.output().isEmpty() ? "" : living.output().getLast())
                + (many ? " There is room for " + String.format(Locale.ENGLISH, "%,d", Sky.MOST / 2) + " stars, so not every class has one." : ""));
    }

    private String parts() {
        var latest = sky.latest();
        if (latest == null) {
            return "A JVM has started. It builds itself, part by part.";
        }
        if (genesis != null && at > genesis.at() - genesis.size() && at < genesis.at() && !latest.name.equals(Sky.LOADER)) {
            return "Genesis. That is what HotSpot, the JVM, calls this step itself.";
        }
        return switch (latest.name) {
            case Sky.CODE -> "The code cache: machine code lives here.";
            case Sky.HEAP -> "The heap, for Java objects. " + (living.megabytes("Heap Max Capacity") == 0 ? "" : "It begins with " + Living.size(living.megabytes("Heap Initial Capacity")) + ", and may grow to " + Living.size(living.megabytes("Heap Max Capacity")) + ". ") + living.collector() + ", the garbage collector, looks after it.";
            case Sky.LOADER -> "The class loader. Every star is a class that Java needs before it can run your method.";
            case Sky.INTERPRETER -> "The interpreter: it runs methods that have no machine code yet.";
            case Sky.THREADS -> "Threads: they run the code.";
            default -> "C1 and C2, the two compilers. They wait for methods that get hot.";
        };
    }

    private String method() {
        var fast = living.first(Event.Kind.COMPILING, Sky.MINE, 0, yours.at());
        if (gold != null && at >= gold.at()) {
            return String.format(Locale.ROOT, "Gold. From loaded to the best machine code took %.2f milliseconds.", (gold.at() - yours.at()) / 1e6);
        }
        if (fast == null || at < fast.at()) {
            return "Your method. The interpreter runs it, step by step.";
        }
        var blue = living.first(Event.Kind.INSTALLED, Sky.MINE, 0, yours.at());
        if (blue == null || at < blue.at()) {
            return "It is called so often that C1 compiles it, quickly.";
        }
        var second = living.first(Event.Kind.COMPILING, Sky.MINE, 4, yours.at());
        return second == null || at < second.at() ? "Blue: machine code from C1 is in the code cache." : "It is still hot, so C2 compiles it again, and takes more care.";
    }

    /** Looks whether everything is known about the moment that somebody asked for. */
    private void prepare() {
        switch (wish) {
            case 's' -> {
                var said = living.said("surprise", asked);
                if (said == null) {
                    return;
                }
                var lost = living.first(Event.Kind.DEOPTIMIZED, Sky.MINE, 0, said.at());
                if (lost == null) {
                    if (living.now() > said.at() + 700_000_000L) {
                        verdict = clip("bet.none", 0);
                        coming = new Result("No bet was lost", List.of(), "C2 makes a bet when a method has a branch that nobody ever took. Your method has none, or the bet was lost before. Run it again for a new JVM, with an if that small numbers never reach.");
                        prepared = true;
                    }
                    return;
                }
                var blue = living.first(Event.Kind.INSTALLED, Sky.MINE, 0, lost.at());
                var again = living.first(Event.Kind.INSTALLED, Sky.MINE, 4, lost.at());
                if (again == null && living.now() < lost.at() + 1_000_000_000L) {
                    return;
                }
                double end = again == null ? lost.at() + 3e6 : again.at();
                boolean quick = blue != null && blue.at() < end;
                double turn = quick ? blue.at() : end;
                tell(lost.at() - (turn - lost.at()) * 0.15, turn, METHOD, "bet.lost");
                if (quick) {
                    tell(turn, end, METHOD, "bet.blue");
                }
                if (again != null) {
                    tellAt(end, METHOD, clip("bet.gold", (end - lost.at()) / 1e6));
                }
                verdict = clip("bet.end", 0);
                var rows = new ArrayList<String[]>();
                rows.add(new String[] {"Why, in the JVM's words", lost.line().replaceAll(".*trap_bci=\\d+ (?:osr_bci=\\d+ )?(\\w+) .*", "$1")});
                if (blue != null) {
                    rows.add(new String[] {"Machine code from C1 after", String.format(Locale.ROOT, "%.2f ms", (blue.at() - lost.at()) / 1e6)});
                }
                if (again != null) {
                    rows.add(new String[] {"Machine code from C2 after", String.format(Locale.ROOT, "%.2f ms", (again.at() - lost.at()) / 1e6)});
                }
                coming = new Result("One surprising number", rows, "This is called deoptimization. It is normal: bets make code fast, and a lost one costs little.");
                prepared = true;
            }
            case 'g' -> {
                var from = living.said("garbage", asked);
                var done = living.said("garbage-done", asked);
                if (from == null || done == null) {
                    return;
                }
                var pauses = living.pauses(from.at()).stream().filter(p -> p.at() <= done.at() && p.name().startsWith("G1")).toList();
                prepared = true;
                if (pauses.isEmpty()) {
                    boolean known = living.collector().equals("G1");
                    verdict = known ? clip("garbage.none", 0) : null;
                    coming = new Result(known ? "No collection was needed" : "The heap can only be shown with G1, and this JVM uses " + living.collector(), List.of(), "");
                    return;
                }
                int most = 0; // the longest one is worth to be seen slowly
                for (int i = 1; i < pauses.size(); i++) {
                    most = pauses.get(i).size() > pauses.get(most).size() ? i : most;
                }
                var first = pauses.get(most);
                double stop = first.at() - first.size();
                tell(most == 0 ? from.at() : pauses.get(most - 1).at(), stop, HEAP, "garbage.fill");
                tell(stop, first.at(), HEAP, "garbage.stop");
                tellAt(first.at(), HEAP, clip("garbage.go", first.size() / 1e6));
                verdict = clip("garbage.end", done.number(0) / 1e9);
                double longest = pauses.stream().mapToLong(Event::size).max().orElse(0) / 1e6;
                double all = pauses.stream().mapToLong(Event::size).sum() / 1e6;
                coming = new Result("Garbage", List.of(new String[] {"Made in 1.5 seconds", String.format(Locale.ROOT, "%.1f GB", done.number(0) / 1e9)},
                        new String[] {"Pauses", String.valueOf(pauses.size())}, new String[] {"Longest pause", String.format(Locale.ROOT, "%.1f ms", longest)},
                        new String[] {"All pauses together", String.format(Locale.ROOT, "%.0f ms", all)}),
                        "The collector copies what is still used, in pink, and takes back the rest at once. What costs time is the survivors, not the garbage.");
            }
            case '1', 'm' -> {
                if (living.said("cores-done", asked) == null) {
                    return;
                }
                prepared = true;
                one = crew("one");
                double alone = (one.to - one.from) / 1e6;
                if (wish == '1') {
                    tell(one.from, one.to, METHOD, "one.run", "one.alone");
                    verdict = alone < 1000 ? clip("one.end.ms", alone) : clip("one.end.s", alone / 1000);
                    coming = new Result("One core", List.of(new String[] {"A billion calls", ms(alone)}, new String[] {"One call", String.format(Locale.ROOT, "%.2f ns", alone * 1e6 / CALLS)}), "1,073,741,824 calls, in plain Java. This is the last run of a few, when everything was warm.");
                    return;
                }
                all = crew("all");
                double together = (all.to - all.from) / 1e6;
                var first = clip("all.one", 0);
                scenes.add(new Scene(one.from, () -> one.to, round(Math.max(11, first.lasts() + PAUSE) * 1e9 / (one.to - one.from)), METHOD, 0.5, first::text, first));
                double same = scenes.getLast().slower;
                tellAt(one.to + (all.from - one.to) * 0.7, METHOD, clip("all.ready", 0));
                scenes.add(new Scene(all.from - 0.4e9 / same, () -> all.to, same, METHOD, 3, () -> all.workers + " threads, one for every core, in the same slow motion."));
                verdict = clip("all.end", alone / together);
                coming = new Result("All cores were " + Narrator.shown(alone / together) + " times as fast", List.of(new String[] {"One thread", ms(alone)}, new String[] {all.workers + " threads, one for every core", ms(together)}),
                        "1,073,741,824 calls of your method in both cases, in plain Java. Cores can be of different kinds, they share power and memory, and other programs want them too.");
            }
            case 't' -> {
                flock = living.said("threads", asked);
                var started = living.said("threads-started", asked);
                if (flock == null || started == null) {
                    return;
                }
                prepared = true;
                double from = flock.at();
                tell(from, started.at(), FLOCK, "million.begin");
                var sleep = clip("million.sleep", 0);
                scenes.add(new Scene(started.at(), () -> {
                    var done = living.said("threads-done", asked);
                    return done == null ? Double.MAX_VALUE : done.at();
                }, 0.5, FLOCK, 0.5, sleep::text, sleep));
                coming = new Result("", List.of(), ""); // its numbers are known at the end
            }
            case 'c' -> {
                var failed = living.said("gpu-failed", asked);
                if (failed != null) {
                    verdict = clip("gpu.failed", 0);
                    coming = new Result("The GPU did not run it", List.of(), String.join(" ", failed.more()));
                    prepared = true;
                    return;
                }
                var from = living.said("gpu", asked);
                var measured = living.said("measured", asked);
                if (from == null || measured == null) {
                    return;
                }
                boolean known = !runs.isEmpty(); // TornadoVM is there since the last time
                runs.clear();
                runs.addAll(living.allSaid("gpu-run", asked));
                prepared = true;
                var first = runs.getFirst();
                var last = runs.getLast();
                double end = first.at() + first.number(0);
                double cores = measured.number(1);
                double warm = measured.number(3);
                double worst = measured.number(4);
                double begin = last.at() - 0.02 * last.number(0);
                double back = last.at() + last.number(0) - last.number(5);
                double there = back - last.number(4);
                verdict = cores >= warm ? clip("gpu.faster", cores / warm) : clip("gpu.slower", 0);
                double compiled = first.at() + first.number(1);
                if (!known) {
                    tell(from.at(), first.at(), ACROSS, "gpu.classes");
                    tell(first.at(), compiled, ACROSS, "gpu.compile");
                    tell(compiled, end, ACROSS, "gpu.first");
                }
                tell(begin, there, BRIDGE, "gpu.there");
                tell(there, back, BRIDGE, "gpu.kernel");
                tell(back, last.at() + last.number(0), BRIDGE, "gpu.back");
                String times = cores >= warm ? String.format(Locale.ROOT, "The GPU was %.1f times as fast", cores / warm) : String.format(Locale.ROOT, "The GPU was %.1f times slower", warm / cores);
                coming = new Result(times, List.of(new String[] {String.format("All %.0f CPU cores", measured.number(0)), ms(cores)}, new String[] {"GPU, first time, with compiling", ms(measured.number(2))},
                        new String[] {"GPU, after that, with copying", ms(warm)}, new String[] {"Largest difference in a result", worst > 1e6 ? "very large" : String.format(Locale.ROOT, "%.5f%%", worst * 100)}),
                        "1,073,741,824 calls of your method, in plain Java on both sides, and measured while this picture stood still. The CPU does not use the Vector API, which could make it faster.");
            }
            case 'p' -> {
                var pause = living.pauses(at).stream().filter(Event::collects).filter(p -> p.at() > at).findFirst().orElse(null);
                if (pause != null) {
                    prepared = true;
                    double stop = Math.max(at, pause.at() - pause.size());
                    tell(stop, pause.at(), living.collector().equals("G1") ? HEAP : ALL, "pause.stop");
                    tellAt(pause.at(), living.collector().equals("G1") ? HEAP : ALL, clip("pause.go", pause.size() / 1e6));
                    coming = new Result("One pause", List.of(new String[] {"All Java threads stood still for", String.format(Locale.ROOT, "%.2f ms", pause.size() / 1e6)}, new String[] {"Why, in the JVM's words", pause.name()}),
                            "This was a real pause in " + living.visit().name + ", a moment ago.");
                } else if (living.now() > asked + 30_000_000_000L || !living.alive()) {
                    prepared = true;
                    verdict = clip("pause.none", 0);
                    coming = new Result("No pause in 30 seconds", List.of(), "Give the program something to do, and try again.");
                }
            }
            case 'o' -> {
                if (living.said("bits", asked) != null) {
                    fall = new Fall(living, asked);
                    prepared = true;
                    coming = new Result("", List.of(), "");
                } else if (living.now() > asked + 8_000_000_000L || !living.alive()) {
                    prepared = true;
                    coming = new Result("No way in", List.of(), "The other JVM did not let us read its memory. " + living.lastWords());
                }
            }
            case 'w' -> {
                var failed = living.said("wrote-nothing", asked);
                boolean over = failed != null || living.said("wrote", asked) != null || living.now() > asked + 20_000_000_000L || !living.alive();
                if (over) {
                    prepared = true;
                    coming = new Result("", List.of(), "");
                    try {
                        dive = living.dive(failed == null ? "" : String.join(" ", failed.more()));
                    } catch (java.io.IOException | RuntimeException e) {
                        coming = new Result("No way in", List.of(), "The class file could not be read: " + e.getMessage());
                    }
                }
            }
            default -> prepared = true;
        }
    }

    private static final double CALLS = 1L << 30;

    private Crew crew(String name) {
        var run = living.said(name, asked);
        var parts = living.allSaid(name + "-part", asked);
        double[] begin = parts.stream().mapToDouble(Living.Said::at).toArray();
        double[] end = parts.stream().mapToDouble(p -> p.at() + p.number(1)).toArray();
        return new Crew(run.at(), run.at() + run.number(0), (int) run.number(1), begin, end, parts.stream().mapToInt(p -> (int) p.number(0)).toArray());
    }

    private static String ms(double ms) {
        return ms >= 100 ? String.format(Locale.ENGLISH, "%,.0f ms", ms) : String.format(Locale.ROOT, "%.1f ms", ms);
    }

    /** The profiler tells how long the parts of a run took. That they came one after the other is ours. @return 0 copies there, 1 works, 2 copies back */
    private int step(Living.Said run) {
        double back = run.at() + run.number(0) - run.number(5);
        double there = back - run.number(4);
        return at < there ? 0 : at < back ? 1 : 2;
    }

    private void finish() {
        if (wish == 't' && flock != null) {
            var times = flockTimes();
            if (times != null) {
                verdict = clip("million.end", times[0] / 1e6);
                coming = new Result("One million virtual threads", List.of(new String[] {"All started after", String.format(Locale.ROOT, "%.2f s", times[0] / 1e6)},
                        new String[] {"The first one ended after", String.format(Locale.ROOT, "%.2f s", times[1] / 1e6)}, new String[] {"The last one ended after", String.format(Locale.ROOT, "%.2f s", times[2] / 1e6)}),
                        times[0] < times[1] ? "So for a while, all million were there at the same time. Each one wrote down its own beginning and end. The way that it flies is ours."
                                : "Each one wrote down its own beginning and end. The way that it flies is ours.");
            }
        }
        result = coming != null && !coming.title.isEmpty() ? coming : null;
        coming = null;
        wish = 0;
    }

    /** Microseconds: the last beginning, the first end, the last end. */
    private long[] flockTimes() {
        try {
            var file = living.threads();
            if (file == null) {
                return null;
            }
            long[] t = {0, Long.MAX_VALUE, 0};
            for (int i = 0; i < Eye.COMETS; i++) {
                int from = file.getAtIndex(java.lang.foreign.ValueLayout.JAVA_INT, i);
                int to = file.getAtIndex(java.lang.foreign.ValueLayout.JAVA_INT, Eye.COMETS + i);
                if (to == 0) {
                    return null; // somebody skipped the end
                }
                t[0] = Math.max(t[0], from);
                t[1] = Math.min(t[1], to);
                t[2] = Math.max(t[2], to);
            }
            return t;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** @param seconds since the last picture @param now our seconds */
    void step(double seconds, double now) {
        if (!begun) {
            begin();
            return;
        }
        if (wish != 0 && !prepared) {
            prepare();
        }
        double present = living.now() - BEHIND;
        double before = at;
        if (scene == null && !scenes.isEmpty()) {
            scene = scenes.poll();
            held = 0;
            spoken = 0;
        }
        if (scene != null) {
            live = false;
            double end = scene.to.getAsDouble();
            spoken += at >= scene.from && (scene.clip == null || scene.clip.seconds().isDone()) ? seconds : 0;
            if (at < scene.from) { // quickly to where it begins
                speed = Math.max(1, Math.max(speed, (scene.from - at) / 0.5e9));
                at = Math.min(scene.from, at + speed * seconds * 1e9);
            } else if (at < end) {
                speed = 1 / scene.slower;
                at = Math.min(Math.min(end, at + speed * seconds * 1e9), Math.max(at, present));
            } else {
                held += seconds;
                speed = 1 / scene.slower;
                if (held < scene.hold || scene.clip != null && spoken < scene.clip.lasts() + PAUSE * 0.8) { // she always finishes
                    at = Math.min(at + speed * seconds * 1e9, Math.max(at, present));
                } else {
                    scene = null;
                }
            }
        } else if (waits()) { // time waits for it, so that nothing is seen too early
            at = Math.min(at + seconds * 1e9, Math.max(at, asked));
            speed = 1;
        } else if (!live) {
            if (coming != null) {
                finish();
            }
            speed = Math.min(Math.max(FASTEST, (present - at) / 2.5e9), Math.max(speed, 1e-4) * Math.exp(4.2 * seconds));
            at += speed * seconds * 1e9;
            if (at >= present) {
                at = Math.max(before, present);
                live = true;
            }
        } else {
            if (coming != null) {
                finish();
            }
            speed = 1;
            at = Math.max(before, present);
            goOn(seconds);
            if (jar != null && result == null) {
                sum();
            }
        }
        if (fall != null) {
            String why = fall.step(at, seconds, now);
            if (why != null) {
                tellTouch(why);
            }
            if (fall.over()) {
                fall = null;
            }
        }
        if (dive != null) {
            dive.step(seconds);
            if (dive.over()) {
                dive = null;
            }
        }
        while (next < living.size() && living.get(next).at() <= at) {
            sky.take(living.get(next++), now);
        }
        paused = living.pauses(at).stream().anyMatch(p -> p.at() - p.size() <= at && at <= p.at());
        if (!paused) {
            orbit += seconds;
        }
        for (var run : runs) {
            if (at > run.at() + run.number(1)) {
                sky.appear(Sky.GPU, now, "");
            }
        }
        if (!runs.isEmpty() && at > runs.getFirst().at() - 0.3e9) {
            sky.appear(Sky.NATIVE, now, "");
        }
    }

    /** The next thing of the story, when the last one is over. */
    private void goOn(double seconds) {
        if (tour == 0 && talk == null || wish != 0) {
            return;
        }
        if (talk != null) {
            talked += talk.seconds().isDone() ? seconds : 0;
            if (talked < talk.lasts() + PAUSE) {
                return;
            }
            talk = null;
        }
        if (agenda.isEmpty()) {
            endTour();
            return;
        }
        talk = agenda.poll().get();
        talked = 0;
    }

    /** What this moment adds to the map. */
    Sky.Extra extra(double cold) {
        double[] copies = {};
        boolean kernel = false;
        if (scene != null && scene.view == BRIDGE && !runs.isEmpty()) {
            var run = runs.getLast();
            int step = step(run);
            kernel = step == 1;
            double back = run.at() + run.number(0) - run.number(5);
            double there = back - run.number(4);
            if (step == 0) {
                copies = train((at - (there - run.number(3))) / run.number(3), 1);
            } else if (step == 2) {
                copies = train((at - back) / run.number(5), -1);
            }
        } else if (at > 0) {
            for (var run : runs) {
                kernel |= at > run.at() + run.number(0) - run.number(5) - run.number(4) && at < run.at() + run.number(0) - run.number(5);
            }
        }
        return new Sky.Extra(seed(), copies, kernel, orbit, paused, cold, crew(), at, dive != null ? dive.veil() : fall == null ? 0 : fall.veil(), fall == null ? 0 : fall.close());
    }

    /** Sixteen megabytes, one after the other. */
    private static double[] train(double part, int way) {
        var on = new ArrayList<Double>();
        for (int i = 0; i < 16; i++) {
            double p = part * 1.6 - i * 0.04;
            if (p > 0 && p < 1) {
                on.add(way > 0 ? p : -(1 - p));
            }
        }
        return on.stream().mapToDouble(d -> d).toArray();
    }

    /** How much of Genesis is over, 0 to 1. The first light is not brighter than that. */
    private double seed() {
        if (!begun || genesis == null) {
            return 0;
        }
        double grown = Math.clamp((at - genesis.at() + genesis.size()) / genesis.size(), 0, 1);
        double after = Math.max(0, at - object.at()) / Math.max(1, yours.at() - object.at());
        return grown * grown * Math.exp(-7 * after);
    }

    double at() {
        return begun ? at : 0;
    }

    boolean paused() {
        return paused;
    }

    double orbit() {
        return orbit;
    }

    /** Microseconds since the first of the million threads, or -1 if there are none on the screen. */
    double flock() {
        return flock == null || at < flock.at() || at > flock.at() + 60e9 ? -1 : (at - flock.at()) / 1e3;
    }

    boolean isLive() {
        return begun && live;
    }

    long asked() {
        return asked;
    }

    boolean waits() {
        return wish != 0 && !prepared && wish != 'p'; // for a pause one waits in the present
    }

    Result result() {
        return result;
    }

    void close() {
        result = null;
    }

    String pace() {
        if (!begun) {
            return "";
        }
        if (live && !waits()) {
            return String.format(Locale.ROOT, "LIVE, %.1f s behind", BEHIND / 1e9);
        }
        double slower = 1 / speed;
        return waits() ? "waiting" : slower >= 1.5 ? String.format(Locale.ENGLISH, "%,d× slower than real", Math.round(slower)) : speed > 1.5 ? "fast forward " + Math.round(speed) + "×" : "real speed";
    }

    View view() {
        if (!begun) {
            return ALL;
        }
        return scene != null ? scene.view : jar != null ? living.thrown().isEmpty() ? ALL : JAR : waits() && wish == 'c' ? ACROSS : waits() && (wish == '1' || wish == 'm') ? METHOD : result != null && !runs.isEmpty() && result.title.startsWith("The GPU") ? ACROSS : ALL;
    }

    String caption() {
        if (!living.alive() && jar == null) {
            return living.visit() != null ? living.lastWords().isEmpty() ? "The program ended." : living.lastWords() : "The JVM ended. " + living.lastWords();
        }
        if (!begun) {
            return "";
        }
        if (scene != null && at >= scene.from) {
            return scene.caption.get();
        }
        if (talk != null) {
            return talk.text();
        }
        if (waits()) {
            return switch (wish) {
                case 's' -> "A number that your method never saw before is on its way.";
                case 'g' -> "The program makes garbage. In a moment you see it slowly.";
                case 't' -> "The program starts a million threads.";
                case 'o' -> "";
                case 'w' -> "TornadoVM writes your method as a program for the GPU.";
                case '1', 'm' -> "The other JVM measures. This picture stands still meanwhile, to leave it the CPU.";
                default -> "The other JVM measures. This picture stands still meanwhile, to leave it the GPU.";
            };
        }
        return "";
    }
}
