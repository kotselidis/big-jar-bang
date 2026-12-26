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

    private final Path folder;
    private final Process process;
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
        this(folder -> {
            Yours.compile(text, folder);
            return List.of("-cp", "." + java.io.File.pathSeparator + Yours.tornado(), "Life");
        });
    }

    /** Starts a JVM for a jar. @param run false to load its classes only, and run nothing of it */
    Living(Path jar, boolean run, String arguments) throws Yours.Broken, IOException {
        this(folder -> {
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

    private Living(Program program) throws Yours.Broken, IOException {
        folder = Files.createTempDirectory("big-jar-bang");
        Process started = null;
        try {
            var what = program.in(folder);
            var log = folder.resolve("jvm.log");
            var out = folder.resolve("said.txt");
            var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xlog:disable", "-Xlog:" + Reader.LOG + ":file=" + log.getFileName() + ":uptimenanos,tags:filecount=0", "-Dtornado.device.memory=1GB"));
            if (System.getProperty("tornado.metal.priority") != null) {
                command.add("-Dtornado.metal.priority=" + System.getProperty("tornado.metal.priority"));
            }
            command.addAll(what);
            var builder = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true).redirectOutput(out.toFile());
            builder.environment().remove("TORNADOVM_HOME");
            started = builder.start();
            process = started;
            var reader = new Reader();
            Thread.ofPlatform().daemon().name("log").start(() -> follow(log, line -> hear(reader.read(line))));
            Thread.ofPlatform().daemon().name("words").start(() -> follow(out, this::word));
        } finally {
            if (started == null) {
                delete();
            }
        }
    }

    /** Reads a file while somebody still writes it. */
    private void follow(Path file, Consumer<String> to) {
        try {
            while (open && !Files.exists(file)) {
                Thread.sleep(2);
            }
            try (var in = new RandomAccessFile(file.toFile(), "r")) {
                var line = new java.io.ByteArrayOutputStream();
                byte[] some = new byte[1 << 16];
                while (open) {
                    int n = in.read(some);
                    if (n <= 0) {
                        Thread.sleep(4);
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
        } catch (IOException | InterruptedException e) {
            // the folder is gone, and so is the JVM
        }
    }

    private void hear(Event event) {
        if (event == null) {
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
            return events.stream().limit(2000).filter(e -> e.kind() == Event.Kind.PART && e.name().equals(Sky.HEAP)).findFirst().map(e -> e.line().substring(e.line().indexOf("Using ") + 6)).orElse("");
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
        if (collector().isEmpty() || megabytes("Heap Max Capacity") == 0) {
            return rows;
        }
        String workers = setting("Parallel Workers");
        rows.add(new String[] {"Collector", collector() + (workers.isEmpty() ? "" : ", up to " + workers + " threads")});
        rows.add(new String[] {"Heap", size(megabytes("Heap Initial Capacity")) + ", may grow to " + size(megabytes("Heap Max Capacity"))});
        if (!setting("Heap Region Size").isEmpty()) {
            rows.add(new String[] {"Heap regions", size(megabytes("Heap Region Size")) + " each"});
        }
        rows.add(new String[] {"Version", setting("Version").replaceAll(" \\(.*", "")});
        if (!workers.isEmpty()) { // among the last of these lines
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

    void ask(char wish) {
        try {
            var to = process.getOutputStream();
            to.write(wish);
            to.flush();
        } catch (IOException e) {
            // it ended
        }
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
        return process.isAlive();
    }

    /** The last words of a JVM that ended. */
    String lastWords() {
        return lastWords;
    }

    @Override
    public void close() {
        open = false;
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
