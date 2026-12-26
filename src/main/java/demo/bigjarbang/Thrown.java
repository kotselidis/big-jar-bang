package demo.bigjarbang;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

/** A jar that somebody threw onto the page. @param main its main class, or "" for a library @param classes in it, without those of jars inside, and without second versions for other Java releases */
public record Thrown(String name, String main, int classes, long bytes) {

    /** What the watched JVM calls it, so that its log tells which classes come from there. */
    static final String FILE = "thrown.jar";
    private static final Pattern WORD = Pattern.compile("\"([^\"]*)\"|(\\S+)");

    static Thrown look(String name, Path file) throws Yours.Broken {
        try (var jar = new JarFile(file.toFile())) {
            var manifest = jar.getManifest();
            String main = manifest == null ? null : manifest.getMainAttributes().getValue(Attributes.Name.MAIN_CLASS);
            int classes = (int) jar.stream().map(e -> e.getName()).filter(n -> n.endsWith(".class") && !n.endsWith("-info.class") && !n.startsWith("META-INF/")).count();
            boolean nested = jar.stream().anyMatch(e -> e.getName().endsWith(".jar"));
            if (classes == 0 && !nested) {
                throw new Yours.Broken("There are no classes in " + name);
            }
            return new Thrown(name, main == null ? "" : main.strip(), classes, Files.size(file));
        } catch (IOException e) {
            throw new Yours.Broken(name + " is not a jar that Java can open");
        }
    }

    /** Words between spaces, or between quotes. */
    static List<String> words(String text) {
        var words = new ArrayList<String>();
        var m = WORD.matcher(text == null ? "" : text);
        while (m.find()) {
            words.add(m.group(1) != null ? m.group(1) : m.group(2));
        }
        return words;
    }
}
