package demo.bigjarbang;

import uk.ac.manchester.tornado.api.KernelContext;
import uk.ac.manchester.tornado.api.math.TornadoMath;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;
import uk.ac.manchester.tornado.api.types.arrays.IntArray;

/**
 * The kernels that draw. Stars and lines leave light on the picture, a part of it glows, and then it is developed like film.
 * View: 0 eye, 3 right, 6 up, 9 ahead, 12 focal length, 13 middle, 14 exposure, 15 sprites, 16 strokes, 17 microseconds since the first of the million
 * threads, 18 seconds that Java threads could run, 19 how much time stands still, 20 how far away the eye is.
 */
final class Eye {

    static final int VIEW = 21;
    static final int COMETS = 1_000_000; // one for each thread
    static final int DUST = 24; // grains for a megabyte of the heap
    static final int COLORS = 3;
    static final int SMALL = 4; // the glow is made at a quarter of the size
    static final int STEPS = 512; // points of a line
    static final int REACH = 30; // pixels around a star that it can light
    static final int FAR_REACH = 130; // the same for the few that are bright
    private static final int GLOW = 18;

    private Eye() {
    }

    static void darken(KernelContext gpu, IntArray light, int size) {
        int id = gpu.globalIdx;
        if (id < size) {
            light.set(id, 0);
        }
    }

    static void shine(KernelContext gpu, FloatArray sprites, FloatArray view, IntArray light, int most, int width, int height) {
        int id = gpu.globalIdx;
        if (id < most && id < (int) view.get(15)) {
            int s = Sky.SPRITE * id;
            float x = sprites.get(s) - view.get(0);
            float y = sprites.get(s + 1) - view.get(1);
            float z = sprites.get(s + 2) - view.get(2);
            float depth = x * view.get(9) + y * view.get(10) + z * view.get(11);
            if (depth > 0.25f) {
                float scale = view.get(12) / depth;
                float px = (x * view.get(3) + y * view.get(4) + z * view.get(5)) * scale + view.get(13);
                float py = height * 0.5f - (x * view.get(6) + y * view.get(7) + z * view.get(8)) * scale;
                float real = sprites.get(s + 3) * scale * 0.5f;
                float radius = TornadoMath.max(0.75f, TornadoMath.min(real, 8f));
                float dim = TornadoMath.min(1f, 0.35f + 0.65f * real / 0.75f); // smaller than a pixel means darker
                float spikes = sprites.get(s + 7);
                int limit = spikes > 0f ? (int) (REACH + (FAR_REACH - REACH) * spikes) : REACH;
                int reach = TornadoMath.min(limit, (int) (radius * (3f + 15f * spikes)) + 1);
                int cx = (int) px;
                int cy = (int) py;
                if (px > -FAR_REACH && py > -FAR_REACH && px < width + FAR_REACH && py < height + FAR_REACH) {
                    for (int dy = -reach; dy <= reach; dy++) {
                        for (int dx = -reach; dx <= reach; dx++) {
                            int ix = cx + dx;
                            int iy = cy + dy;
                            if (ix >= 0 && iy >= 0 && ix < width && iy < height) {
                                float ax = ix + 0.5f - px;
                                float ay = iy + 0.5f - py;
                                float r2 = (ax * ax + ay * ay) / (radius * radius);
                                float shape = TornadoMath.exp(-r2) + 0.05f / (1f + r2) * TornadoMath.max(0f, 1f - TornadoMath.sqrt(ax * ax + ay * ay) / reach);
                                if (spikes > 0f) {
                                    float fade = TornadoMath.max(0f, 1f - TornadoMath.sqrt(ax * ax + ay * ay) / reach);
                                    shape += 0.4f * spikes * fade * fade * fade * (TornadoMath.exp(-ax * ax * 0.9f) + TornadoMath.exp(-ay * ay * 0.9f));
                                    shape += 0.10f * spikes * fade * fade * fade / (1f + 0.12f * r2);
                                }
                                float whole = 256f * dim * shape;
                                int at = COLORS * (iy * width + ix);
                                gpu.atomicAdd(light, at, (int) (whole * sprites.get(s + 4)));
                                gpu.atomicAdd(light, at + 1, (int) (whole * sprites.get(s + 5)));
                                gpu.atomicAdd(light, at + 2, (int) (whole * sprites.get(s + 6)));
                            }
                        }
                    }
                }
            }
        }
    }

    /** One thread for each point of each line. */
    static void draw(KernelContext gpu, FloatArray strokes, FloatArray view, IntArray light, int most, int width, int height) {
        int id = gpu.globalIdx;
        int line = id / STEPS;
        if (line < most && line < (int) view.get(16)) {
            int s = Sky.STROKE * line;
            float ax = strokes.get(s) - view.get(0);
            float ay = strokes.get(s + 1) - view.get(1);
            float az = strokes.get(s + 2) - view.get(2);
            float bx = strokes.get(s + 3) - view.get(0);
            float by = strokes.get(s + 4) - view.get(1);
            float bz = strokes.get(s + 5) - view.get(2);
            float da = ax * view.get(9) + ay * view.get(10) + az * view.get(11);
            float db = bx * view.get(9) + by * view.get(10) + bz * view.get(11);
            if (da > 0.25f && db > 0.25f) {
                float xa = (ax * view.get(3) + ay * view.get(4) + az * view.get(5)) / da * view.get(12) + view.get(13);
                float ya = height * 0.5f - (ax * view.get(6) + ay * view.get(7) + az * view.get(8)) / da * view.get(12);
                float xb = (bx * view.get(3) + by * view.get(4) + bz * view.get(5)) / db * view.get(12) + view.get(13);
                float yb = height * 0.5f - (bx * view.get(6) + by * view.get(7) + bz * view.get(8)) / db * view.get(12);
                float part = (id - line * STEPS + 0.5f) / STEPS;
                float px = xa + (xb - xa) * part - 0.5f;
                float py = ya + (yb - ya) * part - 0.5f;
                float length = TornadoMath.sqrt((xb - xa) * (xb - xa) + (yb - ya) * (yb - ya));
                if (px > 0f && py > 0f && px < width - 2f && py < height - 2f) {
                    int left = (int) px;
                    int top = (int) py;
                    float fx = px - left;
                    float fy = py - top;
                    float whole = 256f * length / STEPS;
                    for (int k = 0; k < 4; k++) {
                        int right = k & 1;
                        int below = k >> 1;
                        float share = whole * (right == 1 ? fx : 1f - fx) * (below == 1 ? fy : 1f - fy);
                        int at = COLORS * ((top + below) * width + left + right);
                        // a thread adds less than one often, so what is lost is decided by chance and not always down
                        float chance = ((id * 1103515245 + 12345 + k * 7919) >>> 16 & 1023) / 1024f;
                        gpu.atomicAdd(light, at, (int) (share * strokes.get(s + 6) + chance));
                        gpu.atomicAdd(light, at + 1, (int) (share * strokes.get(s + 7) + chance));
                        gpu.atomicAdd(light, at + 2, (int) (share * strokes.get(s + 8) + chance));
                    }
                }
            }
        }
    }

    static float part(int id, int seed) {
        int h = id * 374761393 + seed * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffff) / 65536f;
    }

    /** Leaves light on the four pixels around a point in space. */
    static void spark(KernelContext gpu, FloatArray view, IntArray light, float wx, float wy, float wz, float red, float green, float blue, int width, int height) {
        float x = wx - view.get(0);
        float y = wy - view.get(1);
        float z = wz - view.get(2);
        float depth = x * view.get(9) + y * view.get(10) + z * view.get(11);
        if (depth > 0.25f) {
            float scale = view.get(12) / depth;
            float px = (x * view.get(3) + y * view.get(4) + z * view.get(5)) * scale + view.get(13) - 0.5f;
            float py = height * 0.5f - (x * view.get(6) + y * view.get(7) + z * view.get(8)) * scale - 0.5f;
            if (px > 0f && py > 0f && px < width - 2f && py < height - 2f) {
                int left = (int) px;
                int top = (int) py;
                float fx = px - left;
                float fy = py - top;
                for (int k = 0; k < 4; k++) {
                    int right = k & 1;
                    int below = k >> 1;
                    float share = 256f * (right == 1 ? fx : 1f - fx) * (below == 1 ? fy : 1f - fy);
                    int at = COLORS * ((top + below) * width + left + right);
                    gpu.atomicAdd(light, at, (int) (share * red + part(at, k)));
                    gpu.atomicAdd(light, at + 1, (int) (share * green + part(at, k + 4)));
                    gpu.atomicAdd(light, at + 2, (int) (share * blue + part(at, k + 8)));
                }
            }
        }
    }

    /** The heap: a long cloud, with a place for each megabyte in the order of the addresses. */
    static void dust(KernelContext gpu, FloatArray heap, FloatArray view, IntArray light, int regions, int width, int height) {
        int id = gpu.globalIdx;
        if (id < regions * DUST) {
            int region = id / DUST;
            float power = heap.get(Sky.REGION * region + 3) * TornadoMath.min(1f, 16f / view.get(20)); // from far away the grains are close together
            if (power > 0f) {
                int row = region & 15;
                int column = region >> 4;
                // the first ones get more room, because a JVM begins there
                float x = -10.4f + 21.2f * TornadoMath.pow((column + 0.12f + 0.76f * part(id, 1)) / 128f, 0.6f);
                float y = -1.7f + 3.4f * (row + 0.12f + 0.76f * part(id, 2)) / 16f;
                float z = -4.2f + 0.34f * (part(id, 3) + part(id, 4) - 1f);
                spark(gpu, view, light, x, y, z, power * heap.get(Sky.REGION * region), power * heap.get(Sky.REGION * region + 1), power * heap.get(Sky.REGION * region + 2), width, height);
            }
        }
    }

    /** One comet for each thread. It is there from the moment at which its thread began to the one at which it ended. */
    static void fly(KernelContext gpu, IntArray times, FloatArray view, IntArray light, int comets, int width, int height) {
        int id = gpu.globalIdx;
        if (id < comets) {
            float now = view.get(17);
            int from = times.get(id);
            int to = times.get(comets + id);
            if (from > 0 && now >= from) {
                float age = (now - from) * 1e-6f; // seconds
                float after = to > 0 && now > to ? (now - to) * 1e-6f : 0f;
                if (after < 0.35f) {
                    float out = TornadoMath.min(1f, age / 0.4f);
                    out = 1f - (1f - out) * (1f - out) * (1f - out);
                    float far = 2.2f + 5.2f * TornadoMath.sqrt(-1.6f * TornadoMath.log(1f - 0.998f * part(id, 1)));
                    int arm = id & 3;
                    float loose = part(id, 2) + part(id, 7) - 1f;
                    float turn = 1.5707963f * arm + loose * loose * loose * 2.6f + loose * 0.55f + 2.4f * TornadoMath.log(far) + view.get(18) * 0.55f;
                    float high = (part(id, 3) + part(id, 4) + part(id, 5) - 1.5f) * (0.5f + 4f / far);
                    float young = TornadoMath.exp(-6f * age);
                    float strong = part(id, 8) > 0.985f ? 0.32f : 0.011f;
                    float power = (strong + 0.05f * young) * (1f - after / 0.35f) + (after > 0f ? 0.25f * (1f - after / 0.35f) : 0f);
                    power = power * (1f - 0.75f * view.get(19));
                    float cool = part(id, 6);
                    for (int k = 0; k < 3; k++) { // its head and a tail
                        float angle = turn - k * 0.012f;
                        float x = 1.1f + (far * TornadoMath.cos(angle) - 1.1f) * out;
                        float v = far * TornadoMath.sin(angle); // the disc leans towards the eye
                        float y = (0.80f * v - 0.60f * high) * out;
                        float z = 4.1f + (0.60f * v + 0.80f * high + 0.12f * far * TornadoMath.cos(angle) - 4.1f) * out;
                        float b = power / (1f + 1.2f * k);
                        spark(gpu, view, light, x, y, z, b * (0.35f + 1.2f * cool * cool), b * (0.8f + 0.1f * cool), b * (2f - 1.3f * cool), width, height);
                    }
                }
            }
        }
    }

    /** The picture at a quarter of the size, one value for each thread. */
    static void shrink(KernelContext gpu, IntArray light, FloatArray small, int width, int smallWidth, int smallHeight) {
        int id = gpu.globalIdx;
        if (id < COLORS * smallWidth * smallHeight) {
            int pixel = id / COLORS;
            int color = id - pixel * COLORS;
            int y = pixel / smallWidth;
            int x = pixel - y * smallWidth;
            float sum = 0f;
            for (int dy = 0; dy < SMALL; dy++) {
                for (int dx = 0; dx < SMALL; dx++) {
                    sum += light.get(COLORS * ((y * SMALL + dy) * width + x * SMALL + dx) + color);
                }
            }
            small.set(id, sum / (256f * SMALL * SMALL));
        }
    }

    /** Blurs in one direction. */
    static void glow(KernelContext gpu, FloatArray from, FloatArray to, int down, int smallWidth, int smallHeight) {
        int id = gpu.globalIdx;
        if (id < COLORS * smallWidth * smallHeight) {
            int pixel = id / COLORS;
            int color = id - pixel * COLORS;
            int y = pixel / smallWidth;
            int x = pixel - y * smallWidth;
            float sum = 0f;
            float all = 0f;
            for (int i = -GLOW; i <= GLOW; i++) {
                int px = down == 0 ? x + i : x;
                int py = down == 0 ? y : y + i;
                float weight = TornadoMath.exp(-0.016f * i * i);
                all += weight;
                if (px >= 0 && px < smallWidth && py >= 0 && py < smallHeight) {
                    sum += weight * from.get(COLORS * (py * smallWidth + px) + color);
                }
            }
            to.set(id, sum / all);
        }
    }

    static float soft(FloatArray small, float x, float y, int color, int smallWidth, int smallHeight) {
        float sx = TornadoMath.max(0f, TornadoMath.min(x / SMALL - 0.5f, smallWidth - 1.01f));
        float sy = TornadoMath.max(0f, TornadoMath.min(y / SMALL - 0.5f, smallHeight - 1.01f));
        int left = (int) sx;
        int top = (int) sy;
        float fx = sx - left;
        float fy = sy - top;
        int at = COLORS * (top * smallWidth + left) + color;
        int below = at + COLORS * smallWidth;
        return small.get(at) * (1f - fx) * (1f - fy) + small.get(at + COLORS) * fx * (1f - fy) + small.get(below) * (1f - fx) * fy + small.get(below + COLORS) * fx * fy;
    }

    static int develop(float light, float grain) {
        float value = TornadoMath.sqrt(1f - TornadoMath.exp(-1.15f * light)) + grain;
        return (int) (255f * TornadoMath.max(0f, TornadoMath.min(1f, value)));
    }

    static void develop(KernelContext gpu, IntArray light, FloatArray small, FloatArray view, IntArray picture, int width, int height) {
        int id = gpu.globalIdx;
        if (id < width * height) {
            int y = id / width;
            int x = id - y * width;
            float power = view.get(14);
            int smallWidth = width / SMALL;
            int smallHeight = height / SMALL;
            float red = power * (light.get(COLORS * id) / 256f + 1.7f * soft(small, x + 0.5f, y + 0.5f, 0, smallWidth, smallHeight));
            float green = power * (light.get(COLORS * id + 1) / 256f + 1.7f * soft(small, x + 0.5f, y + 0.5f, 1, smallWidth, smallHeight));
            float blue = power * (light.get(COLORS * id + 2) / 256f + 1.7f * soft(small, x + 0.5f, y + 0.5f, 2, smallWidth, smallHeight));
            // very bright light turns white, as on film
            float over = TornadoMath.max(0f, TornadoMath.max(red, TornadoMath.max(green, blue)) - 1.3f) * 0.25f;
            // the night is a dark blue, not nothing
            float mx = (x - view.get(13)) / width;
            float my = (y - height * 0.5f) / width;
            float night = 0.0035f * TornadoMath.max(0f, 1f - 2.2f * (mx * mx + my * my));
            int h = (x * 374761393 + y * 668265263) * 1274126177;
            float grain = (((h ^ (h >>> 15)) & 255) / 255f - 0.5f) * 0.008f; // or dark parts would show steps
            int r = develop(red + over + 0.35f * night, grain);
            int g = develop(green + over + 0.55f * night, grain);
            int b = develop(blue + over + 1.3f * night, grain);
            picture.set(id, 0xff000000 | b << 16 | g << 8 | r);
        }
    }
}
