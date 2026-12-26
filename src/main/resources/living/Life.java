import java.nio.IntBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.concurrent.CountDownLatch;

/** The program that lives in the watched JVM: it calls your method, again and again, and does what the page asks for. */
public final class Life {

    static final int THREADS = 1_000_000;

    static volatile float result;
    static volatile Object garbage;

    static float loop(Work work, float from) {
        float sum = 0;
        for (int i = 0; i < 4000; i++) {
            sum += work.mine(from + (i & 63));
        }
        return sum;
    }

    public static void main(String[] args) throws Exception {
        Work work = new Yours();
        for (int i = 0; i < 20000; i++) {
            result = loop(work, 0);
        }
        new Mark(); // the log says when this class was loaded, so both clocks can be compared
        say("mark");
        Ears ears = new Ears();
        ears.setDaemon(true);
        ears.start();
        boolean deep = false;
        while (true) {
            for (int i = 0; i < 100; i++) {
                result = loop(work, 0);
            }
            int wish = ears.wish;
            ears.wish = 0;
            switch (wish) {
                case 's' -> {
                    say("surprise");
                    for (int i = 0; i < 20000; i++) {
                        result = loop(work, 1000);
                    }
                }
                case 'g' -> garbage();
                case 't' -> threads();
                case '1' -> Cores.run(ears, work, false);
                case 'm' -> Cores.run(ears, work, true);
                case 'c' -> Far.run(ears);
                case 'f' -> squeeze();
                case 'w' -> Far.write();
                case 'o', 'q' -> {
                    Deep.open(wish == 'o' ? 3 : 0);
                    deep = true;
                }
                default -> { }
            }
            for (Integer touch; (touch = ears.touches.poll()) != null;) {
                Deep.touch(touch);
            }
            if (deep) {
                Deep.look();
            }
            Thread.sleep(20);
        }
    }

    /** Makes garbage until the collector has to come. */
    static void squeeze() {
        var one = new java.lang.ref.WeakReference<>(new Object()); // it is garbage too, and gone when he was here
        long end = System.nanoTime() + 2_000_000_000L;
        while (one.get() != null && System.nanoTime() < end) {
            for (int i = 0; i < 100; i++) {
                garbage = new byte[1 << 16];
            }
        }
        say("squeezed");
    }

    /** Many arrays that nobody needs, and a few that somebody still holds. */
    static void garbage() throws InterruptedException {
        say("garbage");
        ArrayDeque<byte[]> kept = new ArrayDeque<>();
        long end = System.nanoTime() + 1_500_000_000L;
        long made = 0;
        while (System.nanoTime() < end) {
            for (int i = 0; i < 1000; i++) {
                byte[] some = new byte[4096];
                garbage = some;
                if ((made++ & 31) == 0) {
                    kept.add(some);
                    if (kept.size() > 15000) {
                        kept.poll();
                    }
                }
            }
            Thread.sleep(1);
        }
        say("garbage-done " + made * 4112);
    }

    /** Every thread writes down when it began and when it ended. The other JVM reads the same file. */
    static void threads() throws Exception {
        IntBuffer times;
        try (FileChannel file = FileChannel.open(Path.of("threads.bin"), StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            times = file.map(FileChannel.MapMode.READ_WRITE, 0, 8L * THREADS).order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();
        }
        times.put(new int[2 * THREADS]).clear();
        long begin = System.nanoTime();
        say(begin, "threads");
        CountDownLatch all = new CountDownLatch(THREADS);
        for (int i = 0; i < THREADS; i++) {
            int me = i;
            Thread.ofVirtual().start(() -> {
                times.put(me, 1 + (int) ((System.nanoTime() - begin) / 1000));
                try {
                    Thread.sleep(2500);
                } catch (InterruptedException e) {
                    // it ends earlier
                }
                times.put(THREADS + me, 1 + (int) ((System.nanoTime() - begin) / 1000));
                all.countDown();
            });
        }
        say("threads-started");
        all.await();
        say("threads-done");
    }

    static void say(String what) {
        say(System.nanoTime(), what);
    }

    static synchronized void say(long at, String what) {
        System.out.println("@ " + at + " " + what);
        System.out.flush();
    }
}

interface Work {
    float mine(float x);
}

final class Mark {
}

/** Listens to the page. It ends the program together with the JVM that watches it. */
final class Ears extends Thread {

    volatile int wish;
    volatile boolean calm;
    final java.util.concurrent.ConcurrentLinkedQueue<Integer> touches = new java.util.concurrent.ConcurrentLinkedQueue<>(); // of the object that somebody looks into

    /** Waits until the page draws nothing, so that it does not disturb what is measured. */
    void rest() throws InterruptedException {
        calm = false;
        Life.say("rest");
        for (int i = 0; i < 300 && !calm; i++) {
            Thread.sleep(5);
        }
    }

    @Override
    public void run() {
        try {
            int c;
            while ((c = System.in.read()) >= 0) {
                if (c == 'k') {
                    calm = true;
                } else if (c >= 'A' && c <= 'Z' || c >= 128) {
                    touches.add(c);
                } else if (c > ' ') {
                    wish = c;
                }
            }
        } catch (java.io.IOException e) {
            // the same
        }
        Runtime.getRuntime().halt(0);
    }
}
