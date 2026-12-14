package com.example.shoulderdragon;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Форма молний вокруг цели. Чистая математика, без классов игры. */
public final class Bolts {
    /** Ломаная из точек {x, y, z}; scale толщина, alpha яркость. */
    public record Bolt(List<double[]> points, float scale, float alpha) {}

    /** time в тиках, width и height размеры цели. Начало координат у её ног. */
    public static List<Bolt> make(float time, double width, double height) {
        List<Bolt> bolts = new ArrayList<>();
        double radius = width * 0.72;
        for (int i = 0; i < 4; i++) {
            // каждая молния живёт несколько тиков и гаснет, сменяются по очереди
            float local = time / 5f + i * 0.27f;
            long generation = (long) Math.floor(local);
            float age = local - generation;
            float alpha = age < 0.55f ? 1f : (1f - age) / 0.45f;
            // мерцание
            if (((long) (time * 1.5f) + i) % 5 == 0) alpha *= 0.55f;
            Random random = new Random(generation * 9973L + i * 131L);
            Random shiver = new Random((long) (time * 0.9f) * 31L + i);

            double a = random.nextDouble() * Math.PI * 2;
            double b = a + (random.nextBoolean() ? 1 : -1) * (2.0 + random.nextDouble() * 2.2);
            double low = height * (0.05 + random.nextDouble() * 0.35);
            double high = height * (0.6 + random.nextDouble() * 0.45);
            // путь идёт по кругу вокруг тела, поэтому не прячется внутри него
            List<double[]> path = new ArrayList<>();
            path.add(new double[] {a, high, radius});
            split(path, random, new double[] {a, high, radius}, new double[] {b, low, radius}, 1.0, 5);
            List<double[]> points = new ArrayList<>();
            for (double[] p : path) {
                double r = p[2] + (shiver.nextDouble() - 0.5) * 0.025;
                points.add(new double[] {Math.cos(p[0]) * r, p[1] + (shiver.nextDouble() - 0.5) * 0.025,
                        Math.sin(p[0]) * r});
            }
            bolts.add(new Bolt(points, 1f, alpha));

            for (int branch = 0; branch < 3; branch++) {
                double[] from = points.get(4 + random.nextInt(points.size() - 8));
                double length = 0.25 + random.nextDouble() * 0.4;
                double out = Math.atan2(from[2], from[0]) + (random.nextDouble() - 0.5) * 1.6;
                double[] to = {from[0] + Math.cos(out) * length, from[1] + (random.nextDouble() - 0.6) * length * 1.6,
                        from[2] + Math.sin(out) * length};
                List<double[]> twig = new ArrayList<>();
                twig.add(from);
                split(twig, random, from, to, 0.14, 3);
                bolts.add(new Bolt(twig, 0.45f, alpha * 0.85f));
            }
        }
        return bolts;
    }

    /** Изломы: середина отрезка случайно смещается, и так несколько раз. */
    private static void split(List<double[]> out, Random random, double[] from, double[] to, double jitter, int depth) {
        if (depth == 0) {
            out.add(to);
            return;
        }
        double[] middle = {(from[0] + to[0]) / 2 + (random.nextDouble() - 0.5) * jitter,
                (from[1] + to[1]) / 2 + (random.nextDouble() - 0.5) * jitter * 0.6,
                (from[2] + to[2]) / 2 + (random.nextDouble() - 0.5) * jitter * 0.3};
        split(out, random, from, middle, jitter * 0.55, depth - 1);
        split(out, random, middle, to, jitter * 0.55, depth - 1);
    }
}
