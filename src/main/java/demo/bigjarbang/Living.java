package demo.bigjarbang;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** A second JVM with somebody's method in it, everything that it wrote about itself so far, and what the program in it says. */
final class Living implements AutoCloseable {

    /** Something that the program says. @param at nanoseconds since its JVM started */
    record Said(long at, String what, String[] more) {
        double number(int i) {
            return Double.parseDouble(more[i]);
        }
    }

    private record Raw(long nano, String what, String[] more) {
    }

    private static final String KERNELS = "kernels.txt"; // TornadoVM writes down there what it made
    private final Path folder;
    private final Process process; // or null for a visit
    private final Visit visit; // or null for a JVM of ours
    private final String text; // of the method, or ""
    private static final int MOST = 2_000_000; // events of a visit
    private volatile boolean full;
    private volatile long cost; // nanoseconds that a program stood still because we came
    private final List<Event> events = new ArrayList<>();
    private final List<Event> pauses = new ArrayList<>();
    private final java.util.ArrayDeque<String> output = new java.util.ArrayDeque<>();
    private final List<Raw> says = new ArrayList<>();
    private long zero = Long.MAX_VALUE; // our clock when that JVM started, as good as we can tell
    private long mark = -1; // when it loaded the class Mark, on the clock of its log
    private volatile boolean open = true;
    private volatile String lastWords = "";
    private MemorySegment threads;
    private volatile List<String[]> setup;

    /** Compiles the method and starts the JVM. */
    Living(String text) throws Yours.Broken, IOException {
        this(text, folder -> {
            Yours.compile(text, folder);
            return List.of("--sun-misc-unsafe-memory-access=allow", "-cp", "." + java.io.File.pathSeparator + Yours.tornado(), "Life");
        });
    }

    /** Starts a JVM for a jar. @param run false to load its classes only, and run nothing of it */
    Living(Path jar, boolean run, String arguments) throws Yours.Broken, IOException {
        this("", folder -> {
            Files.copy(jar, folder.resolve(Thrown.FILE));
            if (!run) {
                Yours.compileUnfold(folder);
                return List.of("-cp", ".", "Unfold", Thrown.FILE);
            }
            var all = new ArrayList<>(List.of("-jar", Thrown.FILE));
            all.addAll(Thrown.words(arguments));
            return all;
        });
    }

    private interface Program {
        List<String> in(Path folder) throws Yours.Broken, IOException;
    }

    private Living(String text, Program program) throws Yours.Broken, IOException {
        this.text = text;
        folder = Files.createTempDirectory("big-jar-bang");
        Process started = null;
        try {
            var what = program.in(folder);
            var log = folder.resolve("jvm.log");
            var out = folder.resolve("said.txt");
            var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xlog:disable", "-Xlog:" + Reader.LOG + ":file=" + log.getFileName() + ":uptimenanos,tags:filecount=0", "-Dtornado.device.memory=1GB",
                    "-Dtornado.print.kernel=True", "-Dtornado.print.kernel.dir=" + folder.resolve(KERNELS)));
            if (System.getProperty("tornado.metal.priority") != null) {
                command.add("-Dtornado.metal.priority=" + System.getProperty("tornado.metal.priority"));
            }
            command.addAll(what);
            var builder = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true).redirectOutput(out.toFile());
            builder.environment().remove("TORNADOVM_HOME");
            started = builder.start();
            process = started;
            visit = null;
            var reader = new Reader();
            Thread.ofPlatform().daemon().name("log").start(() -> follow(log, line -> hear(reader.read(line))));
            Thread.ofPlatform().daemon().name("words").start(() -> follow(out, this::word));
        } finally {
            if (started == null) {
                delete();
            }
        }
    }

    /** Looks into a program that already runs. */
    Living(long pid, String name) throws Yours.Broken, IOException {
        text = "";
        folder = Files.createTempDirectory("big-jar-bang").toRealPath();
        process = null;
        Visit to = null;
        boolean here = false;
        try {
            var log = folder.resolve("jvm.log");
            to = new Visit(pid, name, log);
            to.begin();
            var wrote = new ArrayList<Event>(); // until we have seen the rest
            var reader = new Reader();
            var early = new boolean[] {true};
            Thread.ofPlatform().daemon().name("log").start(() -> follow(log, line -> {
                var event = reader.read(line);
                synchronized (wrote) {
                    if (!early[0]) {
                        hear(event);
                    } else if (event != null) {
                        wrote.add(event);
                    }
                }
            }));
            var there = to.look();
            synchronized (wrote) {
                zero = System.nanoTime() - there.getFirst().at();
                mark = there.getFirst().at();
                there.forEach(this::hear);
                Visit.meanwhile(there, wrote).forEach(this::hear);
                cost = wrote.stream().filter(e -> e.kind() == Event.Kind.PAUSE && e.name().equals("PrintClassHierarchy")).mapToLong(Event::size).sum();
                early[0] = false;
            }
            here = true;
        } finally {
            visit = to;
            if (!here) {
                close();
            }
        }
    }

    /** The visit, or null for a JVM of ours. */
    Visit visit() {
        return visit;
    }

    /** When a visit began, on the clock of that JVM. */
    long came() {
        return mark;
    }

    /** Reads a file while somebody still writes it. */
    private void follow(Path file, Consumer<String> to) {
        try {
            while (open && !Files.exists(file)) {
                Thread.sleep(2);
            }
            var line = new java.io.ByteArrayOutputStream();
            byte[] some = new byte[1 << 16];
            while (open) {
                var key = Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class).fileKey();
                boolean old = false; // a visited JVM puts a full file away, and begins a new one
                try (var in = new RandomAccessFile(file.toFile(), "r")) {
                    while (open) {
                        int n = in.read(some);
                        if (n <= 0) {
                            if (old) {
                                break;
                            }
                            Thread.sleep(4);
                            old = visit != null && in.getFilePointer() > 1 << 20 && Files.exists(file) && !java.util.Objects.equals(key, Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class).fileKey());
                            continue;
                        }
                        for (int i = 0; i < n; i++) {
                            if (some[i] != '\n') {
                                line.write(some[i]);
                            } else {
                                to.accept(line.toString(StandardCharsets.UTF_8));
                                line.reset();
                            }
                        }
                    }
                }
            }
        } catch (IOException | InterruptedException e) {
            // the folder is gone, and so is the JVM
        }
    }

    private void hear(Event event) {
        if (event == null || full) {
            return;
        }
        long now = System.nanoTime();
        synchronized (events) {
            events.add(event);
            zero = Math.min(zero, now - event.at());
            if (event.kind() == Event.Kind.PAUSE) {
                pauses.add(event);
            } else if (event.kind() == Event.Kind.CLASS && event.name().equals("Mark")) {
                mark = event.at();
            }
            if (visit != null && events.size() > MOST) {
                full = true;
                Thread.startVirtualThread(visit::leave);
            }
        }
    }

    /** What the JVM wrote about one of its settings, or "". */
    String setting(String name) {
        synchronized (events) {
            for (var event : events.subList(0, Math.min(events.size(), 2000))) { // they are among its first words
                if (event.kind() == Event.Kind.SETTING && event.name().startsWith(name + ": ")) {
                    return event.name().substring(name.length() + 2);
                }
            }
            return "";
        }
    }

    /** The garbage collector, such as G1, or "". */
    String collector() {
        synchronized (events) {
            return events.stream().limit(2000).filter(e -> e.kind() == Event.Kind.PART && e.name().equals(Sky.HEAP)).findFirst().map(Sky::collector).orElse("");
        }
    }

    /** Megabytes of a setting such as 768M or 12G, or 0. */
    int megabytes(String name) {
        String size = setting(name);
        if (!size.matches("\\d+[MGT]")) {
            return 0;
        }
        return Integer.parseInt(size.substring(0, size.length() - 1)) * switch (size.charAt(size.length() - 1)) {
            case 'G' -> 1 << 10;
            case 'T' -> 1 << 20;
            default -> 1;
        };
    }

    /** What this JVM runs with, for the page. Nobody chose it but the JVM itself, unless the environment has options for it. */
    List<String[]> setup() {
        if (setup != null) {
            return setup;
        }
        var rows = new ArrayList<String[]>();
        if (visit != null) {
            if (mark < 0) {
                return rows; // not in yet
            }
            rows.add(new String[] {"Program", visit.name});
            if (cost > 0) {
                rows.add(new String[] {"Our look cost it", String.format(java.util.Locale.ROOT, "%.1f ms", cost / 1e6)});
            }
        }
        boolean heap = megabytes("Heap Max Capacity") > 0;
        if (collector().isEmpty() || !heap && visit == null) {
            return rows;
        }
        String workers = setting("Parallel Workers");
        rows.add(new String[] {"Collector", collector() + (workers.isEmpty() ? "" : ", up to " + workers + " threads")});
        if (heap) {
            rows.add(new String[] {"Heap", size(megabytes("Heap Initial Capacity")) + ", may grow to " + size(megabytes("Heap Max Capacity"))});
        }
        if (!setting("Heap Region Size").isEmpty()) {
            rows.add(new String[] {"Heap regions", size(megabytes("Heap Region Size")) + " each"});
        }
        rows.add(new String[] {"Version", setting("Version").replaceAll(" \\(.*", "")});
        if (!workers.isEmpty() || visit != null) { // among the last of these lines
            setup = rows;
        }
        return rows;
    }

    static String size(int megabytes) {
        return megabytes >= 1024 && megabytes % 1024 == 0 ? megabytes / 1024 + " GB" : megabytes + " MB";
    }

    private void word(String line) {
        if (!line.startsWith("@ ")) {
            synchronized (events) {
                output.add(line.length() > 300 ? line.substring(0, 300) : line);
                if (output.size() > 8) {
                    output.poll();
                }
            }
            if (lastWords.isEmpty() && (line.startsWith("Exception") || line.startsWith("Error"))) {
                lastWords = line;
            }
            return;
        }
        String[] parts = line.split(" ", 4);
        synchronized (events) {
            says.add(new Raw(Long.parseLong(parts[1]), parts[2], parts.length < 4 ? new String[0] : parts[3].split(" ")));
        }
    }

    /** What the program said since a moment, on the clock of its JVM. @return null if it did not say that yet */
    Said said(String what, long since) {
        var all = allSaid(what, since);
        return all.isEmpty() ? null : all.getFirst();
    }

    List<Said> allSaid(String what, long since) {
        synchronized (events) {
            if (says.isEmpty() || mark < 0) {
                return List.of();
            }
            // the first word comes right after the class Mark was loaded, so our times are a little early and never late
            long offset = mark - says.getFirst().nano;
            return says.stream().filter(s -> s.what.equals(what)).map(s -> new Said(s.nano + offset, s.what, s.more)).filter(s -> s.at >= since).toList();
        }
    }

    private static final java.util.regex.Pattern HEAP = java.util.regex.Pattern.compile("0x(\\w+), size: \\d+ MB(?:, Compressed Oops mode: (?:32-bit|[^:,]*(?:: 0x(\\w+))?, Oop shift amount: (\\d+)))?");

    /** Where the heap begins, and how a short reference becomes an address: what is added to it, and by how many bits it is moved before. Null if the JVM did not say it. */
    long[] heap() {
        var m = HEAP.matcher(setting("Heap address"));
        return !m.matches() ? null : new long[] {Long.parseLong(m.group(1), 16), m.group(2) == null ? 0 : Long.parseLong(m.group(2), 16), m.group(3) == null ? 0 : Long.parseLong(m.group(3))};
    }

    void ask(char wish) {
        if (wish == 'o' && heap() != null && heap()[2] == 0) {
            wish = 'q'; // the same, but its references are whole addresses
        }
        if (process == null) {
            return; // it is not our program
        }
        try {
            var to = process.getOutputStream();
            to.write(wish);
            to.flush();
        } catch (IOException e) {
            // it ended
        }
    }

    /** The method in all of its shapes. @param failed why TornadoVM wrote nothing, or "" */
    Dive dive(String failed) throws IOException {
        var kernels = folder.resolve(KERNELS);
        String gpu = failed.isEmpty() && Files.exists(kernels) ? Dive.kernel(Files.readString(kernels)) : "";
        return new Dive(text.strip(), Dive.steps(Files.readAllBytes(folder.resolve("Yours.class")), Yours.before() + (int) text.lines().takeWhile(String::isBlank).count()), gpu, gpu.isEmpty() && failed.isEmpty() ? "TornadoVM did not write it down" : failed);
    }

    /** When the virtual threads began and ended: a million beginnings, then a million ends, in microseconds after the first one; 0 for not yet. */
    MemorySegment threads() throws IOException {
        if (threads == null) {
            var file = folder.resolve("threads.bin");
            if (!Files.exists(file) || Files.size(file) < 8L * Eye.COMETS) {
                return null;
            }
            try (var channel = FileChannel.open(file)) {
                threads = channel.map(FileChannel.MapMode.READ_ONLY, 0, 8L * Eye.COMETS, Arena.ofAuto());
            }
        }
        return threads;
    }

    int size() {
        synchronized (events) {
            return events.size();
        }
    }

    Event get(int i) {
        synchronized (events) {
            return events.get(i);
        }
    }

    /** @return the first event of a kind about a name since a moment, or null. A name of null is any name, a level of 0 is any level */
    Event first(Event.Kind kind, String name, int level, long since) {
        synchronized (events) {
            return events.stream().filter(e -> e.at() >= since && e.kind() == kind && (name == null || e.name().equals(name)) && (level == 0 || e.level() == level)).findFirst().orElse(null);
        }
    }

    /** How many there were at one moment. */
    long count(Event.Kind kind, long at) {
        synchronized (events) {
            return events.stream().takeWhile(e -> e.at() <= at).filter(e -> e.kind() == kind).count();
        }
    }

    /** The classes that came out of the jar. */
    List<Event> thrown() {
        synchronized (events) {
            return events.stream().filter(e -> e.kind() == Event.Kind.CLASS && Sky.thrown(e)).toList();
        }
    }

    /** The pauses that ended since a moment. */
    List<Event> pauses(double since) {
        synchronized (events) {
            int from = pauses.size();
            while (from > 0 && pauses.get(from - 1).at() >= since) {
                from--;
            }
            return List.copyOf(pauses.subList(from, pauses.size()));
        }
    }

    /** Nanoseconds since that JVM started. */
    long now() {
        synchronized (events) {
            return zero == Long.MAX_VALUE ? 0 : System.nanoTime() - zero;
        }
    }

    /** The last lines that the program wrote. */
    List<String> output() {
        synchronized (events) {
            return List.copyOf(output);
        }
    }

    boolean alive() {
        return process == null ? !full && visit.alive() : process.isAlive();
    }

    /** The last words of a JVM that ended. */
    String lastWords() {
        return full ? "We let it go after two million events, so that nobody runs out of memory. It goes on without us." : lastWords;
    }

    @Override
    public void close() {
        open = false;
        if (process == null) {
            if (visit != null) {
                visit.leave();
            }
            delete();
            return;
        }
        process.destroyForcibly();
        process.onExit().thenRun(this::delete);
    }

    private void delete() {
        try (var files = Files.walk(folder)) {
            for (var file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            // the system cleans its temporary folder
        }
    }
}
