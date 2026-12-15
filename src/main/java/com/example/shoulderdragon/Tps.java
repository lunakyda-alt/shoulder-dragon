package com.example.shoulderdragon;

/** Скорость сервера (TPS): по тому, как часто он присылает своё время. */
public final class Tps {
    private static long worldTime;
    private static long realTime;
    private static float value = 20f;

    public static void onTime(long time) {
        long now = System.nanoTime();
        long ticks = time - worldTime;
        float seconds = (now - realTime) / 1_000_000_000f;
        worldTime = time;
        realTime = now;
        // после смены мира или долгой паузы считать не из чего
        if (ticks <= 0 || ticks > 200 || seconds <= 0 || seconds > 30) {
            value = 20f;
            return;
        }
        value += (Math.min(20f, ticks / seconds) - value) * 0.35f;
    }

    public static float get() {
        return value;
    }
}
