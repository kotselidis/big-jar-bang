package demo.bigjarbang;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * A visit to a Java program that already runs. The JVM is asked with jcmd, which every JDK has: it writes its log for us from now on, and lists what is there. Nothing of ours is loaded into
 * it, and no setting of it changes. When we leave, the log ends.
 */
final class Visit {

    /** A program that one could look into. @param since how long it runs, or "" */
    public record Program(long pid, String name, String since) {
    }

    /** What we ask a JVM to write, if it knows the words. */
    private static final List<String> LOG = List.of("class+load", "jit+compilation=debug", "nmethod+install", "deoptimization=debug", "gc", "gc+region=trace", "safepoint");
    private static final int STARS = 5000; // for classes that are there already, so that there is room for new ones
    private static final int CODES = 2500;

    private static final Pattern CODE = Pattern.compile("(\\d+) (\\d) (-?\\d+) ([^(\\s]+)\\(.*");
    private static final Pattern PLACE = Pattern.compile("\\|\\s*(\\d+)\\|0x.*?\\|\\s*\\d+%\\|\\s*([A-Z]+)\\s*\\|.*");
    private static final Pattern MACHINE = Pattern.compile(".*[(,] ?(\\w+) gc[,)].*");

    private static final Pattern VERSION = Pattern.compile(".*? \\(([^,()\\s]+)[,)].*");

    final long pid;
    final String name;
    final Path log;
    private volatile boolean writes;

    /** @param log a file that the JVM will write */
    Visit(long pid, String name, Path log) {
        this.pid = pid;
        this.name = name;
        this.log = log;
    }

    /** @return one of the programs() */
    static Program find(long pid) throws Yours.Broken {
        return programs().stream().filter(p -> p.pid == pid).findFirst().orElseThrow(() -> new Yours.Broken("This program is not there any more"));
    }

    /** The Java programs of this user, without this one and the ones that it started. */
    static List<Program> programs() throws Yours.Broken {
        long me = ProcessHandle.current().pid();
        var all = new ArrayList<Program>();
        for (String line : jcmd("-l")) {
            String[] w = line.split(" ", 3);
            if (!w[0].matches("\\d+") || w.length > 1 && w[1].endsWith("sun.tools.jcmd.JCmd")) {
                continue;
            }
            long pid = Long.parseLong(w[0]);
            var process = ProcessHandle.of(pid);
            if (pid == me || process.isEmpty() || process.get().parent().map(p -> p.pid() == me).orElse(false)) {
                continue;
            }
            all.add(new Program(pid, name(w.length > 1 ? w[1] : "", w.length > 2 ? w[2] : ""), process.get().info().startInstant().map(Visit::since).orElse("")));
        }
        return all;
    }

    /** Only the name of a program. Its arguments may be secret, so nobody gets to see them. */
    static String name(String main, String arguments) {
        if (main.endsWith("SourceLauncher")) { // java Some.java
            String file = arguments.split(" ")[0];
            main = file.endsWith(".java") ? file : main;
        }
        return main.isBlank() ? "A Java program" : main.endsWith(".jar") || main.endsWith(".java") ? main.substring(main.lastIndexOf('/') + 1) : main.substring(main.indexOf('/') + 1);
    }

    private static String since(Instant start) {
        var d = Duration.between(start, Instant.now());
        return d.toDays() > 0 ? d.toDays() + (d.toDays() == 1 ? " day" : " days") : d.toHours() > 0 ? d.toHours() + " h " + d.toMinutesPart() + " min" : d.toMinutes() > 0 ? d.toMinutes() + " min" : Math.max(0, d.toSeconds()) + " s";
    }

    private static List<String> jcmd(String... words) throws Yours.Broken {
        try {
            var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "jcmd").toString()));
            command.addAll(Arrays.asList(words));
            var process = new ProcessBuilder(command).redirectErrorStream(true).start();
            process.getOutputStream().close();
            var kill = Thread.startVirtualThread(() -> { // a program that is stuck does not answer
                try {
                    if (!process.waitFor(20, TimeUnit.SECONDS)) {
                        process.destroyForcibly();
                    }
                } catch (InterruptedException e) {
                    // it answered
                }
            });
            var lines = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines().toList();
            int code = process.waitFor();
            kill.interrupt();
            if (code != 0) {
                throw new Yours.Broken("This program does not let anybody look into it" + lines.stream().filter(l -> l.contains("Exception")).findFirst().map(l -> ": " + l.replaceAll("^[\\w.]*\\.", "")).orElse(""));
            }
            return lines;
        } catch (IOException e) {
            throw new Yours.Broken("The tool jcmd is missing. It is part of every JDK");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Yours.Broken("Interrupted");
        }
    }

    private List<String> ask(String... words) throws Yours.Broken {
        var command = new ArrayList<>(List.of(String.valueOf(pid)));
        command.addAll(Arrays.asList(words));
        return jcmd(command.toArray(String[]::new));
    }

    /** The JVM begins to write. Two small files, one after the other, so that they stay small if nobody comes to say goodbye. */
    void begin() throws Yours.Broken {
        String tags = ask("VM.log", "list").stream().filter(l -> l.startsWith("Available log tags:")).findFirst().orElseThrow(() -> new Yours.Broken("Its Java is too old. Java 11 or newer can tell what it does"));
        var known = new HashSet<>(Arrays.asList(tags.substring(tags.indexOf(':') + 1).trim().split(", ")));
        var what = LOG.stream().filter(l -> known.containsAll(Arrays.asList(l.replaceAll("=.*", "").split("\\+")))).toList();
        writes = true;
        var answer = ask("VM.log", "output=\"" + log + "\"", "what=" + String.join(",", what), "decorators=uptimenanos,tags", "output_options=\"filecount=1,filesize=20M\"");
        if (answer.stream().noneMatch(l -> l.contains("successfully"))) {
            throw new Yours.Broken("This program does not write a log for us: " + answer.getLast());
        }
    }

    /** Nanoseconds since that JVM started. */
    long clock() throws Yours.Broken {
        for (String line : ask("VM.uptime")) {
            if (line.matches("[\\d.]+ s")) {
                return Math.round(Double.parseDouble(line.substring(0, line.length() - 2)) * 1e9);
            }
        }
        throw new Yours.Broken("This program does not tell the time");
    }

    /** Everything that is there already, as events at one moment. */
    List<Event> look() throws Yours.Broken {
        var classes = ask("VM.class_hierarchy");
        var code = ask("Compiler.codelist");
        var info = ask("VM.info"); // as late as possible, because the heap changes quickly
        int threads = ask("PerfCounter.print").stream().filter(l -> l.matches("java\\.threads\\.live=\\d+")).findFirst().map(l -> Integer.parseInt(l.substring(l.indexOf('=') + 1))).orElse(0);
        return events(clock(), classes, code, info, threads);
    }

    static List<Event> events(long at, List<String> classes, List<String> code, List<String> info, int threads) {
        var all = new ArrayList<Event>();
        String from = "[" + at + "ns][";
        boolean precious = false;
        var regions = new ArrayList<Event>();
        for (String line : info) {
            if (line.startsWith("# Java VM: ") || line.startsWith("vm_info: ") && all.isEmpty()) {
                String text = from + "VM.info] " + line;
                for (String part : new String[] {Sky.CODE, Sky.INTERPRETER, Sky.THREADS, Sky.HEAP, Sky.C1, Sky.C2}) {
                    all.add(new Event(at, Event.Kind.PART, part, 0, 0, 0, text));
                }
                var version = VERSION.matcher(line);
                if (version.matches()) {
                    all.add(new Event(at, Event.Kind.SETTING, "Version: " + version.group(1), 0, 0, 0, text));
                }
            } else if (line.startsWith("GC Precious Log:")) {
                precious = true;
            } else if (precious && line.startsWith(" ") && line.contains(": ")) {
                all.add(new Event(at, Event.Kind.SETTING, line.strip(), 0, 0, 0, from + "VM.info] " + line));
            } else if (precious && !line.isEmpty() && !line.startsWith(" ")) {
                precious = false;
            }
            var m = PLACE.matcher(line);
            if (m.matches()) {
                String use = switch (m.group(2)) {
                    case "F" -> "FREE";
                    case "E" -> "EDEN";
                    case "S" -> "SURV";
                    default -> "OLD";
                };
                regions.add(new Event(at, Event.Kind.REGION, use, 0, Integer.parseInt(m.group(1)), 0, from + "VM.info] " + line));
            }
        }
        if (threads > 0) {
            all.add(new Event(at, Event.Kind.SETTING, "Java threads: " + threads, 0, 0, 0, ""));
        }
        all.addAll(regions);
        var names = classes.stream().filter(l -> l.contains("/")).map(l -> new String[] {l.replaceFirst("^[| -]*", "").replaceFirst("/[^/]*$", ""), l}).toList();
        double step = Math.max(1, names.size() / (double) STARS);
        for (int i = 0; i < names.size(); i++) {
            boolean shines = (int) (i / step) != (int) ((i - 1) / step) || i == 0;
            all.add(new Event(at, Event.Kind.CLASS, names.get(i)[0], shines ? 0 : Event.COUNTED, 0, 0, from + "VM.class_hierarchy] " + names.get(i)[1].replaceFirst("^[| -]*", "")));
        }
        var pieces = code.stream().map(CODE::matcher).filter(m -> m.matches() && !m.group(2).equals("0") && m.group(3).equals("0")).toList();
        step = Math.max(1, pieces.size() / (double) CODES);
        for (int i = 0; i < pieces.size(); i++) {
            var m = pieces.get(i);
            boolean shines = (int) (i / step) != (int) ((i - 1) / step) || i == 0;
            all.add(new Event(at, Event.Kind.THERE, Reader.method(m.group(4)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)), shines ? 1 : 0, from + "Compiler.codelist] " + m.group()));
        }
        return all;
    }

    /** What happened while we looked around. The classes and the machine code of it that we saw already are left out. */
    static List<Event> meanwhile(List<Event> there, List<Event> wrote) {
        long at = there.getFirst().at();
        Set<String> classes = new HashSet<>();
        Set<Integer> code = new HashSet<>();
        for (var e : there) {
            if (e.kind() == Event.Kind.CLASS) {
                classes.add(e.name());
            } else if (e.kind() == Event.Kind.THERE) {
                code.add(e.id());
            }
        }
        return wrote.stream().filter(e -> switch (e.kind()) {
            case CLASS -> !classes.contains(e.name());
            case COMPILING, INSTALLED -> !code.contains(e.id());
            case PAUSE, COLLECTED -> e.at() > at;
            default -> true;
        }).map(e -> e.at() >= at ? e : new Event(at, e.kind(), e.name(), e.level(), e.id(), e.size(), e.line())).toList();
    }

    /** The collector out of the line about the JVM, or "". */
    static String collector(String line) {
        var m = MACHINE.matcher(line);
        return !m.matches() ? "" : switch (m.group(1)) {
            case "g1" -> "G1";
            case "z" -> "ZGC";
            default -> m.group(1).substring(0, 1).toUpperCase(Locale.ROOT) + m.group(1).substring(1);
        };
    }

    boolean alive() {
        return ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false);
    }

    /** Ends the log. The program goes on without us. */
    synchronized void leave() {
        if (writes && alive()) {
            try {
                ask("VM.log", "output=\"" + log + "\"", "what=all=off");
            } catch (Yours.Broken e) {
                // it ended just now
            }
        }
        writes = false;
    }
}
