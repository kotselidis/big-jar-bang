package demo.bigjarbang;

import java.util.List;

/** What hands want: one that moves turns the sky, two come closer or go away, thumb and index finger hold something, and a fist calls the garbage collector. The picture is a mirror. */
final class Grasp {

    /** What changes with this picture. @param yaw to the side @param pitch up or down @param zoom times the distance @param fist it was made just now @param pinch whether two fingers hold something @param at between them, or the tip of an index finger that points, in dots; or null */
    record Move(double yaw, double pitch, double zoom, boolean fist, boolean pinch, double[] at) {
    }

    private static final double TURN = 3.4; // for a hand that goes through the whole picture
    private static final double HOLD = 0.3; // seconds
    private static final double AWAY = 0.5;
    private static final int[] FINGERS = {5, 9, 13, 17}; // where they begin. The thumb does what it wants

    private int before; // open hands in the last picture
    private double x;
    private double y;
    private double apart;
    private double tilt;
    private double held;
    private double gone = AWAY;
    private boolean armed;
    private double pinched; // seconds that two fingers touch, or less than 0 for as long as they do not
    private boolean holds;
    private double[] at;

    /** How many of the four fingers are stretched. The tip of a bent one is nearer to the wrist than its middle. */
    static int stretched(Hands.Hand hand) {
        int n = 0;
        for (int f : FINGERS) {
            n += hand.apart(0, f + 3) > 1.05 * hand.apart(0, f + 1) ? 1 : 0;
        }
        return n;
    }

    /** Whether thumb and index finger touch, while at least two others are up. In a fist, they touch too. */
    static boolean pinches(Hands.Hand hand, boolean already) {
        int up = 0;
        for (int f : new int[] {9, 13, 17}) {
            up += hand.apart(0, f + 3) > 1.05 * hand.apart(0, f + 1) ? 1 : 0;
        }
        return up >= (already ? 1 : 2) && hand.apart(4, 8) < (already ? 0.42 : 0.27) * hand.apart(0, 9);
    }

    /** @param width of the picture in dots @param seconds since the last one */
    Move step(List<Hands.Hand> hands, double width, double seconds) {
        var two = hands.stream().filter(h -> pinches(h, holds)).findFirst().orElse(null);
        pinched = two != null ? Math.max(0, pinched) + seconds : Math.min(0, pinched) - seconds;
        holds = holds ? pinched > -0.15 : pinched > 0.05; // a finger that is lost in one picture does not let go
        var points = two != null ? two : holds ? null : hands.stream().filter(h -> h.apart(0, 8) > 1.05 * h.apart(0, 6)).findFirst().orElse(null);
        if (points != null) {
            double[] to = two != null ? new double[] {(points.x(4) + points.x(8)) / 2, (points.y(4) + points.y(8)) / 2} : new double[] {points.x(8), points.y(8)};
            double follow = at == null || Math.hypot(to[0] - at[0], to[1] - at[1]) > 0.1 * width ? 1 : 1 - Math.exp(-18 * seconds);
            at = at == null ? to : new double[] {at[0] + (to[0] - at[0]) * follow, at[1] + (to[1] - at[1]) * follow};
        } else if (!holds) {
            at = null;
        }
        var open = hands.stream().filter(h -> stretched(h) >= 3 && !holds).sorted((a, b) -> Double.compare(a.x(9), b.x(9))).toList();
        boolean fist = hands.stream().anyMatch(h -> stretched(h) == 0);
        gone = fist ? 0 : gone + seconds;
        held = fist ? held + seconds : 0;
        armed |= !open.isEmpty() && gone > AWAY; // first a hand is open
        boolean now = armed && held > HOLD;
        armed &= !now;

        double yaw = 0;
        double pitch = 0;
        double zoom = 1;
        if (!open.isEmpty() && !fist) {
            var a = open.getFirst();
            var b = open.getLast();
            double toX = (a.x(9) + b.x(9)) / 2 / width;
            double toY = (a.y(9) + b.y(9)) / 2 / width;
            double toApart = Math.max(0.05, Math.hypot(b.x(9) - a.x(9), b.y(9) - a.y(9)) / width);
            double toTilt = open.size() < 2 ? 0 : Math.atan2(b.y(9) - a.y(9), b.x(9) - a.x(9));
            if (before == open.size()) { // else a hand came or went, and nothing should jump
                yaw = -TURN * calm(toX - x) + (open.size() < 2 ? 0 : calm(toTilt - tilt));
                pitch = TURN * calm(toY - y);
                zoom = open.size() < 2 ? 1 : Math.clamp(apart / toApart, 0.8, 1.25);
            }
            x = toX;
            y = toY;
            apart = toApart;
            tilt = toTilt;
        }
        before = fist ? 0 : open.size();
        return new Move(yaw, pitch, zoom, now, holds, at);
    }

    /** No hand is ever quite still, and nothing jumps. */
    private static double calm(double by) {
        double size = Math.abs(by);
        return size > 0.3 ? 0 : by * size / (size + 0.002);
    }
}
