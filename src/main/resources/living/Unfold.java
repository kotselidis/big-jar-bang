import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;
import java.util.jar.JarFile;

/** Loads every class of a jar and runs none of its code. */
public final class Unfold {

    public static void main(String[] args) throws Exception {
        File file = new File(args[0]);
        List<String> names;
        try (JarFile jar = new JarFile(file)) {
            names = jar.stream().map(e -> e.getName()).filter(n -> n.endsWith(".class") && !n.startsWith("META-INF/") && !n.endsWith("-info.class"))
                    .map(n -> n.substring(0, n.length() - 6).replace('/', '.')).toList();
        }
        int missing = 0;
        try (URLClassLoader loader = new URLClassLoader(new URL[] {file.toURI().toURL()})) {
            for (String name : names) {
                try {
                    Class.forName(name, false, loader); // false: its static code does not run
                } catch (ClassNotFoundException | LinkageError | SecurityException e) {
                    missing++; // it needs something that is not in this jar
                }
            }
            System.out.println("Looked at " + names.size() + " classes. " + (missing == 0 ? "All of them could be loaded." : missing + " need something that is not in this jar."));
            System.out.flush();
            Thread.sleep(Long.MAX_VALUE);
        }
    }
}
