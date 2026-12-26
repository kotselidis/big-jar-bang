import java.util.concurrent.atomic.AtomicInteger;

/** The same method on the CPU: a billion calls of it, first on one thread, and then on one thread for every core. */
final class Cores {

    static final int NUMBERS = 1 << 22;
    static final int TIMES = 256;
    static final int PARTS = 96;

    /** One run. Every thread writes down when it began and ended each of its parts. */
    static final class Run {
        final long[] begin = new long[PARTS];
        final long[] end = new long[PARTS];
        final int[] who = new int[PARTS];
        long from;
        long to;
    }

    static void part(Work work, float[] in, float[] out, int from, int to) {
        for (int i = from; i < to; i++) {
            float sum = 0;
            for (int k = 0; k < TIMES; k++) {
                sum += work.mine(in[i] + k * 0.001f);
            }
            out[i] = sum;
        }
    }

    static void worker(Work work, float[] in, float[] out, AtomicInteger next, int me, Run run) {
        for (int p; (p = next.getAndIncrement()) < PARTS;) {
            run.begin[p] = System.nanoTime();
            part(work, in, out, (int) ((long) NUMBERS * p / PARTS), (int) ((long) NUMBERS * (p + 1) / PARTS));
            run.end[p] = System.nanoTime();
            run.who[p] = me;
        }
    }

    static Run go(Work work, float[] in, float[] out, int threads) throws InterruptedException {
        Run run = new Run();
        AtomicInteger next = new AtomicInteger();
        run.from = System.nanoTime();
        if (threads == 1) {
            worker(work, in, out, next, 0, run);
        } else {
            Thread[] all = new Thread[threads];
            for (int t = 0; t < threads; t++) {
                int me = t;
                all[t] = new Thread(() -> worker(work, in, out, next, me, run));
                all[t].start();
            }
            for (Thread t : all) {
                t.join();
            }
        }
        run.to = System.nanoTime();
        return run;
    }

    /** Runs it a few times to get warm, and tells about the last time. */
    static void show(String name, Work work, float[] in, float[] out, int threads, int warm) throws InterruptedException {
        Run run = go(work, in, out, threads);
        for (int i = 0; i < warm && (i < 1 || run.to - run.from < 2_000_000_000L); i++) {
            run = go(work, in, out, threads);
        }
        Life.garbage = out;
        Life.say(run.from, name + " " + (run.to - run.from) + " " + threads);
        for (int p = 0; p < PARTS; p++) {
            Life.say(run.begin[p], name + "-part " + run.who[p] + " " + (run.end[p] - run.begin[p]));
        }
    }

    static void run(Ears ears, Work work, boolean many) throws InterruptedException {
        ears.rest();
        float[] in = new float[NUMBERS];
        float[] out = new float[NUMBERS];
        for (int i = 0; i < NUMBERS; i++) {
            in[i] = i & 63; // no surprising numbers
        }
        show("one", work, in, out, 1, 3);
        if (many) {
            Thread.sleep(400);
            show("all", work, in, out, Runtime.getRuntime().availableProcessors(), 9);
        }
        Life.say("cores-done");
        Life.say("rested");
    }
}
