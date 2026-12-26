package demo.bigjarbang;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;

/**
 * The way into one object: from the sky to its part of the heap, to the 4,096 bytes around it, to its own bits.
 * All of these bytes were read from the memory of the watched JVM. How they are arranged and colored is ours.
 */
final class Fall {

    /** What the page writes over the picture, and where. Places are parts of the picture. @param bits a text of 0 and 1 for each row @param kinds what each bit belongs to @param words what is written over a row: text and kind @param numbers for each bit how to ask for it, or -1 @param show 0 to 1 @param over the bit that a finger points at, or -1 */
    public record Inside(double x, double y, double pitch, double gap, double row, List<String> bits, List<String> kinds, List<List<String[]>> words, List<int[]> numbers, double show, String address, String region, int moved, int over, int planets, String heat, boolean shines, boolean locked, boolean ready) {
    }

    /** One look at the memory. @param raw the bits of a reference to it */
    private record Look(long at, String why, long raw, boolean whole, int planets, float heat, boolean shines, int[] fields, String hash, byte[] bytes) {
    }

    static final int BITS = 3; // how deep it goes: 1 the heap, 2 the bytes around the object, 3 its bits
    private static final int WIDE = 64; // bytes in a row
    private static final double PAGE = 0.42; // all sizes here are parts of the distance from the eye
    private static final double PITCH = 0.0215;
    private static final double GAP = 0.009; // between two bytes
    private static final double ROW = 0.066;
    private static final double LEFT = -0.10;
    private static final double HIGH = 0.025; // the bytes stand a little above the middle, because of the words below
    private static final double[] LILAC = {1.25, 0.9, 2.2};

    private final Living living;
    private final long since;
    private int heard;
    private Look last;
    private double[] changed = new double[0]; // when each bit changed, in our seconds
    private byte[] page = new byte[4096];
    private int start; // of the object in there
    private int moved;
    private int over = -1;
    private int target;
    private double depth;
    private double speed;

    Fall(Living living, long since) {
        this.living = living;
        this.since = since;
    }

    void to(int level) {
        target = level;
    }

    double depth() {
        return depth;
    }

    boolean over() {
        return target == 0 && depth < 0.01;
    }

    /** Whether one can touch the bits. */
    boolean arrived() {
        return target == BITS && depth > BITS - 0.05 && last != null;
    }

    /** @param at the moment on the screen @return what happened to the object since the last time, or null */
    String step(double at, double seconds, double now) {
        double wanted = Math.clamp((target - depth) * 1.6, target == 0 ? -0.9 : -0.6, 0.42);
        speed += (wanted - speed) * (1 - Math.exp(-3 * seconds));
        depth = Math.clamp(depth + speed * seconds, 0, BITS);
        var looks = living.allSaid("bits", since);
        String why = null;
        while (heard < looks.size() && looks.get(heard).at() <= at) {
            var said = looks.get(heard++);
            var next = look(said);
            if (last == null || last.raw != next.raw) {
                var around = living.allSaid("page", since).stream().filter(p -> p.at() <= said.at()).reduce((a, b) -> b).orElseThrow();
                start = (int) around.number(0);
                page = HexFormat.of().parseHex(around.more()[1]);
                moved += last == null ? 0 : 1;
            } else {
                System.arraycopy(next.bytes, 0, page, start, next.bytes.length);
            }
            if (last == null) {
                changed = new double[8 * next.bytes.length];
                java.util.Arrays.fill(changed, -1e9);
            } else {
                for (int i = 0; i < changed.length; i++) {
                    changed[i] = bit(next.bytes, i) == bit(last.bytes, i) ? changed[i] : now;
                }
            }
            why = next.why.equals("moved") && last != null && age(next) <= age(last) ? "moved-only" : next.why;
            last = next;
        }
        return why;
    }

    private static Look look(Living.Said said) {
        String[] m = said.more();
        return new Look(said.at(), m[0], Long.parseUnsignedLong(m[1], 16), m[2].equals("8"), Integer.parseInt(m[3]), Float.parseFloat(m[4]), Boolean.parseBoolean(m[5]),
                new int[] {Integer.parseInt(m[6]), Integer.parseInt(m[7]), Integer.parseInt(m[8])}, m[9], HexFormat.of().parseHex(m[10]));
    }

    private static boolean bit(byte[] bytes, int i) {
        return (bytes[i / 8] >> i % 8 & 1) != 0;
    }

    private static long header(Look look) {
        return java.nio.ByteBuffer.wrap(look.bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).getLong(0);
    }

    static int age(byte[] bytes) {
        return bytes[0] >> 3 & 15;
    }

    private static int age(Look look) {
        return age(look.bytes);
    }

    /** The bits of the last look, lowest byte first. */
    byte[] bytes() {
        return last.bytes;
    }

    /** Where the object is in the memory of that JVM, or 0 if the JVM did not tell enough to know it. */
    long address() {
        if (last == null || last.whole) {
            return last == null ? 0 : last.raw;
        }
        long[] heap = living.heap();
        return heap == null ? 0 : heap[1] + (last.raw << heap[2]);
    }

    /** Megabytes from the beginning of the heap, or -1. */
    double megabytes() {
        long[] heap = living.heap();
        return heap == null || address() == 0 ? -1 : (address() - heap[0]) / 1048576.0;
    }

    /** What a bit is for: l lock, a age, h hash code, c class, p planets, f heat, s shines, or a dot. */
    private char kind(int i) {
        int at = i / 8;
        int[] f = last.fields;
        if (at >= f[0] && at < f[0] + 4) {
            return 'p';
        } else if (at >= f[1] && at < f[1] + 4) {
            return 'f';
        } else if (at == f[2]) {
            return 's';
        }
        int body = Math.min(f[0], Math.min(f[1], f[2]));
        if (at >= body) {
            return '.';
        }
        if (at >= 8) {
            return 'c';
        }
        // as in HotSpot's markWord.hpp since JDK 24
        return i < 2 ? 'l' : i >= 3 && i < 7 ? 'a' : i >= 11 && i < 42 ? 'h' : i >= 42 && body == 8 ? 'c' : '.';
    }

    /** How the watched program can be asked for a bit, or -1 for one that belongs to the JVM. */
    private int number(int i) {
        return switch (kind(i)) {
            case 'p' -> i - 8 * last.fields[0];
            case 'f' -> 32 + i - 8 * last.fields[1];
            case 's' -> i % 8 == 0 ? 64 : -1;
            default -> -1;
        };
    }

    private static double[] color(char kind) {
        return switch (kind) {
            case 'l' -> new double[] {2.3, 0.75, 0.45};
            case 'a' -> new double[] {2.2, 0.4, 1.2};
            case 'h' -> new double[] {0.35, 0.95, 2.4};
            case 'c' -> LILAC;
            case 'p' -> new double[] {2.3, 1.35, 0.3};
            case 'f' -> new double[] {2.4, 0.85, 0.25};
            case 's' -> new double[] {0.5, 2.2, 0.8};
            default -> new double[] {0.5, 0.56, 0.7};
        };
    }

    /** The row of a byte. The header is one number of 64 bits, so its upper half comes first. */
    private static int row(int at) {
        return at < 4 ? 1 : at < 8 ? 0 : at / 4;
    }

    private static double smooth(double from, double to, double x) {
        double p = Math.clamp((x - from) / (to - from), 0, 1);
        return p * p * (3 - 2 * p);
    }

    /** How close one is to the heap, 0 to 1. */
    double close() {
        return smooth(0.3, 1, depth);
    }

    /** How much of the sky is gone. */
    double veil() {
        return smooth(1.1, 1.9, depth);
    }

    private double top() {
        return ROW * (last.bytes.length / 4 - 1) / 2 + 0.018;
    }

    /** Where a bit is in the last picture, to the right and up. */
    private double[] place(int i) {
        int column = (3 - i / 8 % 4) * 8 + 7 - i % 8;
        double wide = 31 * PITCH + 3 * GAP;
        return new double[] {LEFT - wide / 2 + column * PITCH + column / 8 * GAP, top() - row(i / 8) * ROW};
    }

    /** A finger points at a place of the picture, 0 to 1, or null. @return the number of the bit there that one can turn over, or -1 */
    int point(double[] at) {
        over = -1;
        double least = 2.2 * PITCH; // a finger is not as exact as a mouse
        for (int i = 0; at != null && arrived() && i < 8 * last.bytes.length; i++) {
            double[] p = place(i);
            double d = Math.hypot(p[0] - (at[0] - 0.5) / 0.9, p[1] - (0.5 - at[1]) * Universe.HEIGHT / Universe.WIDTH / 0.9);
            if (number(i) >= 0 && d < least) {
                least = d;
                over = number(i);
            }
        }
        return over;
    }

    /** Adds the bytes and the bits to the picture. @param n sprites that are there already @param hole where the object is on the map @param far from the eye to the middle @return how many there are now */
    int fill(FloatArray sprites, int n, double[] hole, double[] middle, double[] right, double[] up, double far, double now) {
        if (last == null) {
            return n;
        }
        double[] gold = color('p');
        double seen = 1 - smooth(1.0, 1.5, depth);
        if (seen > 0) { // the object itself, as one star
            n = put(sprites, n, hole, right, up, far, 0, 0, 0.012, gold, smooth(0, 0.3, depth) * seen * 1.6, 0.5);
        }
        double there = smooth(1.0, 1.6, depth);
        if (there <= 0) {
            return n;
        }
        double deep = smooth(2, 3, depth);
        double size = Math.pow(60, Math.min(0, depth - 2)) * Math.pow(4.5, deep);
        double cell = PAGE / WIDE;
        double ox = (start % WIDE + (last.bytes.length - 1) / 2.0 - (WIDE - 1) / 2.0) * cell;
        double oy = ((page.length / WIDE - 1) / 2.0 - start / WIDE) * cell;
        for (int i = 0; i < page.length; i++) {
            double x = ((i % WIDE - (WIDE - 1) / 2.0) * cell - ox * deep) * size;
            double y = (((page.length / WIDE - 1) / 2.0 - i / WIDE) * cell - oy * deep) * size + HIGH * there * (1 - deep);
            int own = i - start;
            if (own < 0 || own >= last.bytes.length) {
                double light = there * (1 - smooth(0, 0.7, deep)) * (page[i] == 0 ? 0.05 : 0.16 + 0.07 * Integer.bitCount(page[i] & 255));
                if (light > 0.004 && Math.abs(x) < 0.6 && Math.abs(y) < 0.36) {
                    n = put(sprites, n, middle, right, up, far, x, y, cell * 0.55 * size, new double[] {0.6, 0.72, 1.05}, light, 0);
                }
                continue;
            }
            for (int k = 0; k < 8; k++) {
                int bit = 8 * own + k;
                double[] to = place(bit);
                boolean one = bit(last.bytes, bit);
                double[] c = color(kind(bit));
                double flash = Math.exp(-1.7 * (now - changed[bit]));
                double light = (one ? 0.55 : 0.035) + 1.6 * flash;
                double away = 1 - deep;
                n = put(sprites, n, middle, right, up, far, x * away + to[0] * deep, y * away + to[1] * deep, cell * 0.55 * Math.min(size, 1 + deep) * (one ? 1 : 0.7), c, there * light * (depth < 2 ? 0.55 : 1), flash > 0.05 ? 0.25 * flash : 0);
            }
        }
        return n;
    }

    private static int put(FloatArray sprites, int n, double[] middle, double[] right, double[] up, double far, double x, double y, double size, double[] color, double light, double spikes) {
        if (n >= Sky.MOST) {
            return n;
        }
        int s = Sky.SPRITE * n;
        for (int i = 0; i < 3; i++) {
            sprites.set(s + i, (float) (middle[i] + far * (x * right[i] + y * up[i])));
            sprites.set(s + 4 + i, (float) (color[i] * light));
        }
        sprites.set(s + 3, (float) (size * far));
        sprites.set(s + 7, (float) spikes);
        return n + 1;
    }

    /** What the page writes, or null while it is not deep enough. @param region what the part of the heap is for, or "" @param ready whether it can be touched */
    Inside inside(String region, boolean ready) {
        if (last == null) {
            return null;
        }
        int rows = last.bytes.length / 4;
        var bits = new ArrayList<String>();
        var kinds = new ArrayList<String>();
        var numbers = new ArrayList<int[]>();
        var words = new ArrayList<List<String[]>>();
        for (int r = 0; r < rows; r++) {
            int from = 32 * (r == 0 ? 1 : r == 1 ? 0 : r); // the first bit of this row, which is its last one on the screen
            var b = new StringBuilder();
            var k = new StringBuilder();
            int[] n = new int[32];
            for (int i = 31; i >= 0; i--) {
                b.append(bit(last.bytes, from + i) ? '1' : '0');
                k.append(kind(from + i));
                n[31 - i] = number(from + i);
            }
            bits.add(b.toString());
            kinds.add(k.toString());
            numbers.add(n);
            words.add(words(r, from));
        }
        double scale = 0.9; // the focal length, in widths of the picture
        double[] first = place(63); // the highest bit of the header
        double tall = scale * Universe.WIDTH / Universe.HEIGHT;
        return new Inside(0.5 + first[0] * scale, 0.5 - first[1] * tall, PITCH * scale, GAP * scale, ROW * tall, bits, kinds, words, numbers, smooth(2.75, 2.98, depth),
                address() == 0 ? "" : "0x" + Long.toHexString(address()), region, moved, over, last.planets, String.valueOf(last.heat), last.shines, last.why.equals("locked"), ready && arrived());
    }

    private List<String[]> words(int row, int from) {
        var words = new ArrayList<String[]>();
        boolean small = kind(63) == 'c';
        if (row == 0) {
            words.add(new String[] {"Header, upper half", ""});
            if (small) {
                words.add(new String[] {"its class: Star", "c"});
            }
            words.add(new String[] {last.hash.equals("-") ? "hash code: nobody asked for it yet" : "hash code " + last.hash, "h"});
        } else if (row == 1) {
            words.add(new String[] {"Header, lower half", ""});
            words.add(new String[] {last.hash.equals("-") ? "rest of the hash code" : "rest of the hash code", "h"});
            words.add(new String[] {"age: " + age(last), "a"});
            words.add(new String[] {(header(last) & 3) == 1 ? "no lock" : "locked", "l"});
        } else {
            switch (kind(from)) {
                case 'c' -> words.add(new String[] {"Its class: Star", "c"});
                case 'p' -> words.add(new String[] {"int planets = " + last.planets, "p"});
                case 'f' -> words.add(new String[] {"float heat = " + last.heat, "f"});
                case 's' -> words.add(new String[] {"boolean shines = " + last.shines, "s"});
                default -> { }
            }
            if (kind(from + 31) == '.') {
                words.add(new String[] {"not used: the size of an object is a multiple of 8 bytes", "."});
            }
        }
        return words;
    }

    /** The hash code as it stands in the header, to compare it with what Java says. */
    static String hash(byte[] bytes) {
        long header = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).getLong(0);
        return Long.toHexString(header >>> 11 & 0x7fffffff).toLowerCase(Locale.ROOT);
    }

    String told() {
        return last.hash;
    }
}
