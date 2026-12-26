package demo.bigjarbang;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import uk.ac.manchester.tornado.api.runtime.TornadoRuntimeProvider;

/** How busy this computer is: all of its programs together, as the system tells it. */
final class Machine {

    /** @param cpu percent of all cores @param gpu percent, or -1 if the system does not tell */
    record Load(String cpuName, int cores, int cpu, String gpuName, int gpu) {
    }

    private static final Pattern MAC = Pattern.compile("\"Device Utilization %\"=(\\d+)");
    private static final Pattern NUMBER = Pattern.compile("(\\d+)");
    private static final boolean IS_MAC = System.getProperty("os.name").startsWith("Mac");

    private volatile Load load = new Load("CPU", Runtime.getRuntime().availableProcessors(), 0, "GPU", -1);

    /** Asks once a second, on a thread of its own. */
    void watch() {
        Thread.ofPlatform().daemon().name("load").start(() -> {
            String cpu = cpuName();
            String gpu = "GPU";
            try {
                gpu = TornadoRuntimeProvider.getTornadoRuntime().getDefaultDevice().getPhysicalDevice().getDeviceName();
            } catch (RuntimeException | LinkageError e) {
                // it stays without a name
            }
            var system = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
            boolean tells = true;
            while (true) {
                int busy = -1;
                if (tells) {
                    busy = IS_MAC ? ask(MAC, "/usr/sbin/ioreg", "-r", "-d", "1", "-w", "0", "-c", "IOAccelerator") : ask(NUMBER, "nvidia-smi", "--query-gpu=utilization.gpu", "--format=csv,noheader,nounits");
                    tells = busy >= 0;
                }
                load = new Load(cpu, Runtime.getRuntime().availableProcessors(), (int) Math.round(100 * Math.max(0, system.getCpuLoad())), gpu, busy);
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
    }

    Load load() {
        return load;
    }

    private static String say(String... command) {
        try {
            var process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String said = new String(process.getInputStream().readAllBytes());
            return process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0 ? said : "";
        } catch (java.io.IOException | InterruptedException e) {
            return "";
        }
    }

    private static int ask(Pattern number, String... command) {
        var found = number.matcher(say(command));
        return found.find() ? Integer.parseInt(found.group(1)) : -1;
    }

    private static String cpuName() {
        try {
            String name = IS_MAC ? say("/usr/sbin/sysctl", "-n", "machdep.cpu.brand_string")
                    : Files.readAllLines(Path.of("/proc/cpuinfo")).stream().filter(l -> l.startsWith("model name")).findFirst().map(l -> l.substring(l.indexOf(':') + 1)).orElse("");
            return name.isBlank() ? "CPU" : name.strip();
        } catch (java.io.IOException e) {
            return "CPU";
        }
    }
}
