import java.util.Arrays;
import java.util.stream.IntStream;
import uk.ac.manchester.tornado.api.GridScheduler;
import uk.ac.manchester.tornado.api.KernelContext;
import uk.ac.manchester.tornado.api.TaskGraph;
import uk.ac.manchester.tornado.api.TornadoExecutionPlan;
import uk.ac.manchester.tornado.api.TornadoProfilerResult;
import uk.ac.manchester.tornado.api.WorkerGrid1D;
import uk.ac.manchester.tornado.api.enums.DataTransferMode;
import uk.ac.manchester.tornado.api.enums.ProfilerMode;
import uk.ac.manchester.tornado.api.math.TornadoMath;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;

/** The same method on all cores and on the GPU: a billion calls of it, for four million numbers. */
final class Far {

    static final int NUMBERS = 1 << 22;
    static final int TIMES = 256;

    static float all(float x) {
        float sum = 0f;
        for (int k = 0; k < TIMES; k++) {
            sum += mine(x + k);
        }
        return sum;
    }

    static void kernel(KernelContext gpu, FloatArray in, FloatArray out, int count) {
        int id = gpu.globalIdx;
        if (id < count) {
            out.set(id, all(in.get(id)));
        }
    }

    static void part(FloatArray in, FloatArray out, int from, int to) {
        for (int i = from; i < to; i++) {
            out.set(i, all(in.get(i)));
        }
    }

    static void near(KernelContext gpu, FloatArray in, FloatArray out, int count) {
        int id = gpu.globalIdx;
        if (id < count) {
            out.set(id, mine(in.get(id)));
        }
    }

    /** Runs the method once on the GPU, for a few numbers, so that TornadoVM writes its program. */
    static void write() {
        FloatArray in = new FloatArray(64);
        FloatArray out = new FloatArray(64);
        for (int i = 0; i < 64; i++) {
            in.set(i, i);
        }
        WorkerGrid1D grid = new WorkerGrid1D(64);
        grid.setLocalWork(64, 1, 1);
        TaskGraph graph = new TaskGraph("near").transferToDevice(DataTransferMode.EVERY_EXECUTION, in)
                .task("mine", Far::near, new KernelContext(), in, out, 64).transferToHost(DataTransferMode.EVERY_EXECUTION, out);
        try (TornadoExecutionPlan plan = new TornadoExecutionPlan(graph.snapshot())) {
            plan.withGridScheduler(new GridScheduler("near.mine", grid)).execute();
            Life.say("wrote");
        } catch (Throwable t) {
            Life.say("wrote-nothing " + reason(t));
        }
    }

    private static String reason(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return String.valueOf(t.getMessage()).lines().findFirst().orElse(t.getClass().getSimpleName());
    }

    static void run(Ears ears) throws InterruptedException {
        ears.rest();
        try {
            measure();
        } catch (Throwable t) {
            Life.say("gpu-failed " + reason(t));
        }
        Life.say("rested");
    }

    private static void measure() throws Exception {
        Life.say("gpu");
        FloatArray in = new FloatArray(NUMBERS);
        FloatArray out = new FloatArray(NUMBERS);
        FloatArray same = new FloatArray(NUMBERS);
        for (int i = 0; i < NUMBERS; i++) {
            in.set(i, (i & 63) + (i >>> 6) * 1e-4f);
        }
        WorkerGrid1D grid = new WorkerGrid1D(NUMBERS);
        grid.setLocalWork(64, 1, 1);
        KernelContext context = new KernelContext();
        TaskGraph graph = new TaskGraph("far").transferToDevice(DataTransferMode.EVERY_EXECUTION, in)
                .task("mine", Far::kernel, context, in, out, NUMBERS).transferToHost(DataTransferMode.EVERY_EXECUTION, out);
        double[] gpu = new double[9];
        double first = 0;
        try (TornadoExecutionPlan plan = new TornadoExecutionPlan(graph.snapshot())) {
            plan.withGridScheduler(new GridScheduler("far.mine", grid)).withProfiler(ProfilerMode.SILENT);
            for (int i = -1; i < gpu.length; i++) {
                long begin = System.nanoTime();
                TornadoProfilerResult told = plan.execute().getProfilerResult();
                long end = System.nanoTime();
                if (i < 0) {
                    first = (end - begin) / 1e6;
                } else {
                    gpu[i] = (end - begin) / 1e6;
                }
                Life.say(begin, "gpu-run " + (end - begin) + " " + told.getTornadoCompilerTime() + " " + told.getDriverInstallTime() + " " + told.getDeviceWriteTime() + " "
                        + told.getDeviceKernelTime() + " " + told.getDeviceReadTime());
            }
        }
        Life.say("gpu-done");
        int cores = Runtime.getRuntime().availableProcessors();
        int parts = cores * 8;
        double[] cpu = new double[12];
        for (int i = 0; i < cpu.length; i++) {
            long begin = System.nanoTime();
            IntStream.range(0, parts).parallel().forEach(p -> part(in, same, (int) ((long) NUMBERS * p / parts), (int) ((long) NUMBERS * (p + 1) / parts)));
            cpu[i] = (System.nanoTime() - begin) / 1e6;
        }
        double worst = 0;
        for (int i = 0; i < NUMBERS; i++) {
            float a = out.get(i);
            float b = same.get(i);
            if (a != b && !(Float.isNaN(a) && Float.isNaN(b))) {
                double d = Math.abs((double) a - b) / Math.max(1e-6, Math.abs((double) b));
                worst = Double.isNaN(d) ? Double.POSITIVE_INFINITY : Math.max(worst, d);
            }
        }
        Life.say("measured " + cores + " " + middle(cpu, 6) + " " + first + " " + middle(gpu, 3) + " " + worst);
    }

    /** The middle one of the times, without the first few, in which both sides still get warm. */
    private static double middle(double[] times, int cold) {
        double[] warm = Arrays.copyOfRange(times, cold, times.length);
        Arrays.sort(warm);
        return warm[warm.length / 2];
    }

    static float sqrt(float x) { return TornadoMath.sqrt(x); }
    static float sin(float x) { return TornadoMath.sin(x); }
    static float cos(float x) { return TornadoMath.cos(x); }
    static float exp(float x) { return TornadoMath.exp(x); }
    static float abs(float x) { return TornadoMath.abs(x); }
    static float min(float x, float y) { return TornadoMath.min(x, y); }
    static float max(float x, float y) { return TornadoMath.max(x, y); }

    // here comes the method that somebody typed
