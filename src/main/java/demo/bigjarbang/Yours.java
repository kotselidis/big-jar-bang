package demo.bigjarbang;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import uk.ac.manchester.tornado.api.TaskGraph;

/** The method that somebody typed: checked, and compiled to a class file for the JVM that will be watched. */
final class Yours {

    static final String FIRST = """
            float mine(float x) {
                if (x > 100) return sqrt(x);
                return x * x * 0.5 + 0.3 * x;
            }
            """;

    /** What is wrong with the text, in words for the page. */
    static final class Broken extends Exception {
        Broken(String message) {
            super(message);
        }
    }

    private static final String BEFORE = """
            class Maths {
                static float sqrt(float x) { return (float) Math.sqrt(x); }
                static float sin(float x) { return (float) Math.sin(x); }
                static float cos(float x) { return (float) Math.cos(x); }
                static float exp(float x) { return (float) Math.exp(x); }
                static float abs(float x) { return Math.abs(x); }
                static float min(float x, float y) { return Math.min(x, y); }
                static float max(float x, float y) { return Math.max(x, y); }
            }
            class Yours extends Maths implements Work {
            """;
    private static final Pattern PIECES = Pattern.compile("(?<gap>\\s+|//[^\\n]*|/\\*[\\s\\S]*?\\*/)|(?<number>(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?[fF]?)|(?<word>[A-Za-z_]\\w*)|(?<sign>[-+*/%=<>!&|?:;,(){}^])");
    /** This is no place for more than arithmetic, and the GPU has to run it too. */
    private static final Set<String> NOT_HERE = Set.of("for", "while", "do", "new", "class", "interface", "enum", "record", "import", "package", "static", "try",
            "throw", "throws", "synchronized", "native", "assert", "this", "super", "switch");
    private static final Pattern METHOD = Pattern.compile("\\bfloat\\s+mine\\s*\\(\\s*float\\s+\\w+\\s*\\)");
    private static final Pattern OWN = Pattern.compile("\\bfloat(?=\\s+\\w+\\s*\\()");
    private static final Pattern MINE = Pattern.compile("\\bmine\\b");

    private Yours() {
    }

    /** Only arithmetic gets through: no dots except in numbers, so no other class can be reached. @return the text, with an f after 0.5 */
    static String check(String text) throws Broken {
        if (text.length() > 2000) {
            throw new Broken("That is too long for one small method");
        }
        var out = new StringBuilder();
        var bare = new StringBuilder(); // without comments
        var piece = PIECES.matcher(text);
        int at = 0;
        while (at < text.length()) {
            if (!piece.region(at, text.length()).lookingAt()) {
                throw new Broken("Line " + line(text, at) + ": only arithmetic works here, without '" + text.charAt(at) + "'");
            }
            String s = piece.group();
            if (s.contains("\\")) {
                throw new Broken("Line " + line(text, at) + ": only arithmetic works here, without '\\'");
            }
            if (piece.group("word") != null && NOT_HERE.contains(s)) {
                throw new Broken("Line " + line(text, at) + ": '" + s + "' does not work here, only arithmetic");
            }
            out.append(s);
            bare.append(piece.group("gap") != null ? " " : s);
            if (piece.group("number") != null && s.matches(".*[.eE].*") && !s.toLowerCase(Locale.ROOT).endsWith("f")) {
                out.append('f');
            }
            at = piece.end();
        }
        if (!METHOD.matcher(bare).find()) {
            throw new Broken("The method has to begin with: float mine(float x)");
        }
        if (MINE.matcher(bare).results().count() > 1) {
            throw new Broken("The method cannot call itself: the GPU could not run it");
        }
        return out.toString();
    }

    /** Lines before the ones that somebody typed. */
    static int before() {
        return (int) BEFORE.lines().count();
    }

    /** Writes the classes of the living program into a folder. */
    static void compile(String text, Path to) throws Broken, IOException {
        String checked = check(text);
        String java = METHOD.matcher(checked).replaceFirst(m -> "public " + m.group());
        String far = OWN.matcher(checked).replaceAll("static float"); // a kernel has no object
        var javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null) {
            throw new Broken("This Java has no compiler. Start the demo with a JDK");
        }
        var problems = new DiagnosticCollector<JavaFileObject>();
        boolean fine = javac.getTask(null, null, problems, List.of("-d", to.toString(), "-proc:none", "-g", "-parameters", "-XDstringConcat=inline", "-classpath", tornado()), null,
                List.of(source("Yours", BEFORE + java + "\n}\n"), source("Life", read("Life")), source("Star", read("Star")), source("Cores", read("Cores")), source("Far", read("Far") + far + "\n}\n"))).call();
        if (!fine) {
            var error = problems.getDiagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR).findFirst().orElseThrow();
            long line = Math.clamp(error.getLineNumber() - BEFORE.lines().count(), 1, Math.max(1, text.stripTrailing().lines().count()));
            throw new Broken("Line " + line + ": " + error.getMessage(Locale.ENGLISH).lines().findFirst().orElse("does not compile"));
        }
    }

    /** Writes the program that only looks into a jar. */
    static void compileUnfold(Path to) throws Broken {
        compileOwn("Unfold", to);
    }

    /** Writes the small web service that starts twice. */
    static void compileDawn(Path to) throws Broken {
        compileOwn("Dawn", to);
    }

    private static void compileOwn(String name, Path to) throws Broken {
        try {
            if (!ToolProvider.getSystemJavaCompiler().getTask(null, null, null, List.of("-d", to.toString(), "-proc:none"), null, List.of(source(name, read(name)))).call()) {
                throw new Broken(name + " does not compile");
            }
        } catch (IOException | NullPointerException e) {
            throw new Broken("This Java has no compiler. Start the demo with a JDK");
        }
    }

    private static String read(String name) throws IOException {
        try (var in = Yours.class.getResourceAsStream("/living/" + name + ".java")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The jars of TornadoVM, as a class path for the watched JVM. */
    static String tornado() throws IOException {
        Path api;
        try {
            api = Path.of(TaskGraph.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (Exception e) {
            throw new IOException("TornadoVM's classes are not in files: " + e.getMessage(), e);
        }
        List<String> jars;
        try (var near = Files.list(api.getParent())) { // Quarkus puts all jars into one folder
            jars = near.map(Path::toString).filter(Yours::needed).toList();
        }
        if (jars.stream().noneMatch(j -> j.contains("tornado-runtime"))) { // and everybody else tells where they are
            jars = Stream.of("java.class.path", "surefire.test.class.path").map(p -> System.getProperty(p, "")).flatMap(p -> Stream.of(p.split(File.pathSeparator)))
                    .filter(Yours::needed).distinct().toList();
        }
        return String.join(File.pathSeparator, jars);
    }

    private static boolean needed(String jar) {
        String name = jar.substring(jar.lastIndexOf(File.separatorChar) + 1);
        return name.endsWith(".jar") && (name.contains("tornado-") || name.contains("tc-") || name.contains("jackson-") && !name.contains("quarkus"));
    }

    private static JavaFileObject source(String name, String text) {
        return new SimpleJavaFileObject(URI.create("mem:///" + name + ".java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignore) {
                return text;
            }
        };
    }

    private static int line(String text, int at) {
        return 1 + (int) text.substring(0, at).chars().filter(c -> c == '\n').count();
    }
}
