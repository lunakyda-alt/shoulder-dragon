package com.example.shoulderdragon;

import java.util.ArrayList;
import java.util.List;

/** Светящиеся метки вокруг цели: из каких точек они состоят. Чистая математика. */
public final class Marks {
    /** Точка: место (от ног цели), размер, яркость 0..1, доля белого 0..1. */
    public record Dot(float x, float y, float z, float size, float alpha, float white) {}

    private static final float TAU = (float) (Math.PI * 2);

    /** Кольцо ездит вверх и вниз и тянет за собой шлейф. */
    public static List<Dot> ring(float time, float width, float height) {
        List<Dot> dots = new ArrayList<>();
        float radius = width * 0.72f + 0.08f;
        for (int layer = 0; layer < 8; layer++) {
            float phase = time * 2.4f - layer * 0.085f;
            float y = height * (0.5f - 0.5f * cos(phase));
            float fade = 1f - layer / 8f;
            for (int i = 0; i < 90; i++) {
                float a = TAU * i / 90 + time * 1.3f;
                dots.add(new Dot(cos(a) * radius, y, sin(a) * radius, 0.035f + 0.045f * fade,
                        layer == 0 ? 0.95f : 0.4f * fade * fade, layer == 0 ? 0.35f : 0f));
            }
        }
        return dots;
    }

    /** Две нити, закрученные вокруг тела. */
    public static List<Dot> helix(float time, float width, float height) {
        List<Dot> dots = new ArrayList<>();
        float radius = width * 0.72f + 0.06f;
        for (int strand = 0; strand < 2; strand++) {
            for (int i = 0; i < 80; i++) {
                float t = i / 79f;
                float a = time * 3.2f + t * TAU * 1.7f + strand * TAU / 2;
                float edge = sin(t * TAU / 2);
                dots.add(new Dot(cos(a) * radius, t * height * 1.05f, sin(a) * radius,
                        0.035f + 0.045f * edge, 0.25f + 0.7f * edge, 0.3f * edge));
            }
        }
        return dots;
    }

    /** Три наклонных орбиты, по каждой бежит комета. */
    public static List<Dot> orbit(float time, float width, float height) {
        List<Dot> dots = new ArrayList<>();
        float radius = width * 0.85f + 0.12f;
        for (int k = 0; k < 3; k++) {
            float turn = k * TAU / 3;
            float head = time * (3.6f + k * 0.5f) + k * 2f;
            for (int i = 0; i < 46; i++) {
                float a = head - i * 0.055f;
                float fade = 1f - i / 46f;
                float x = cos(a) * radius, z = sin(a) * radius;
                float y = height * 0.5f + sin(a) * height * 0.32f;
                dots.add(new Dot(x * cos(turn) - z * sin(turn), y, x * sin(turn) + z * cos(turn),
                        0.03f + 0.07f * fade, fade * fade, i < 3 ? 0.7f : 0.1f));
            }
        }
        return dots;
    }

    /** Искры поднимаются от ног и гаснут. */
    public static List<Dot> embers(float time, float width, float height) {
        List<Dot> dots = new ArrayList<>();
        for (int i = 0; i < 90; i++) {
            float life = (time * 0.55f + hash(i)) % 1f;
            float a = hash(i + 500) * TAU + life * 2.2f;
            float radius = width * (0.45f + 0.65f * hash(i + 900));
            float glow = sin(life * TAU / 2);
            dots.add(new Dot(cos(a) * radius, life * height * 1.2f, sin(a) * radius,
                    0.03f + 0.05f * hash(i + 1300), glow, 0.5f * glow * hash(i + 77)));
        }
        return dots;
    }

    /** Круги расходятся волнами от ног. */
    public static List<Dot> pulse(float time, float width, float height) {
        List<Dot> dots = new ArrayList<>();
        for (int wave = 0; wave < 3; wave++) {
            float life = (time * 0.8f + wave / 3f) % 1f;
            float radius = width * (0.4f + 1.7f * life);
            float fade = (1f - life) * Math.min(1f, life * 6f);
            for (int i = 0; i < 110; i++) {
                float a = TAU * i / 110;
                dots.add(new Dot(cos(a) * radius, 0.06f + life * 0.25f, sin(a) * radius,
                        0.075f - 0.035f * life, fade, 0.2f * fade));
            }
        }
        return dots;
    }

    private static float hash(int n) {
        float v = (float) Math.sin(n * 12.9898) * 43758.547f;
        return v - (float) Math.floor(v);
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }
}
