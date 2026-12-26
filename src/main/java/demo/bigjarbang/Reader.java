package demo.bigjarbang;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.regex.Pattern;

/** Understands the log of the watched JVM. It does not make anything up: a line that it does not know is no event. */
final class Reader {

    /** What the JVM is asked to write. */
    static final String LOG = "startuptime,class+load,jit+compilation=debug,jit+thread=debug,nmethod+install,deoptimization=debug,gc,gc+region=trace,gc+init,gc+heap+coops=debug,safepoint";

    private static final Pattern LINE = Pattern.compile("\\[(\\d+)ns]\\[([^\\]]+)] ?(.*)");
    private static final Pattern GENESIS = Pattern.compile("Genesis, ([\\d.]+) secs");
    private static final Pattern CLASS = Pattern.compile("(\\S+) source: .*");
    private static final Pattern COMPILATION = Pattern.compile("\\s*(\\d+)\\s([%sbn! ]*)([0-4])\\s+(\\S+::\\S+)(?: @ -?\\d+)?\\s+\\((\\d+) bytes\\)\\s*(.*)");
    private static final Pattern INSTALL = Pattern.compile("Installing (osr )?method \\((\\d)\\) ([^(\\s]+)\\(.*");
    private static final Pattern DEOPTIMIZATION = Pattern.compile("cid=\\s*(\\d+).*?level=(\\d) ([^(\\s]+)\\(.*");

    private static final Pattern PART = Pattern.compile("(StubRoutines generation initial stubs|Interpreter generation|Start VMThread), .*");
    private static final Pattern COMPILER = Pattern.compile("Added initial compiler thread (C[12]) .*");
    private static final Pattern REGION = Pattern.compile("(?:GC\\(\\d+\\) )?G1HR +(\\d+) ([A-Z-]+)\\((\\w+)\\).*");
    private static final Pattern PAUSE = Pattern.compile("Safepoint \"(\\w+)\", .*Total: (\\d+) ns.*");
    private static final Pattern COLLECTED = Pattern.compile("GC\\(\\d+\\) Pause (.*) (\\d+M->\\d+M)\\(\\d+M\\) ([\\d.]+)ms");

    private final Map<String, Queue<Integer>> underway = new HashMap<>(); // the line about ready code does not tell its number

    /** @return null for a line that says nothing we show */
    Event read(String text) {
        var line = LINE.matcher(text);
        if (!line.matches()) {
            return null;
        }
        long at = Long.parseLong(line.group(1));
        String said = line.group(3);
        return switch (line.group(2).strip()) {
            case "startuptime" -> {
                var m = GENESIS.matcher(said);
                if (m.matches()) {
                    yield new Event(at, Event.Kind.GENESIS, "Genesis", 0, 0, (long) (Double.parseDouble(m.group(1)) * 1e9), text);
                }
                m = PART.matcher(said);
                yield !m.matches() ? null : part(at, switch (m.group(1).charAt(2)) {
                    case 'u' -> Sky.CODE; // the first machine code in the code cache
                    case 't' -> Sky.INTERPRETER;
                    default -> Sky.THREADS;
                }, text);
            }
            case "jit,thread" -> {
                var m = COMPILER.matcher(said);
                yield m.matches() ? part(at, m.group(1), text) : null;
            }
            case "gc" -> {
                var m = COLLECTED.matcher(said);
                yield said.startsWith("Using ") ? part(at, Sky.HEAP, text)
                        : m.matches() ? new Event(at, Event.Kind.COLLECTED, m.group(2), 0, 0, (long) (Double.parseDouble(m.group(3)) * 1e6), text) : null;
            }
            case "gc,heap,coops" -> said.startsWith("Heap address: ") ? new Event(at, Event.Kind.SETTING, said, 0, 0, 0, text) : null;
            case "gc,init" -> said.contains(": ") ? new Event(at, Event.Kind.SETTING, said, 0, 0, 0, text) : null;
            case "gc,region" -> {
                var m = REGION.matcher(said);
                if (!m.matches()) {
                    yield null;
                }
                String to = switch (m.group(2)) {
                    case "COMMIT", "EVAC-RECLAIM", "RECLAIM", "CLEANUP", "HUM-RECLAIM", "EAGER-RECLAIM", "FULL-RECLAIM" -> "FREE";
                    case "UNCOMMIT" -> "";
                    case "ALLOC" -> m.group(3);
                    default -> m.group(2).contains("RECLAIM") ? "FREE" : null;
                };
                yield to == null ? null : new Event(at, Event.Kind.REGION, to, 0, Integer.parseInt(m.group(1)), 0, text);
            }
            case "safepoint" -> {
                var m = PAUSE.matcher(said);
                yield m.matches() ? new Event(at, Event.Kind.PAUSE, m.group(1), 0, 0, Long.parseLong(m.group(2)), text) : null;
            }
            case "class,load" -> {
                var m = CLASS.matcher(said);
                yield m.matches() ? new Event(at, Event.Kind.CLASS, m.group(1), 0, 0, 0, text) : null;
            }
            case "jit,compilation" -> {
                var m = COMPILATION.matcher(said);
                if (!m.matches()) {
                    yield null;
                }
                int id = Integer.parseInt(m.group(1));
                int level = Integer.parseInt(m.group(3));
                String after = m.group(6);
                if (after.isEmpty() && level > 0) {
                    underway.computeIfAbsent(key(m.group(4), level, m.group(2).contains("%")), k -> new ArrayDeque<>()).add(id);
                }
                var kind = after.isEmpty() ? Event.Kind.COMPILING : after.startsWith("made not entrant") ? Event.Kind.GONE : null;
                yield kind == null || level == 0 ? null : new Event(at, kind, m.group(4), level, id, Long.parseLong(m.group(5)), text);
            }
            case "nmethod,install" -> {
                var m = INSTALL.matcher(said);
                if (!m.matches()) {
                    yield null;
                }
                int level = Integer.parseInt(m.group(2));
                String name = method(m.group(3));
                var ids = underway.get(key(name, level, m.group(1) != null));
                Integer id = ids == null ? null : ids.poll();
                yield id == null ? null : new Event(at, Event.Kind.INSTALLED, name, level, id, 0, text);
            }
            case "deoptimization" -> {
                var m = DEOPTIMIZATION.matcher(said);
                yield m.matches() ? new Event(at, Event.Kind.DEOPTIMIZED, method(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)), 0, text) : null;
            }
            default -> null;
        };
    }

    private static Event part(long at, String name, String text) {
        return new Event(at, Event.Kind.PART, name, 0, 0, 0, text);
    }

    private static String key(String name, int level, boolean osr) {
        return name + " " + level + " " + osr;
    }

    /** a.B.c, as one part of the JVM writes it, to a.B::c, as the other one does. */
    static String method(String name) {
        int dot = name.lastIndexOf('.');
        return name.substring(0, dot) + "::" + name.substring(dot + 1);
    }
}
