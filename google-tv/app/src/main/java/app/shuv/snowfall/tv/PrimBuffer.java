package app.shuv.snowfall.tv;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Zero-allocation dynamic buffer of instanced GPU SDF primitives (12 floats = 48 bytes per instance).
 * Matches snowfall.wgsl / GlShaders:
 *   p0: (ax, ay, bx, by)
 *   p1: (r1, r2, blur, kind)  where kind: 0 = capsule, 1 = oval/flake, 2 = volumetric bulb
 *   color: (r, g, b, alpha)
 */
public final class PrimBuffer {
    public static final int FLOATS_PER_PRIM = 12;
    public static final int BYTES_PER_PRIM = FLOATS_PER_PRIM * 4;

    private float[] data;
    private int count;
    private FloatBuffer nativeBuf;

    public PrimBuffer(int initialCapacity) {
        int cap = Math.max(256, initialCapacity);
        this.data = new float[cap * FLOATS_PER_PRIM];
        this.nativeBuf = allocNative(cap);
    }

    public void clear() {
        this.count = 0;
    }

    public int count() {
        return count;
    }

    public float[] rawArray() {
        return data;
    }

    private void ensure(int needed) {
        int currentCap = data.length / FLOATS_PER_PRIM;
        if (needed <= currentCap) return;
        int nextCap = Math.max(needed, currentCap * 2);
        float[] next = new float[nextCap * FLOATS_PER_PRIM];
        System.arraycopy(data, 0, next, 0, count * FLOATS_PER_PRIM);
        data = next;
        nativeBuf = allocNative(nextCap);
    }

    private static FloatBuffer allocNative(int primCap) {
        return ByteBuffer.allocateDirect(primCap * BYTES_PER_PRIM)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer();
    }

    public void capsule(float x1, float y1, float x2, float y2, float thickness, int hexRgb, float alpha) {
        capsuleRgb(
            x1, y1, x2, y2, thickness,
            ((hexRgb >> 16) & 255) / 255f,
            ((hexRgb >> 8) & 255) / 255f,
            (hexRgb & 255) / 255f,
            alpha
        );
    }

    public void capsuleRgb(
        float x1, float y1, float x2, float y2, float thickness,
        float r, float g, float b, float alpha
    ) {
        ensure(count + 1);
        int o = count * FLOATS_PER_PRIM;
        data[o] = x1;
        data[o + 1] = y1;
        data[o + 2] = x2;
        data[o + 3] = y2;
        data[o + 4] = thickness * 0.5f;
        data[o + 5] = 0f;
        data[o + 6] = 0.9f;
        data[o + 7] = 0f;
        data[o + 8] = r;
        data[o + 9] = g;
        data[o + 10] = b;
        data[o + 11] = alpha;
        count++;
    }

    public void oval(float x, float y, float rx, float ry, int hexRgb, float alpha, float blur) {
        ovalRgb(
            x, y, rx, ry,
            ((hexRgb >> 16) & 255) / 255f,
            ((hexRgb >> 8) & 255) / 255f,
            (hexRgb & 255) / 255f,
            alpha, blur
        );
    }

    public void ovalRgb(
        float x, float y, float rx, float ry,
        float r, float g, float b, float alpha, float blur
    ) {
        ensure(count + 1);
        int o = count * FLOATS_PER_PRIM;
        data[o] = x;
        data[o + 1] = y;
        data[o + 2] = 0f;
        data[o + 3] = 0f;
        data[o + 4] = rx;
        data[o + 5] = ry;
        data[o + 6] = blur;
        data[o + 7] = 1f;
        data[o + 8] = r;
        data[o + 9] = g;
        data[o + 10] = b;
        data[o + 11] = alpha;
        count++;
    }

    public void crystalFlake(
        float x, float y, float radius, float angleRad,
        int hexRgb, float alpha
    ) {
        ensure(count + 1);
        int o = count * FLOATS_PER_PRIM;
        data[o] = x;
        data[o + 1] = y;
        data[o + 2] = angleRad;
        data[o + 3] = 1.0f; // Flags 6-fold dendritic ice crystal SDF in FS_PRIM!
        data[o + 4] = radius;
        data[o + 5] = radius;
        data[o + 6] = 0.8f;
        data[o + 7] = 1f;
        data[o + 8] = ((hexRgb >> 16) & 255) / 255f;
        data[o + 9] = ((hexRgb >> 8) & 255) / 255f;
        data[o + 10] = (hexRgb & 255) / 255f;
        data[o + 11] = alpha;
        count++;
    }

    public void bulb(
        float x, float y, float rx, float ry,
        float halo, float power,
        float r, float g, float b, float glow
    ) {
        ensure(count + 1);
        int o = count * FLOATS_PER_PRIM;
        data[o] = x;
        data[o + 1] = y;
        data[o + 2] = halo;
        data[o + 3] = power;
        data[o + 4] = rx;
        data[o + 5] = ry;
        data[o + 6] = 0f;
        data[o + 7] = 2f;
        data[o + 8] = r;
        data[o + 9] = g;
        data[o + 10] = b;
        data[o + 11] = glow;
        count++;
    }

    public FloatBuffer toNativeBuffer() {
        nativeBuf.clear();
        nativeBuf.put(data, 0, count * FLOATS_PER_PRIM);
        nativeBuf.flip();
        return nativeBuf;
    }
}
