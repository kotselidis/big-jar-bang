package demo.bigjarbang;

/**
 * One thing that happened in the watched JVM.
 *
 * @param at nanoseconds since that JVM started @param name a class, Class::method, a part of the JVM, or what a region is used for @param level 1 to 3 for C1, 4 for C2
 * @param id number of the compilation, or of the region @param size bytes of bytecode, or how many nanoseconds it took until now @param line what the JVM wrote
 */
record Event(long at, Kind kind, String name, int level, int id, long size, String line) {

    /** The level of a class that is counted, but gets no star, because there are too many. */
    static final int COUNTED = 9;

    /** Whether this pause was one of a garbage collector. */
    boolean collects() {
        return kind == Kind.PAUSE && name.matches("(G1|Serial|Parallel|Gen|Shenandoah|[XZ]Mark|[XZ]Relocate|[XZ]Generation|[XZ]Old|[XZ]Young).*");
    }

    enum Kind {
        /** Something that the JVM chose, or found out about the computer, as "Heap Region Size: 8M". */
        SETTING,
        /** HotSpot's own name for the step that makes the first objects. */
        GENESIS,
        /** A part of the JVM is there from now on. */
        PART,
        CLASS,
        /** A compiler begins with a method. */
        COMPILING,
        /** Machine code that was there before we came. */
        THERE,
        /** Its machine code is ready. */
        INSTALLED,
        /** Machine code that may no longer be entered. */
        GONE,
        /** Running machine code made a bet that did not hold. */
        DEOPTIMIZED,
        /** A piece of the heap is used for something else now. */
        REGION,
        /** All Java threads had to stand still. */
        PAUSE,
        /** What a collection did. */
        COLLECTED
    }
}
