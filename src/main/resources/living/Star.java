import sun.misc.Unsafe;

/** One small object. Nobody needs it, but one can look at every bit of it. */
final class Star {
    int planets = 8;
    float heat = 5772;
    boolean shines = true;
}

/** Reads the memory that a Star is made of, and changes the Star as any Java program would. */
final class Deep {

    private static final Unsafe MEMORY = memory();
    private static final int PAGE = 4096;
    private static final int LOCKED = 3000; // milliseconds

    private static Star star;
    private static final Object[] place = new Object[1]; // an element of an array is a reference, so its bits say where the object is
    private static int shift;
    private static int size;
    private static long planets;
    private static long heat;
    private static long shines;
    private static long where;
    private static boolean asked;

    private Deep() {
    }

    private static Unsafe memory() {
        try {
            var field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @param by how far the JVM moves the bits of a short reference to get an address */
    static void open(int by) throws Exception {
        if (star == null) {
            shift = by;
            star = new Star();
            place[0] = star;
            planets = MEMORY.objectFieldOffset(Star.class.getDeclaredField("planets"));
            heat = MEMORY.objectFieldOffset(Star.class.getDeclaredField("heat"));
            shines = MEMORY.objectFieldOffset(Star.class.getDeclaredField("shines"));
            size = (int) (Math.max(planets + 4, Math.max(heat + 4, shines + 1)) + 7) / 8 * 8;
        }
        where = 0;
        tell("open");
    }

    /** What the page asks for. A number from 128 on is a bit of the three fields. */
    static void touch(int wish) throws Exception {
        if (star == null) {
            return;
        }
        switch (wish) {
            case 'A' -> {
                star.planets++;
                tell("planet");
            }
            case 'S' -> {
                star.shines = !star.shines;
                tell(star.shines ? "on" : "off");
            }
            case 'L' -> {
                synchronized (star) {
                    tell("locked");
                    Thread.sleep(LOCKED);
                }
                tell("open-again");
            }
            case 'H' -> {
                System.identityHashCode(star);
                tell(asked ? "again" : "hash");
            }
            case 'C' -> collect();
            default -> {
                int bit = wish - 128;
                if (bit >= 0 && bit < 32) {
                    star.planets ^= 1 << bit;
                } else if (bit >= 32 && bit < 64) {
                    star.heat = Float.intBitsToFloat(Float.floatToRawIntBits(star.heat) ^ 1 << bit - 32);
                } else if (bit == 64) {
                    star.shines = !star.shines;
                } else {
                    return;
                }
                tell("bit");
            }
        }
    }

    /** Makes garbage until the collector has to come, and has moved the object. An old one stays where it is. */
    private static void collect() {
        long before = reference();
        long end = System.nanoTime() + 2_000_000_000L;
        while (reference() == before && System.nanoTime() < end) {
            for (int i = 0; i < 100; i++) {
                Life.garbage = new byte[1 << 16];
            }
        }
        tell(reference() == before ? "stayed" : "moved");
    }

    /** The collector may also come by itself. */
    static void look() {
        if (star != null && reference() != where) {
            tell("moved");
        }
    }

    private static long reference() {
        long at = Unsafe.ARRAY_OBJECT_BASE_OFFSET;
        return Unsafe.ARRAY_OBJECT_INDEX_SCALE == 4 ? MEMORY.getInt(place, at) & 0xffffffffL : MEMORY.getLong(place, at);
    }

    private static void tell(String why) {
        byte[] bytes = new byte[size];
        byte[] page = new byte[PAGE];
        long now;
        int from;
        do { // again, if the collector moved it in between
            now = reference();
            from = (int) ((Unsafe.ARRAY_OBJECT_INDEX_SCALE == 4 ? now << shift : now) & PAGE - 1);
            read(0, bytes);
            if (now != where) {
                read(-from, page); // what lies around it, in the same part of the heap
            }
        } while (now != reference());
        asked |= why.equals("hash");
        String hash = asked ? Integer.toHexString(System.identityHashCode(star)) : "-"; // to ask would change the header
        if (now != where) {
            where = now;
            Life.say("page " + from + " " + hex(page));
        }
        Life.say("bits " + why + " " + Long.toHexString(now) + " " + Unsafe.ARRAY_OBJECT_INDEX_SCALE + " " + star.planets + " " + star.heat + " " + star.shines
                + " " + planets + " " + heat + " " + shines + " " + hash + " " + hex(bytes));
    }

    /** @param from bytes after the beginning of the object, or before it if less than 0 */
    private static void read(long from, byte[] to) {
        for (int i = 0; i < to.length; i += 8) {
            MEMORY.putLong(to, (long) Unsafe.ARRAY_BYTE_BASE_OFFSET + i, MEMORY.getLong(star, from + i));
        }
    }

    private static String hex(byte[] bytes) {
        char[] text = new char[2 * bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            text[2 * i] = Character.forDigit(bytes[i] >> 4 & 15, 16);
            text[2 * i + 1] = Character.forDigit(bytes[i] & 15, 16);
        }
        return new String(text);
    }
}
