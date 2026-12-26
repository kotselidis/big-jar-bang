package demo.bigjarbang;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import java.io.IOException;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import uk.ac.manchester.tornado.api.GridScheduler;
import uk.ac.manchester.tornado.api.KernelContext;
import uk.ac.manchester.tornado.api.TaskGraph;
import uk.ac.manchester.tornado.api.TornadoExecutionPlan;
import uk.ac.manchester.tornado.api.WorkerGrid1D;
import uk.ac.manchester.tornado.api.enums.DataTransferMode;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;
import uk.ac.manchester.tornado.api.types.arrays.IntArray;

/** Draws the life of the watched JVM. One thread owns the sky and the GPU. */
@ApplicationScoped
public class Universe {

    static final int WIDTH = 1600;
    static final int HEIGHT = 900;
    private static final int TEAM = 64;
    private static final double NEAR = 1.3; // from the eye to a part of the heap that one falls into
    private static final List<String> FAMOUS = List.of("java.lang.Object", "java.lang.String", "java.lang.Class", "java.util.HashMap");
    private static final Logger LOG = Logger.getLogger("BigJarBang");

    /** Where somebody looks from. @param zoom times the distance that the story wants @param side how far the middle is to the right */
    record Look(float yaw, float pitch, float zoom, float side) {
    }

    /** A name next to a star. Places are parts of the picture, 0 to 1. */
    public record Label(double x, double y, String text, String about, String kind) {
    }

    /** What the page writes over the picture. @param at nanoseconds since the watched JVM started @param free whether a moment can be asked for @param tour the story that is told, or 0 @param voice the sound of what the narrator says now, or "" @param narrator how fast she is, or "" @param setup what the watched JVM runs with @param visit the name of somebody's program, or "" @param inside the object that somebody looks into, or null @param shapes the method that somebody looks into, or null @param twins whether two JVMs start side by side */
    public record Scene(boolean running, double at, String pace, boolean live, boolean free, boolean paused, String caption, String newest, int classes, List<Label> labels, Story.Result result, int tour, String voice, Machine.Load load, String narrator, List<String> output, List<String[]> setup, String visit, Fall.Inside inside, Dive.Shapes shapes, boolean twins) {
    }

    /** @param lines what the JVM wrote about it, word for word */
    public record Found(String name, String what, double at, List<String> lines) {
    }

    record Picture(Scene scene, byte[] pixels) {
    }

    @Inject
    Narrator narrator;
    @Inject
    Music music;
    @ConfigProperty(name = "quarkus.http.port")
    int port;

    private final ExecutorService gpu = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("gpu").factory());
    private final FloatArray view = new FloatArray(Eye.VIEW);
    private final FloatArray sprites = new FloatArray(Sky.SPRITE * Sky.MOST);
    private final FloatArray strokes = new FloatArray(Sky.STROKE * Sky.MOST);
    private final FloatArray heap = new FloatArray(Sky.REGION * Sky.REGIONS);
    private final IntArray times = new IntArray(2 * Eye.COMETS);
    private final IntArray light = new IntArray(Eye.COLORS * WIDTH * HEIGHT);
    private final FloatArray small = new FloatArray(Eye.COLORS * WIDTH / Eye.SMALL * HEIGHT / Eye.SMALL);
    private final FloatArray blurred = new FloatArray(small.getSize());
    private final IntArray picture = new IntArray(WIDTH * HEIGHT);
    private final Sky sky = new Sky();
    private final Machine machine = new Machine();
    private TornadoExecutionPlan plan;
    private TornadoExecutionPlan crowded; // the same, with the million comets
    private java.nio.file.Path jarFile;
    private Thrown jar;
    private Living living;
    private Twins twins; // two JVMs that start side by side, or null
    private final java.util.concurrent.atomic.AtomicBoolean racing = new java.util.concurrent.atomic.AtomicBoolean();
    private Story story;
    private double time;
    private Story.View camera = new Story.View(-0.3, 0, 0.1, 25.5);
    private double cold;
    private Story.View above; // from where the fall began, or null
    private double[] hole; // where the object is on the map, or null
    private Scene lastScene;
    private boolean rested;
    private Hands hands; // finds them, once somebody wants that
    private Grasp grasp = new Grasp();
    private List<Hands.Hand> shown = List.of();
    private double[] frame = {1, 1};
    private long watched; // when the last picture of the camera came
    private double handsLight;
    private boolean handsVoice;
    private boolean greeted;
    private boolean pinching;
    private double[] finger; // where one points, or holds something, as parts of the picture; or null
    private Sky.Star pulled; // out of the sky, or null
    private long last;
    private Sky.Star picked;
    private volatile String text = Yours.FIRST;
    private volatile boolean ready;
    private volatile String problem = "";

    void start(@Observes StartupEvent event) {
        gpu.submit(() -> {
            try {
                long begin = System.nanoTime();
                plan = prepare("sky", false);
                crowded = prepare("flock", true);
                crowded.execute();
                draw(new Look(0, 0, 1, 0), 0);
                ready = true;
                music.make(this::borrow);
                machine.watch();
                LOG.infof("Ready in %.1f s", (System.nanoTime() - begin) / 1e9);
                System.out.printf("%nOpen http://localhost:%d in your browser%n%n", port);
            } catch (Throwable t) {
                problem = String.valueOf(t.getMessage());
                LOG.error("The universe did not start", t);
            }
        });
    }

    /** Lets somebody else use the GPU, between two pictures. */
    private void borrow(Runnable work) {
        try {
            gpu.submit(work).get();
        } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    boolean ready() {
        return ready;
    }

    String problem() {
        return problem;
    }

    String text() {
        return text;
    }

    /** A new JVM for a new method. The old one ends. */
    void run(String text, int tour, boolean voice) throws Exception {
        var next = new Living(text);
        this.text = text;
        begin(next, () -> new Story(next, sky, narrator, tour, voice));
    }

    /** Goes into a program that already runs. */
    void visit(long pid, boolean voice) throws Exception {
        var next = new Living(pid, Visit.find(pid).name());
        begin(next, () -> new Story(next, sky, narrator, voice));
    }

    /** Lets go of it, or ends our own JVM. */
    void leave() throws Exception {
        gpu.submit(() -> {
            if (living != null) {
                living.close();
            }
            living = null;
            story = null;
            twins = null;
            picked = null;
            pulled = null;
            sky.clear();
        }).get();
    }

    private void begin(Living next, java.util.function.Supplier<Story> tells) throws Exception {
        gpu.submit(() -> {
            if (living != null) {
                living.close();
            }
            living = next;
            twins = null;
            story = tells.get();
            picked = null;
            pulled = null;
        }).get();
    }

    /** Keeps a jar until the next one comes. @return what is in it */
    Thrown keep(String name, byte[] bytes) throws Exception {
        var file = java.nio.file.Files.createTempFile("thrown", ".jar");
        file.toFile().deleteOnExit();
        java.nio.file.Files.write(file, bytes);
        try {
            var thrown = Thrown.look(name, file);
            synchronized (this) {
                if (jarFile != null) {
                    java.nio.file.Files.deleteIfExists(jarFile);
                }
                jarFile = file;
                jar = thrown;
            }
            return thrown;
        } catch (Yours.Broken e) {
            java.nio.file.Files.deleteIfExists(file);
            throw e;
        }
    }

    /** A new JVM for the jar. @param run false to look at its classes only */
    void open(boolean run, String arguments) throws Exception {
        Living next;
        Thrown what;
        synchronized (this) {
            if (jar == null || run && jar.main().isEmpty()) {
                throw new Yours.Broken(jar == null ? "There is no jar yet" : "This jar has no main class, so it cannot run");
            }
            what = jar;
            next = new Living(jarFile, run, arguments);
        }
        begin(next, () -> new Story(next, sky, narrator, what, run));
    }

    /** Two JVMs start side by side. @param news what takes a moment */
    void twins(boolean voice, java.util.function.Consumer<String> news) throws Exception {
        if (!racing.compareAndSet(false, true)) {
            return; // they are on their way
        }
        try {
            gpu.submit(() -> twins = null).get();
            leave();
            var next = Twins.start(narrator, voice, news);
            gpu.submit(() -> twins = next).get();
        } finally {
            racing.set(false);
        }
    }

    void again() {
        gpu.submit(() -> {
            if (twins != null) {
                twins.again();
            }
            if (story != null) {
                story.again();
                picked = null;
                pulled = null;
            }
        });
    }

    void skip() {
        gpu.submit(() -> {
            if (twins != null) {
                twins.skip();
            }
            if (story != null) {
                story.skip();
            }
        });
    }

    /** @param wish s for a surprising number, g for garbage, t for a million threads, m for all cores, c for the GPU @param voice false to read only */
    void ask(char wish, boolean voice) {
        gpu.submit(() -> {
            if (story != null) {
                story.tell(wish, voice);
            }
        });
    }

    /** @param what a letter that the watched program knows, or 128 and more for a bit of the object */
    void touch(char what, boolean voice) {
        gpu.submit(() -> {
            if (story != null) {
                story.touch(what, voice);
            }
        });
    }

    /** What the hands in one picture want. @param hands how many there are @param did what the fist did: "collected", "nothing", or "" @param pinch whether two fingers hold something @param found what they hold since this picture, or null */
    public record Held(int hands, double yaw, double pitch, double zoom, String did, boolean pinch, Found found) {
    }

    /** Gets ready for pictures of a camera. @param news what takes a moment */
    void hands(boolean voice, java.util.function.Consumer<String> news) throws Exception {
        var files = Hands.files(news);
        if (voice) {
            narrator.warm();
        }
        news.accept("TornadoVM compiles the networks for your GPU. The sky stands still for a few seconds.");
        gpu.submit(() -> {
            if (hands == null) {
                var next = new Hands(files[0], files[1]);
                next.warm();
                hands = next;
            }
            handsVoice = voice;
            greeted = false;
            grasp = new Grasp();
            return null;
        }).get();
    }

    /** Looks for hands in a picture of the camera. It is forgotten after that. */
    Held watch(byte[] rgb, int width, int height) throws Exception {
        return gpu.submit(() -> {
            long now = System.nanoTime();
            if (hands == null || rested) { // the watched JVM measures the GPU, which it must have for itself
                return new Held(0, 0, 0, 1, "", false, null);
            }
            shown = hands.find(rgb, width, height);
            frame = new double[] {width, height};
            var move = grasp.step(shown, width, Math.min(0.2, (now - watched) / 1e9));
            watched = now;
            if (!shown.isEmpty() && !greeted && story != null && story.free() && story.tour() == 0) {
                greeted = true;
                story.remark("hands.hello", handsVoice);
            }
            var found = hold(move);
            return new Held(shown.size(), move.yaw(), move.pitch(), move.zoom(), !move.fist() ? "" : story != null && story.squeeze(handsVoice) ? "collected" : "nothing", move.pinch(), found);
        }).get();
    }

    /** Takes the star between two fingers out of the sky, or turns a bit over. @return what it is, or null */
    private Found hold(Grasp.Move move) {
        finger = move.at() == null ? null : new double[] {move.at()[0] / frame[0], 0.5 + (move.at()[1] - frame[1] / 2) / frame[0] * WIDTH / HEIGHT};
        boolean begins = move.pinch() && !pinching;
        pinching = move.pinch();
        var fall = story == null ? null : story.fall();
        int bit = fall == null ? -1 : fall.point(finger);
        if (!begins || finger == null) {
            return null;
        }
        if (fall != null) {
            if (bit >= 0) {
                story.touch((char) (128 + bit), handsVoice);
            }
            return null;
        }
        var found = find(finger, 70);
        if (picked != null && picked != pulled) {
            if (pulled != null) {
                pulled.pull = null;
                pulled.grip = 0;
            }
            pulled = picked;
        }
        return found;
    }

    /** Lets the star follow the fingers, much closer to the eye than the others, and go home after that. */
    private void pull(double[] middle, double[] right, double[] up, double[] out, double far, double seconds, int[] n) {
        if (pulled == null) {
            return;
        }
        boolean held = pinching && finger != null && picked == pulled && seen();
        pulled.grip += ((held ? 1 : 0) - pulled.grip) * (1 - Math.exp(-(held ? 5 : 3) * seconds));
        if (held) {
            double near = 0.3 * far;
            double x = ((finger[0] - 0.5) * WIDTH + WIDTH / 2.0 - view.get(13)) / view.get(12) * near;
            double y = (0.5 - finger[1]) * HEIGHT / view.get(12) * near;
            pulled.pull = new double[3];
            for (int i = 0; i < 3; i++) {
                pulled.pull[i] = middle[i] + (far - near) * out[i] + x * right[i] + y * up[i];
            }
        } else if (pulled.grip < 0.01) {
            pulled.pull = null;
            pulled.grip = 0;
            pulled = null;
            return;
        }
        if (pulled.pull != null && n[1] < Sky.MOST && n[0] < Sky.MOST) { // a thread to where it belongs
            double[] home = pulled.target();
            double[] at = pulled.place(time);
            int glow = Sky.SPRITE * n[0]++;
            float[] light = {(float) at[0], (float) at[1], (float) at[2], (float) (0.0045 * far * (0.35 + 0.65 * (1 - pulled.grip))), 2.6f, 1.5f, 0.4f, 0.6f};
            for (int i = 0; i < light.length; i++) {
                sprites.set(glow + i, light[i] * (i > 3 && i < 7 ? (float) pulled.grip : 1));
            }
            int s = Sky.STROKE * n[1]++;
            for (int i = 0; i < 3; i++) {
                strokes.set(s + i, (float) home[i]);
                strokes.set(s + 3 + i, (float) at[i]);
                strokes.set(s + 6 + i, new float[] {1.1f, 0.65f, 0.15f}[i]);
            }
        }
    }

    private boolean seen() {
        return !shown.isEmpty() && System.nanoTime() - watched < 400_000_000L;
    }

    void noHands() {
        gpu.submit(() -> {
            shown = List.of();
            pinching = false;
            finger = null;
        });
    }

    /** @param level 1 for the Java, 2 for the bytecode, 3 for the GPU */
    void shape(int level) {
        gpu.submit(() -> {
            if (story != null) {
                story.shape(level);
            }
        });
    }

    void rise() {
        gpu.submit(() -> {
            if (story != null) {
                story.rise();
            }
        });
    }

    void close() {
        gpu.submit(() -> {
            if (twins != null) {
                twins.close();
            }
            if (story != null) {
                story.close();
            }
        });
    }

    /** The star at a place of the last picture, or null. */
    Found find(double x, double y) throws Exception {
        return gpu.submit(() -> find(new double[] {x, y}, 22)).get();
    }

    /** @param least dots, as far as it may be away */
    private Found find(double[] where, double least) {
        double x = where[0];
        double y = where[1];
        Sky.Star best = null;
        if (twins != null) {
            return twins.find(this::project, x, y, least, time);
        }
        if (story == null || story.fall() != null || story.dive() != null) {
            return null;
        }
        for (var star : sky.all()) {
            double d = Math.hypot((star.shownX - x) * WIDTH, (star.shownY - y) * HEIGHT) - (star.mine() ? 14 : star.method() ? 3 : 0);
            if (star.depth > 0.25 && d < least) {
                least = d;
                best = star;
            }
        }
        picked = best;
        if (best != null) {
            boolean before = living != null && living.visit() != null && best.at == living.came();
            return new Found(best.name, before ? best.method() ? "Machine code from " + (best.level == 4 ? "C2" : "C1") + " that was there before we came" : "A class that was there before we came" : !best.method() ? "A class" : best.level == 4 ? "Machine code from C2" : "Machine code from C1", best.at, List.copyOf(best.lines));
        }
        for (var place : sky.places()) {
            double[] at = project(place.at);
            double size = place.radius * view.get(12) / Math.max(0.5, at[2]);
            if (place.here() && place.radius > 0 && !place.line.isEmpty() && at[2] > 0.25 && Math.hypot((at[0] - x) * WIDTH, (at[1] - y) * HEIGHT) < size) {
                return new Found(place.name, "A part of the JVM", Double.parseDouble(place.line.substring(1, place.line.indexOf("ns]"))), List.of(place.line));
            }
        }
        return null;
    }

    Picture frame(Look look) throws Exception {
        return gpu.submit(() -> {
            long now = System.nanoTime();
            if (rests() || racing.get() && lastScene != null) { // both of the twins need the computer for themselves
                Thread.sleep(racing.get() ? 100 : 0);
                last = now;
                return new Picture(lastScene, picture.getSegment().toArray(ValueLayout.JAVA_BYTE));
            }
            // a slow page gets fewer pictures, but the same time; only while nobody looks, it stands still
            double seconds = last == 0 ? 0.016 : Math.min(1, (now - last) / 1e9);
            last = now;
            lastScene = draw(look, seconds);
            return new Picture(lastScene, picture.getSegment().toArray(ValueLayout.JAVA_BYTE));
        }).get();
    }

    /** While the watched JVM measures the GPU, nothing is drawn, so that both do not share it. */
    private boolean rests() throws InterruptedException {
        if (living == null || !story.waits() || living.said("rest", story.asked()) == null || !living.alive()
                || living.said("rested", story.asked()) != null) {
            rested = false;
            return false;
        }
        if (!rested) {
            rested = true;
            living.ask('k');
        }
        Thread.sleep(100);
        return true;
    }

    private Scene draw(Look look, double seconds) {
        time += seconds;
        if (story != null) {
            story.step(seconds, time);
        }
        if (twins != null) {
            twins.step(seconds, time);
        }
        var to = twins != null ? Twins.VIEW : story == null ? camera : story.view();
        double follow = 1 - Math.exp(-1.7 * seconds);
        camera = new Story.View(camera.x() + (to.x() - camera.x()) * follow, camera.y() + (to.y() - camera.y()) * follow, camera.z() + (to.z() - camera.z()) * follow,
                camera.distance() + (to.distance() - camera.distance()) * follow);
        cold += ((story != null && story.paused() ? 1 : 0) - cold) * (1 - Math.exp(-6 * seconds));
        double far = Math.clamp(camera.distance() * Math.clamp(look.zoom, 0.1f, 4f), 1.2, 90);
        var fall = story == null ? null : story.fall();
        var dive = story == null ? null : story.dive();
        if (fall != null) {
            far = down(sky.inHeap(fall.megabytes()), fall.depth(), far, follow);
        } else if (dive != null) {
            var mine = sky.mine(time);
            far = down(mine == null ? sky.place(Sky.INTERPRETER).at : mine.place(time), Math.min(1, dive.depth()), far, follow);
        } else {
            above = null;
            hole = null;
        }
        // the eye is in front of the map, where y is negative
        double yaw = look.yaw - Math.PI / 2;
        double pitch = Math.clamp(look.pitch, -1.5, 1.5);
        double[] out = {Math.cos(pitch) * Math.cos(yaw), Math.cos(pitch) * Math.sin(yaw), Math.sin(pitch)};
        double[] right = {-Math.sin(yaw), Math.cos(yaw), 0};
        double[] up = {-Math.sin(pitch) * Math.cos(yaw), -Math.sin(pitch) * Math.sin(yaw), Math.cos(pitch)};
        double[] middle = {camera.x(), camera.y(), camera.z()};
        for (int i = 0; i < 3; i++) {
            view.set(i, (float) (middle[i] + far * out[i]));
            view.set(3 + i, (float) right[i]);
            view.set(6 + i, (float) up[i]);
            view.set(9 + i, (float) -out[i]);
        }
        view.set(12, WIDTH * 0.9f);
        view.set(13, WIDTH * (0.5f + Math.clamp(look.side, 0f, 0.4f)));
        view.set(14, 1f);
        int[] n = sky.fill(sprites, strokes, heap, time, seconds, story == null ? new Sky.Extra(0, new double[0], false, 0, false, 0, null, 0, 0, 0) : story.extra(cold));
        if (twins != null) {
            twins.fill(sprites, strokes, n, time);
        }
        if (fall != null) {
            n[0] = fall.fill(sprites, n[0], hole, middle, right, up, far, time);
        }
        pull(middle, right, up, out, far, seconds, n);
        boolean seen = seen();
        handsLight += ((seen ? 1 : 0) - handsLight) * (1 - Math.exp(-9 * seconds));
        if (seen) {
            Hands.fill(shown, sprites, strokes, n, frame[0], frame[1], middle, right, up, far, handsLight);
        }
        view.set(15, n[0]);
        view.set(16, n[1]);
        view.set(18, story == null ? 0 : (float) story.orbit());
        view.set(19, (float) cold);
        view.set(20, (float) far);
        double flock = story == null ? -1 : story.flock();
        view.set(17, (float) flock);
        if (flock >= 0 && threads()) {
            crowded.execute();
        } else {
            plan.execute();
        }
        for (var star : sky.all()) {
            double[] at = project(star.place(time));
            star.shownX = at[0];
            star.shownY = at[1];
            star.depth = at[2];
        }
        if (twins != null) {
            var labels = new ArrayList<Label>();
            for (int side = 0; side < 2; side++) {
                add(labels, project(Twins.under(side)), side == 0 ? "A normal start" : "With a cache from an earlier run", twins.about(side), "place");
            }
            return new Scene(true, twins.at(), twins.pace(), twins.over(), false, false, twins.caption(), "", 0, labels, twins.result(), twins.over() ? 0 : Story.TWINS, twins.voice(), machine.load(), narrator.last(), List.of(), List.of(), "", null, null, true);
        }
        var newest = sky.newest();
        return story == null ? new Scene(false, 0, "", false, false, false, "", "", 0, List.of(), null, 0, "", machine.load(), narrator.last(), List.of(), List.of(), "", null, null, false)
                : new Scene(true, story.at(), story.pace(), story.isLive(), story.free() && story.tour() == 0, story.paused(), story.caption(), newest == null ? "" : newest.name, sky.classes(), labels(far), story.result(), story.tour(), story.clip() == null ? "" : story.clip().key(), machine.load(), narrator.last(), living.output(), living.setup(), living.visit() == null ? "" : living.visit().name, fall == null ? null : fall.inside(sky.region(fall.megabytes()), story.tour() == 0), story.dive() == null ? null : story.dive().shapes(story.tour() == 0), false);
    }

    /** Moves the camera to one point of the map: that point stays where it is, and everything around it grows. @return how far the eye is from it */
    private double down(double[] to, double depth, double far, double follow) {
        above = above == null ? new Story.View(camera.x(), camera.y(), camera.z(), Math.max(2 * NEAR, far)) : above;
        hole = hole == null ? to : new double[] {hole[0] + (to[0] - hole[0]) * follow, hole[1] + (to[1] - hole[1]) * follow, hole[2] + (to[2] - hole[2]) * follow};
        double distance = above.distance() * Math.pow(NEAR / above.distance(), Math.min(1, depth));
        double rest = (distance - NEAR) / (above.distance() - NEAR);
        camera = new Story.View(hole[0] + (above.x() - hole[0]) * rest, hole[1] + (above.y() - hole[1]) * rest, hole[2] + (above.z() - hole[2]) * rest, distance);
        return distance * Math.pow(0.4, Math.clamp(depth - 1, 0, 1));
    }

    /** Takes over what the million threads wrote down until now. */
    private boolean threads() {
        try {
            var from = living.threads();
            if (from != null) {
                MemorySegment.copy(from, 0, times.getSegment(), 0, from.byteSize());
            }
            return from != null;
        } catch (IOException e) {
            LOG.debug("No threads to read", e);
            return false;
        }
    }

    /** @return where a point is on the picture, 0 to 1, and how far away */
    private double[] project(double[] at) {
        double x = at[0] - view.get(0);
        double y = at[1] - view.get(1);
        double z = at[2] - view.get(2);
        double depth = x * view.get(9) + y * view.get(10) + z * view.get(11);
        double scale = view.get(12) / Math.max(0.01, depth);
        return new double[] {((x * view.get(3) + y * view.get(4) + z * view.get(5)) * scale + view.get(13)) / WIDTH, 0.5 - (x * view.get(6) + y * view.get(7) + z * view.get(8)) * scale / HEIGHT, depth};
    }

    private List<Label> labels(double far) {
        var labels = new ArrayList<Label>();
        if (story.dive() != null && story.dive().depth() > 0.4) {
            return labels;
        }
        double depth = story.fall() == null ? 0 : story.fall().depth();
        if (depth > 0.5) {
            if (depth < 1.3) {
                add(labels, project(hole), "one object", "", "mine");
            }
            return labels;
        }
        var mine = sky.mine(time);
        if (sky.star("Yours") != null) {
            double[] at = mine == null ? project(sky.place(Sky.INTERPRETER).at) : new double[] {mine.shownX, mine.shownY, mine.depth};
            add(labels, at, "your method", "", "mine");
        }
        for (var place : sky.places()) {
            if (place.here()) {
                double[] at = place.at.clone();
                if (place.name.equals(Sky.HEAP)) {
                    at[0] = -7.6; // the heap fills from the left
                }
                at[2] -= place.name.equals(Sky.HEAP) ? 0.75 : place.radius * 1.1 + 0.12; // under it
                add(labels, project(at), place.name, sky.about(place, time), "place");
            }
        }
        if (picked != null && !picked.mine() && time < picked.gone) {
            add(labels, new double[] {picked.shownX, picked.shownY, picked.depth}, picked.name.replace("::", "."), "", "picked");
        }
        for (var name : FAMOUS) {
            var star = sky.star(name);
            if (star != null && star != picked && far < 32 && !star.flies(time)) {
                add(labels, new double[] {star.shownX, star.shownY, star.depth}, Sky.brief(name), "", "famous");
            }
        }
        return labels;
    }

    private static void add(List<Label> labels, double[] at, String text, String about, String kind) {
        if (at[2] > 0.25 && at[0] > 0 && at[0] < 1 && at[1] > 0 && at[1] < 1) {
            labels.add(new Label(at[0], at[1], text, about, kind));
        }
    }

    /** @param crowd with the million comets, which are many bytes to send */
    private TornadoExecutionPlan prepare(String name, boolean crowd) {
        int smallWidth = WIDTH / Eye.SMALL;
        int smallHeight = HEIGHT / Eye.SMALL;
        var context = new KernelContext();
        var graph = new TaskGraph(name).transferToDevice(DataTransferMode.FIRST_EXECUTION, light, small, blurred)
                .transferToDevice(DataTransferMode.EVERY_EXECUTION, view, sprites, strokes, heap);
        if (crowd) {
            graph.transferToDevice(DataTransferMode.EVERY_EXECUTION, times);
        }
        graph.task("darken", Eye::darken, context, light, light.getSize())
                .task("draw", Eye::draw, context, strokes, view, light, Sky.MOST, WIDTH, HEIGHT)
                .task("dust", Eye::dust, context, heap, view, light, Sky.REGIONS, WIDTH, HEIGHT)
                .task("shine", Eye::shine, context, sprites, view, light, Sky.MOST, WIDTH, HEIGHT);
        if (crowd) {
            graph.task("fly", Eye::fly, context, times, view, light, Eye.COMETS, WIDTH, HEIGHT);
        }
        graph.task("shrink", Eye::shrink, context, light, small, WIDTH, smallWidth, smallHeight)
                .task("glow", Eye::glow, context, small, blurred, 0, smallWidth, smallHeight)
                .task("glow2", Eye::glow, context, blurred, small, 1, smallWidth, smallHeight)
                .task("develop", Eye::develop, context, light, small, view, picture, WIDTH, HEIGHT)
                .transferToHost(DataTransferMode.EVERY_EXECUTION, picture);
        var grid = new GridScheduler();
        grid.addWorkerGrid(name + ".darken", threads(light.getSize()));
        grid.addWorkerGrid(name + ".draw", threads(Sky.MOST * Eye.STEPS));
        grid.addWorkerGrid(name + ".dust", threads(Sky.REGIONS * Eye.DUST));
        grid.addWorkerGrid(name + ".shine", threads(Sky.MOST));
        if (crowd) {
            grid.addWorkerGrid(name + ".fly", threads(Eye.COMETS));
        }
        for (String task : new String[] {".shrink", ".glow", ".glow2"}) {
            grid.addWorkerGrid(name + task, threads(small.getSize()));
        }
        grid.addWorkerGrid(name + ".develop", threads(WIDTH * HEIGHT));
        return new TornadoExecutionPlan(graph.snapshot()).withGridScheduler(grid);
    }

    private static WorkerGrid1D threads(int needed) {
        var grid = new WorkerGrid1D((needed + TEAM - 1) / TEAM * TEAM);
        grid.setLocalWork(TEAM, 1, 1);
        return grid;
    }

    void stop(@Observes ShutdownEvent event) throws Exception {
        gpu.submit(() -> {
            if (living != null) {
                living.close();
            }
            if (hands != null) {
                hands.close();
            }
            for (var p : new TornadoExecutionPlan[] {plan, crowded}) {
                if (p != null) {
                    p.freeDeviceMemory();
                    p.close();
                }
            }
            return null;
        });
        gpu.shutdown();
        gpu.awaitTermination(5, TimeUnit.SECONDS);
    }
}
