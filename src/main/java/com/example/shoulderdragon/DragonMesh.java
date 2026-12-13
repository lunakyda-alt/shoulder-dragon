package com.example.shoulderdragon;

/**
 * Своя гладкая 3D-модель дракончика, построенная из колец и перепонок (без кубиков Minecraft).
 * Координаты в пикселях: y вверх, нос в сторону -z, лапы стоят на y=0.
 * Класс не зависит от игры, поэтому форму можно проверить отдельно.
 */
public final class DragonMesh {
    /** Получает вершины четырёхугольников (по четыре подряд). */
    public interface Out {
        void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v, int argb, boolean glow);
    }

    /** mood: 0 спокоен, 1 радуется, 2 злится, 3 влюблён, 4 грустит, 5 смеётся. */
    public record Pose(float time, float open, boolean sleeping, int mood, float lookYaw, float lookPitch) {
        public boolean happy() {
            return mood == 1;
        }
    }

    public record Style(int body, int eyes, int hat, int neck, boolean glasses) {}

    private record V(float x, float y, float z) {
        V add(V o) { return new V(x + o.x, y + o.y, z + o.z); }
        V add(float a, float b, float c) { return new V(x + a, y + b, z + c); }
        V sub(V o) { return new V(x - o.x, y - o.y, z - o.z); }
        V mul(float s) { return new V(x * s, y * s, z * s); }
        float dot(V o) { return x * o.x + y * o.y + z * o.z; }
        V cross(V o) { return new V(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }
        V norm() {
            float l = (float) Math.sqrt(dot(this));
            return l < 1e-5f ? new V(0, 1, 0) : mul(1 / l);
        }
        V lerp(V o, float t) { return add(o.sub(this).mul(t)); }
    }

    private final Out out;

    private DragonMesh(Out out) {
        this.out = out;
    }

    private static float sin(float a) { return (float) Math.sin(a); }
    private static float cos(float a) { return (float) Math.cos(a); }

    public static int mix(int a, int b, float t) {
        int r = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int x = (a >>> shift) & 255;
            int y = (b >>> shift) & 255;
            r |= Math.round(x + (y - x) * t) << shift;
        }
        return r;
    }

    public static void build(Out out, Pose pose, Style style) {
        new DragonMesh(out).dragon(pose, style);
    }

    // ---------- базовые фигуры ----------

    private void put(V p, V n, float u, float v, int color, boolean glow) {
        out.vertex(p.x, p.y, p.z, n.x, n.y, n.z, u, v, color, glow);
    }

    private void flat(V a, V b, V c, V d, int color) {
        V n = b.sub(a).cross(d.sub(a)).norm();
        put(a, n, 0.08f, 0.08f, color, false);
        put(b, n, 0.17f, 0.08f, color, false);
        put(c, n, 0.17f, 0.17f, color, false);
        put(d, n, 0.08f, 0.17f, color, false);
    }

    private void tri(V a, V b, V c, int color) {
        flat(a, b, c, c, color);
    }

    /** Гладкая труба по точкам. belly меняет цвет нижней стороны. */
    private void tube(V[] p, float[] rx, float[] ry, int color, int belly, int sides) {
        int rings = p.length;
        V[][] pos = new V[rings][sides + 1];
        V[][] nor = new V[rings][sides + 1];
        V right = new V(1, 0, 0);
        for (int i = 0; i < rings; i++) {
            V t = p[Math.min(i + 1, rings - 1)].sub(p[Math.max(i - 1, 0)]).norm();
            right = right.sub(t.mul(right.dot(t))).norm();
            V up = right.cross(t).norm();
            if (i == 0 && up.y < 0) up = up.mul(-1);
            for (int s = 0; s <= sides; s++) {
                float a = (float) (Math.PI * 2 * s / sides);
                pos[i][s] = p[i].add(right.mul(cos(a) * rx[i])).add(up.mul(sin(a) * ry[i]));
                nor[i][s] = right.mul(cos(a) / Math.max(rx[i], 0.05f)).add(up.mul(sin(a) / Math.max(ry[i], 0.05f))).norm();
            }
        }
        for (int i = 0; i < rings - 1; i++) {
            for (int s = 0; s < sides; s++) {
                int[][] corners = {{i, s}, {i, s + 1}, {i + 1, s + 1}, {i + 1, s}};
                float midY = (nor[i][s].y + nor[i][s + 1].y) / 2;
                int c;
                if (midY < -0.6f) {
                    c = i % 2 == 0 ? belly : mix(belly, 0xFF000000, 0.22f); // брюшные пластины
                } else {
                    c = mix(color, 0xFF000000, noise(i, s) * 0.2f + Math.max(0, midY) * 0.14f);
                    c = mix(c, 0xFFFFFFFF, Math.max(0, -midY) * 0.12f);
                }
                // половина гладкой нормали и половина нормали грани: форма выглядит вырезанной, а не слепленной
                V face = pos[i][s + 1].sub(pos[i][s]).cross(pos[i + 1][s].sub(pos[i][s])).norm();
                if (face.dot(nor[i][s]) < 0) face = face.mul(-1);
                for (int k = 0; k < 4; k++) {
                    int ri = corners[k][0];
                    int si = corners[k][1];
                    put(pos[ri][si], nor[ri][si].lerp(face, 0.6f).norm(), (k == 1 || k == 2) ? 0.25f : 0f,
                            k >= 2 ? 0.25f : 0f, c, false);
                }
            }
        }
    }

    private static float noise(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h >>> 16) & 255) / 255f;
    }

    /** Выступающие чешуйки внахлёст по спине и бокам. */
    private void scales(V[] path, float[] rx, float[] ry, int color) {
        for (int i = 2; i < path.length - 2; i++) {
            if (rx[i] < 0.8f) continue; // на тонком хвосте чешуйки выглядят как шерсть
            V t = path[i + 1].sub(path[i - 1]).norm(); // от хвоста к голове
            V right = new V(1, 0, 0);
            right = right.sub(t.mul(right.dot(t))).norm();
            V up = right.cross(t).norm();
            if (up.y < 0) up = up.mul(-1);
            float step = path[i + 1].sub(path[i]).dot(t);
            float length = Math.max(step * 2.1f, rx[i] * 0.55f);
            int count = 9;
            for (int k = 0; k < count; k++) {
                float a = (float) (-0.15 + Math.PI * 1.3 * (k + (i % 2) * 0.5f) / count);
                V n = right.mul(cos(a)).add(up.mul(sin(a)));
                V side = right.mul(-sin(a)).add(up.mul(cos(a)));
                V base = path[i].add(right.mul(cos(a) * rx[i])).add(up.mul(sin(a) * ry[i]));
                float w = Math.min(rx[i] * 0.24f, 0.55f);
                V front = base.add(t.mul(length * 0.45f)).add(n.mul(0.02f));
                V tail = base.add(t.mul(-length * 0.55f)).add(n.mul(0.1f + rx[i] * 0.07f));
                int c = mix(color, 0xFF000000, 0.05f + noise(k, i) * 0.22f);
                int tip = mix(color, 0xFFFFFFFF, 0.2f);
                tri(front, base.add(side.mul(w)).add(n.mul(0.05f)), tail, c);
                tri(front, tail, base.add(side.mul(-w)).add(n.mul(0.05f)), mix(c, tip, 0.3f));
            }
        }
    }

    /** Ребристый рог. */
    private void horn(V[] p, float r0, int color) {
        for (int i = 0; i < p.length - 1; i++) {
            float a = r0 * (1 - i / (float) (p.length - 1));
            float b = r0 * (1 - (i + 1) / (float) (p.length - 1));
            V mid = p[i].lerp(p[i + 1], 0.3f);
            int c = mix(color, 0xFF3A2E28, 0.15f + 0.45f * i / p.length);
            tube(new V[] {p[i], mid}, a * 1.18f, a * 0.92f, c, 7);
            tube(new V[] {mid, p[i + 1]}, a * 0.92f, Math.max(b, 0.03f), mix(c, 0xFFFFFFFF, 0.14f), 7);
        }
    }

    private void tube(V[] p, float r0, float r1, int color, int sides) {
        float[] r = new float[p.length];
        for (int i = 0; i < p.length; i++) r[i] = r0 + (r1 - r0) * i / (p.length - 1);
        tube(p, r, r, color, color, sides);
    }

    /** Эллипсоид. */
    private void ball(V c, float rx, float ry, float rz, int color, boolean glow) {
        int lat = 6, lon = 8;
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                int[][] q = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                for (int[] k : q) {
                    float a = (float) (Math.PI * k[0] / lat - Math.PI / 2);
                    float b = (float) (Math.PI * 2 * k[1] / lon);
                    V n = new V(cos(a) * cos(b), sin(a), cos(a) * sin(b));
                    put(c.add(n.x * rx, n.y * ry, n.z * rz), n, 0.1f, 0.1f, color, glow);
                }
            }
        }
    }

    /** Плавная кривая через опорные точки (Catmull-Rom). */
    private static V[] smooth(V[] k, int steps) {
        V[] r = new V[(k.length - 1) * steps + 1];
        for (int i = 0; i < r.length; i++) {
            int s = Math.min(i / steps, k.length - 2);
            float t = (i - s * steps) / (float) steps;
            V a = k[Math.max(s - 1, 0)], b = k[s], c = k[s + 1], d = k[Math.min(s + 2, k.length - 1)];
            float t2 = t * t, t3 = t2 * t;
            r[i] = b.mul(2).add(c.sub(a).mul(t))
                    .add(a.mul(2).sub(b.mul(5)).add(c.mul(4)).sub(d).mul(t2))
                    .add(b.mul(3).sub(a).sub(c.mul(3)).add(d).mul(t3)).mul(0.5f);
        }
        return r;
    }

    private static float[] smooth(float[] k, int steps) {
        float[] r = new float[(k.length - 1) * steps + 1];
        for (int i = 0; i < r.length; i++) {
            int s = Math.min(i / steps, k.length - 2);
            float t = (i - s * steps) / (float) steps;
            r[i] = k[s] + (k[s + 1] - k[s]) * t;
        }
        return r;
    }

    /**
     * Хвост, обвитый вокруг цели. Ось y вверх, центр в ногах цели, единицы: пиксели.
     * grow от 0 до 1: насколько уже обвился.
     */
    public static void coil(Out out, float radius, float height, float grow, float time, int color) {
        DragonMesh mesh = new DragonMesh(out);
        int steps = Math.max(2, Math.round(72 * grow));
        V[] p = new V[steps + 1];
        float[] r = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float t = i / 72f;
            float a = t * 3.2f * (float) (Math.PI * 2) + time * 0.15f;
            p[i] = new V(cos(a) * radius, 0.1f * height + t * height * 0.8f, sin(a) * radius);
            // толщина растёт к дракону и сходит на нет к кончику
            r[i] = 0.35f + 1.5f * (i / (float) steps);
        }
        mesh.tube(p, r, r, color, mix(color, 0xFFF2E6D0, 0.45f), 8);
        for (int i = 3; i < steps; i += 3) {
            V n = new V(p[i].x, 0, p[i].z).norm();
            V base = p[i].add(n.mul(r[i] * 0.9f));
            mesh.tri(base.add(0, -0.7f, 0), base.add(n.mul(1.2f)).add(0, 0.3f, 0), base.add(0, 0.7f, 0),
                    mix(color, 0xFF101014, 0.5f));
        }
    }

    // ---------- дракон ----------

    private void dragon(Pose pose, Style style) {
        float time = pose.time();
        float open = pose.open();
        boolean sleeping = pose.sleeping();
        boolean flying = open > 0.5f;

        int body = style.body();
        int belly = mix(body, 0xFFF2E6D0, 0.45f);
        int dark = mix(body, 0xFF101014, 0.45f);
        int membrane = mix(body, 0xFF3A0F28, 0.35f);
        int bone = 0xFFD9CFBC;

        float breathe = sin(time * 0.09f) * 0.12f;
        float drop = sleeping ? -2.2f : 0f;
        float wag = sin(time * 0.1f);
        float curl = sleeping ? 1f : 0f;
        float yaw = sleeping ? 0.9f : pose.lookYaw() + sin(time * 0.045f) * 0.08f;
        float pitch = sleeping ? 0.5f : pose.lookPitch() + sin(time * 0.07f) * 0.04f;
        int mood = pose.mood();
        if (mood == 2) {          // злится: трясёт головой и опускает её
            yaw += sin(time * 1.7f) * 0.14f;
            pitch += 0.28f;
        } else if (mood == 3) {   // влюблён: покачивается
            yaw += sin(time * 0.3f) * 0.35f;
            pitch -= 0.15f;
        } else if (mood == 4) {   // грустит: голова вниз
            pitch = 0.75f;
        } else if (mood == 5) {   // смеётся
            pitch += -0.25f + sin(time * 1.4f) * 0.22f;
        }

        // основание головы: шея тянется вслед за взглядом, во сне опускается
        V headAt = sleeping ? new V(2.6f, 3.4f, -6.2f)
                : new V(-sin(yaw) * 1.2f, (flying ? 9.8f : 12.2f) + breathe - sin(pitch) * 1.2f, flying ? -9f : -6.6f);

        V[] spine = {
                new V(curl * 8f + wag * 1.6f, 1.4f + (flying ? 2.6f : 0) + drop * 0.3f, 16.5f - curl * 8),
                new V(curl * 6f + wag * 1.1f, 1.0f + (flying ? 2.8f : 0) + drop * 0.3f, 13.5f - curl * 3.5f),
                new V(curl * 3f + wag * 0.5f, 2.0f + (flying ? 2.6f : 0) + drop * 0.4f, 9.8f - curl),
                new V(wag * 0.15f, 4.2f + drop * 0.8f, 5.8f),
                new V(0, 5.2f + drop, 2.6f),
                new V(0, 5.9f + drop + breathe, -0.4f),
                new V(0, 6.6f + drop + breathe, -2.8f),
                new V(headAt.x * 0.3f, (6.6f + drop) * 0.4f + headAt.y * 0.6f, -4.8f + (flying ? -1f : 0)),
                headAt,
        };
        float[] rx = {0.12f, 0.4f, 0.8f, 1.4f, 2.2f, 2.5f, 2.2f, 1.15f, 1.1f};
        float[] ry = {0.12f, 0.4f, 0.8f, 1.45f, 2.25f, 2.7f, 2.4f, 1.3f, 1.15f};
        V[] path = smooth(spine, 4);
        float[] prx = smooth(rx, 4);
        float[] pry = smooth(ry, 4);
        tube(path, prx, pry, body, belly, 11);
        scales(path, prx, pry, body);

        // шипы вдоль спины
        for (int i = 4; i < path.length - 2; i += 2) {
            float h = 0.45f + pry[i] * 0.42f;
            V base = path[i].add(0, pry[i] * 0.85f, 0);
            V tipPoint = base.add(0, h, h * 0.75f);
            V a = base.add(0, 0, -h * 0.55f);
            V b = base.add(0, 0, h * 0.55f);
            tri(a, tipPoint, b.add(0.18f, 0, 0), dark);
            tri(a, tipPoint, b.add(-0.18f, 0, 0), dark);
        }

        // лопасть на конце хвоста
        V end = path[0];
        V back = end.sub(path[3]).norm();
        V side = back.cross(new V(0, 1, 0)).norm();
        V mid = end.add(back.mul(1.2f));
        tri(path[2], mid.add(side.mul(1.5f)), end.add(back.mul(3.2f)), membrane);
        tri(path[2], mid.add(side.mul(-1.5f)), end.add(back.mul(3.2f)), membrane);

        legs(body, dark, bone, drop, flying, sleeping);
        for (int s = -1; s <= 1; s += 2) wing(s, open, pose, drop + breathe, body, membrane, bone);
        if (mood == 4) headAt = headAt.add(0, -2.6f, 0);
        head(headAt, yaw, pitch, body, belly, dark, bone, style, sleeping, mood == 1 || mood == 2 || mood == 5);
        neckItem(path, prx, pry, style.neck());
    }

    private void legs(int body, int dark, int bone, float drop, boolean flying, boolean sleeping) {
        for (int s = -1; s <= 1; s += 2) {
            for (int rear = 0; rear <= 1; rear++) {
                boolean hind = rear == 1;
                V hip = new V(s * 1.7f, (hind ? 4.8f : 5.4f) + drop, hind ? 3.2f : -2.2f);
                V knee, foot;
                if (flying) {
                    knee = hip.add(s * 0.5f, -1.8f, hind ? 1.6f : 0.6f);
                    foot = knee.add(0, -0.5f, 2f);
                } else if (sleeping) {
                    knee = hip.add(s * 1.2f, -1.2f, -0.8f);
                    foot = new V(s * 2.6f, 0.35f, knee.z - 1.6f);
                } else {
                    knee = hip.add(s * 0.9f, -2.2f, hind ? -1.6f : 0.5f);
                    foot = new V(s * 2.5f, 0.45f, hind ? 3.0f : -3.0f);
                }
                tube(new V[] {hip, hip.lerp(knee, 0.5f), knee}, hind ? 1.35f : 0.95f, hind ? 0.7f : 0.55f, body, 8);
                tube(new V[] {knee, knee.lerp(foot, 0.5f), foot}, hind ? 0.7f : 0.55f, 0.4f, body, 8);
                ball(foot.add(0, 0, -0.3f), 0.6f, 0.4f, 0.8f, dark, false);
                for (int t = -1; t <= 1; t++) {
                    V toe = foot.add(t * 0.4f, 0, -0.8f);
                    V claw = foot.add(t * 0.65f, -0.35f, -1.6f);
                    tri(toe.add(-0.18f, 0, 0), toe.add(0.18f, 0, 0), claw, bone);
                    tri(toe.add(0, 0.2f, 0), toe.add(0, -0.15f, 0), claw, bone);
                }
            }
        }
    }

    private void wing(int s, float open, Pose pose, float lift, int body, int membrane, int bone) {
        // сложенное и раскрытое положение: локоть, запястье, три пальца, крепление у спины
        float[][] folded = {{1.6f, 3.2f, 1.8f}, {2.6f, 6.4f, -0.4f}, {3.4f, 2.0f, 8.6f}, {3.2f, 0.8f, 6.4f},
                {2.6f, -0.2f, 4.4f}, {0.2f, -0.6f, 4.2f}};
        float[][] spread = {{5.2f, 2.4f, -1.2f}, {10f, 3.2f, -2f}, {19f, 2.2f, 0.4f}, {15.5f, 0.6f, 6f},
                {9.5f, -0.2f, 8f}, {0.3f, -0.8f, 5.5f}};
        if (pose.mood() == 4) open *= 0.3f;                    // грусть: крылья опущены
        if (pose.mood() == 2) open = Math.max(open, 0.7f);    // злость: крылья расправлены
        float speed = pose.happy() ? 1.3f : 0.55f;
        float flap = sin(pose.time() * speed) * 0.62f * open;
        float outer = sin(pose.time() * speed - 0.9f) * 0.4f * open;
        if (pose.happy() && open < 0.5f) flap = sin(pose.time() * speed) * 0.35f;

        V shoulder = new V(s * 1.7f, 7.6f + lift, -1.6f);
        V[] p = new V[6];
        for (int i = 0; i < 6; i++) {
            float x = folded[i][0] + (spread[i][0] - folded[i][0]) * open;
            float y = folded[i][1] + (spread[i][1] - folded[i][1]) * open;
            float z = folded[i][2] + (spread[i][2] - folded[i][2]) * open;
            float angle = flap + outer * Math.min(1f, Math.max(0f, (x - 7f) / 10f));
            float fx = x * cos(angle) - y * sin(angle);
            float fy = x * sin(angle) + y * cos(angle);
            p[i] = shoulder.add(s * fx, fy, z);
        }
        V elbow = p[0], wrist = p[1], anchor = p[5];

        tube(new V[] {shoulder, shoulder.lerp(elbow, 0.5f), elbow}, 0.75f, 0.45f, body, 7);
        tube(new V[] {elbow, elbow.lerp(wrist, 0.5f), wrist}, 0.45f, 0.32f, body, 7);
        for (int f = 2; f <= 4; f++) {
            V bend = wrist.lerp(p[f], 0.5f).add(0, 0.5f * open, -0.3f);
            tube(new V[] {wrist, bend, p[f]}, 0.26f, 0.06f, body, 5);
        }
        V claw = wrist.add(s * 0.5f, 1.4f, -0.9f);
        tri(wrist.add(-0.25f, 0, 0), wrist.add(0.25f, 0, 0), claw, bone);
        tri(wrist.add(0, 0, -0.25f), wrist.add(0, 0, 0.25f), claw, bone);

        // перепонка с зубчатым краем
        V[] edge = {p[2], p[3], p[4], anchor};
        for (int i = 0; i < edge.length - 1; i++) {
            V a = edge[i], b = edge[i + 1];
            V hub = i < 2 ? wrist : elbow;
            V dip = a.lerp(b, 0.5f).lerp(hub, 0.2f);
            V q1 = a.lerp(dip, 0.5f).lerp(hub, 0.04f);
            V q2 = dip.lerp(b, 0.5f).lerp(hub, 0.04f);
            int c = i % 2 == 0 ? membrane : mix(membrane, 0xFF000000 | 0x202028, 0.2f);
            tri(hub, a, q1, c);
            tri(hub, q1, dip, c);
            tri(hub, dip, q2, c);
            tri(hub, q2, b, c);
            // жилки
            int vein = mix(membrane, 0xFFFFC8D0, 0.22f);
            for (V end : new V[] {q1, dip, q2}) {
                V half = hub.lerp(end, 0.55f);
                tube(new V[] {hub, half, end.lerp(hub, 0.04f)}, 0.09f, 0.02f, vein, 3);
            }
        }
        tri(wrist, elbow, p[4], membrane);
        tri(elbow, shoulder, anchor, membrane);
    }

    /** Поворот точки головы: сначала наклон, потом поворот. */
    private static V turn(V at, float yaw, float pitch, float x, float y, float z) {
        float cp = cos(pitch), sp = sin(pitch);
        float y1 = y * cp + z * sp;
        float z1 = -y * sp + z * cp;
        float cy = cos(yaw), sy = sin(yaw);
        return at.add(x * cy + z1 * sy, y1, -x * sy + z1 * cy);
    }

    private void head(V at, float yaw, float pitch, int body, int belly, int dark, int bone,
                      Style style, boolean sleeping, boolean happy) {
        java.util.function.Function<float[], V> h = k -> turn(at, yaw, pitch, k[0], k[1], k[2]);
        V[] skull = {h.apply(new float[] {0, 0, 0.8f}), h.apply(new float[] {0, 0.3f, -0.6f}),
                h.apply(new float[] {0, 0.35f, -2f}), h.apply(new float[] {0, 0, -3.4f}),
                h.apply(new float[] {0, -0.1f, -5f}), h.apply(new float[] {0, -0.15f, -5.7f})};
        tube(skull, new float[] {1.0f, 1.75f, 1.6f, 0.95f, 0.75f, 0.2f},
                new float[] {1.0f, 1.45f, 1.3f, 0.75f, 0.6f, 0.15f}, body, body, 12);
        // нижняя челюсть приоткрывается, когда дракончик радуется
        float jaw = happy ? 0.9f : 0.15f;
        V[] chin = {h.apply(new float[] {0, -0.6f, 0}), h.apply(new float[] {0, -1f - jaw * 0.3f, -1.8f}),
                h.apply(new float[] {0, -0.9f - jaw * 0.7f, -3.6f}), h.apply(new float[] {0, -0.8f - jaw, -5f})};
        tube(chin, new float[] {1.2f, 1.05f, 0.7f, 0.2f}, new float[] {0.7f, 0.5f, 0.35f, 0.15f}, belly, belly, 10);

        for (int s = -1; s <= 1; s += 2) {
            // большие изогнутые рога и малые шипы у щёк
            horn(smooth(new V[] {h.apply(new float[] {s * 0.9f, 1f, -0.6f}), h.apply(new float[] {s * 1.5f, 2.2f, 1f}),
                    h.apply(new float[] {s * 1.8f, 2.5f, 2.8f}), h.apply(new float[] {s * 1.7f, 3.4f, 4.2f})}, 2),
                    0.58f, bone);
            // костяные шипы на щеках и под челюстью, ряд зубов
            for (int k = 0; k < 3; k++) {
                float z = 0.2f - k * 0.8f;
                tri(h.apply(new float[] {s * 1.5f, -0.3f, z}), h.apply(new float[] {s * 1.5f, -0.7f, z - 0.4f}),
                        h.apply(new float[] {s * 2.2f, -1.0f, z + 1.1f}), mix(bone, body, 0.35f));
            }
            for (int k = 0; k < 5; k++) {
                float z = -4.7f + k * 0.55f;
                float x = s * (0.68f + k * 0.09f);
                tri(h.apply(new float[] {x, -0.4f, z}), h.apply(new float[] {x, -0.4f, z + 0.35f}),
                        h.apply(new float[] {x, -0.85f, z + 0.15f}), 0xFFF4F0E4);
            }
            tube(new V[] {h.apply(new float[] {s * 1.3f, 0.2f, -0.2f}), h.apply(new float[] {s * 2.1f, 0.3f, 0.9f}),
                    h.apply(new float[] {s * 2.5f, 0.6f, 2f})}, 0.32f, 0.02f, bone, 6);
            // клыки
            tri(h.apply(new float[] {s * 0.65f, -0.45f, -4.6f}), h.apply(new float[] {s * 0.55f, -0.45f, -4.1f}),
                    h.apply(new float[] {s * 0.62f, -1.2f, -4.4f}), 0xFFF4F0E4);
            // ноздри
            ball(h.apply(new float[] {s * 0.4f, 0.4f, -5f}), 0.18f, 0.14f, 0.18f, dark, false);
            // надбровья и глаза
            tube(new V[] {h.apply(new float[] {s * 1.1f, 1.25f, -2.8f}), h.apply(new float[] {s * 1.55f, 1.3f, -1.7f}),
                    h.apply(new float[] {s * 1.6f, 1.5f, -0.4f})}, 0.28f, 0.1f, dark, 6);
            V eye = h.apply(new float[] {s * 1.45f, 0.6f, -1.85f});
            if (sleeping) {
                ball(eye, 0.3f, 0.08f, 0.5f, dark, false);
            } else {
                ball(eye, 0.38f, 0.45f, 0.55f, style.eyes(), true);
                ball(h.apply(new float[] {s * 1.8f, 0.6f, -1.95f}), 0.08f, 0.36f, 0.1f, 0xFF140A18, true);
            }
        }
        hat(h, style.hat());
        if (style.glasses()) glasses(h);
    }

    private V[] circle(java.util.function.Function<float[], V> h, float cx, float cy, float cz, float r, boolean upright) {
        V[] p = new V[17];
        for (int i = 0; i < p.length; i++) {
            float a = (float) (Math.PI * 2 * i / 16);
            p[i] = upright ? h.apply(new float[] {cx + cos(a) * r, cy + sin(a) * r, cz})
                    : h.apply(new float[] {cx + cos(a) * r, cy, cz + sin(a) * r});
        }
        return p;
    }

    private void glasses(java.util.function.Function<float[], V> h) {
        int frame = 0xFF17171C;
        for (int s = -1; s <= 1; s += 2) {
            tube(circle(h, s * 0.95f, 0.7f, -3.1f, 0.62f, true), 0.13f, 0.13f, frame, 5);
            tube(new V[] {h.apply(new float[] {s * 1.55f, 0.75f, -3.1f}), h.apply(new float[] {s * 1.85f, 0.8f, -1.8f}),
                    h.apply(new float[] {s * 1.7f, 0.8f, -0.2f})}, 0.1f, 0.1f, frame, 5);
        }
        tube(new V[] {h.apply(new float[] {-0.35f, 0.8f, -3.1f}), h.apply(new float[] {0, 1.3f, -3.1f}),
                h.apply(new float[] {0.35f, 0.8f, -3.1f})}, 0.1f, 0.1f, frame, 5);
    }

    /** hat: 0 нет, 1 кепка, 2 корона, 3 колпак Санты. */
    private void hat(java.util.function.Function<float[], V> h, int hat) {
        if (hat == 1) {
            int blue = 0xFF2C60C8;
            tube(new V[] {h.apply(new float[] {0, 1.25f, -0.8f}), h.apply(new float[] {0, 1.9f, -0.8f}),
                    h.apply(new float[] {0, 2.35f, -0.8f})}, new float[] {1.5f, 1.25f, 0.15f},
                    new float[] {1.5f, 1.25f, 0.15f}, blue, blue, 10);
            flat(h.apply(new float[] {-1.1f, 1.55f, -1.9f}), h.apply(new float[] {1.1f, 1.55f, -1.9f}),
                    h.apply(new float[] {0.8f, 1.35f, -3.7f}), h.apply(new float[] {-0.8f, 1.35f, -3.7f}), blue);
            ball(h.apply(new float[] {0, 2.45f, -0.8f}), 0.25f, 0.2f, 0.25f, 0xFFEEEEF4, false);
        } else if (hat == 2) {
            int gold = 0xFFFAC428;
            tube(circle(h, 0, 1.55f, -0.9f, 1.1f, false), 0.25f, 0.25f, gold, 6);
            for (int i = 0; i < 6; i++) {
                float a = (float) (Math.PI * 2 * i / 6);
                float x = cos(a) * 1.1f, z = -0.9f + sin(a) * 1.1f;
                tube(new V[] {h.apply(new float[] {x, 1.6f, z}), h.apply(new float[] {x * 1.08f, 2.4f, z}),
                        h.apply(new float[] {x * 1.16f, 3f, z})}, 0.3f, 0.03f, gold, 5);
            }
            ball(h.apply(new float[] {0, 1.55f, -2.05f}), 0.25f, 0.3f, 0.2f, 0xFFE0283C, true);
        } else if (hat == 3) {
            int red = 0xFFC8222E;
            tube(circle(h, 0, 1.4f, -0.8f, 1.2f, false), 0.38f, 0.38f, 0xFFF2F2F6, 6);
            tube(smooth(new V[] {h.apply(new float[] {0, 1.4f, -0.8f}), h.apply(new float[] {0, 2.9f, -0.5f}),
                    h.apply(new float[] {0, 3.7f, 0.7f}), h.apply(new float[] {0, 3.3f, 2.1f})}, 3), 1.2f, 0.12f, red, 10);
            ball(h.apply(new float[] {0, 3.2f, 2.3f}), 0.5f, 0.5f, 0.5f, 0xFFF2F2F6, false);
        }
    }

    /** neck: 0 нет, 1 ошейник, 2 шарфик. */
    private void neckItem(V[] path, float[] rx, float[] ry, int neck) {
        if (neck == 0) return;
        int i = path.length - 8; // основание шеи
        V c = path[i];
        V t = path[i + 1].sub(path[i - 1]).norm();
        V right = new V(1, 0, 0);
        V up = right.cross(t).norm();
        if (up.y < 0) up = up.mul(-1);
        V[] ring = new V[17];
        for (int k = 0; k < ring.length; k++) {
            float a = (float) (Math.PI * 2 * k / 16);
            ring[k] = c.add(right.mul(cos(a) * (rx[i] + 0.15f))).add(up.mul(sin(a) * (ry[i] + 0.15f)));
        }
        if (neck == 1) {
            tube(ring, 0.3f, 0.3f, 0xFFC4222C, 6);
            ball(c.add(up.mul(-ry[i] - 0.65f)), 0.45f, 0.5f, 0.3f, 0xFFFAC428, false);
        } else {
            tube(ring, 0.6f, 0.6f, 0xFF28965A, 7);
            V start = c.add(right.mul(rx[i] + 0.4f));
            for (int k = 0; k < 4; k++) {
                V a = start.add(0.25f * k, -1.1f * k, 0.45f * k);
                V b = start.add(0.25f * (k + 1), -1.1f * (k + 1), 0.45f * (k + 1));
                flat(a.add(0, 0, -0.6f), a.add(0, 0, 0.6f), b.add(0, 0, 0.6f), b.add(0, 0, -0.6f),
                        k % 2 == 0 ? 0xFFEBEBEB : 0xFF28965A);
            }
        }
    }
}
