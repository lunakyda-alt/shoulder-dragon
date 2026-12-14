package com.example.shoulderdragon;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Облако частиц в форме тела. Чистая математика, без классов игры. */
public final class Cloud {
    public static final int COUNT = 3200;

    /** Точка тела (x, y, z), направление разлёта, когда гаснет (0..1), размер, оттенок. */
    public record Dot(double x, double y, double z, double vx, double vy, double vz,
                      float fade, float size, float tone) {}

    /** Коробки {x1,y1,z1,x2,y2,z2} в блоках: точки распределяются по их объёму. */
    public static List<Dot> make(double[][] boxes, long seed) {
        Random random = new Random(seed);
        double total = 0;
        for (double[] b : boxes) total += volume(b);
        List<Dot> dots = new ArrayList<>(COUNT);
        for (double[] b : boxes) {
            int share = (int) Math.round(COUNT * volume(b) / total);
            for (int i = 0; i < share; i++) {
                double x = between(random, b[0], b[3]) + random.nextGaussian() * 0.022;
                double y = between(random, b[1], b[4]) + random.nextGaussian() * 0.022;
                double z = between(random, b[2], b[5]) + random.nextGaussian() * 0.022;
                dots.add(new Dot(x, y, z, random.nextGaussian() * 0.35, 0.15 + random.nextDouble() * 0.75,
                        random.nextGaussian() * 0.35, 0.25f + random.nextFloat() * 0.75f,
                        0.018f + random.nextFloat() * random.nextFloat() * 0.05f, random.nextFloat()));
            }
        }
        return dots;
    }

    public static double[][] human() {
        double s = 0.9375 / 16;
        double[][] parts = {{-4, 24, -4, 4, 32, 4}, {-4, 12, -2, 4, 24, 2}, {-8, 12, -2, -4.4, 24, 2},
                {4.4, 12, -2, 8, 24, 2}, {-4, 0, -2, -0.3, 12, 2}, {0.3, 0, -2, 4, 12, 2}};
        for (double[] p : parts) for (int i = 0; i < 6; i++) p[i] *= s;
        return parts;
    }

    private static double volume(double[] b) {
        return (b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]);
    }

    private static double between(Random random, double a, double b) {
        return a + random.nextDouble() * (b - a);
    }
}
