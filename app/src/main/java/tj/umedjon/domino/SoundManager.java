package tj.umedjon.domino;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

import java.util.Random;

/**
 * Автономный акустический синтезатор звуков для домино v1.5.2 (без внешних MP3-файлов).
 * Физическая имитация сухого щелчка костяшки о деревянный стол, живого перебора/шороха
 * костяшек при взятии из базара, двойного удара дублями и стука по столу при пасе.
 */
public class SoundManager {
    private static final int SAMPLE_RATE = 22050;
    private volatile boolean enabled = true;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Реалистичный сухой щелчок костяшки о деревянный стол.
     */
    public void playTilePlace() {
        playBufferAsync(synthesizeWoodClack(62, 1.0, 0.72));
    }

    /**
     * Два быстрых чётких щелчка для двойного хода двумя дублями.
     */
    public void playDoubleCombo() {
        short[] c1 = synthesizeWoodClack(58, 0.96, 0.70);
        short[] gap = new short[(SAMPLE_RATE * 55) / 1000];
        short[] c2 = synthesizeWoodClack(65, 1.12, 0.76);
        playBufferAsync(concat(c1, gap, c2));
    }

    /**
     * Живой звук взятия костяшки из базара: характерный шорох и перебор костяшек («шр-шр / шах-шах»).
     */
    public void playDraw() {
        playBufferAsync(synthesizeBoneyardRattle());
    }

    /**
     * Два глухих стука по столу (классический знак «Пас» в домино).
     */
    public void playPass() {
        short[] k1 = synthesizeTableKnock(55, 0.48);
        short[] gap = new short[(SAMPLE_RATE * 75) / 1000];
        short[] k2 = synthesizeTableKnock(60, 0.44);
        playBufferAsync(concat(k1, gap, k2));
    }

    public void playWin() {
        playTonesAsync(new double[]{523.25, 659.25, 783.99, 1046.50}, new int[]{85, 85, 85, 220}, 0.42);
    }

    public void playLose() {
        playTonesAsync(new double[]{392.0, 349.23, 311.13, 261.63}, new int[]{95, 95, 95, 210}, 0.34);
    }

    public void playTap() {
        playBufferAsync(synthesizeWoodClack(28, 1.25, 0.30));
    }

    private short[] synthesizeWoodClack(int durationMs, double pitchScale, double volume) {
        int count = (SAMPLE_RATE * durationMs) / 1000;
        short[] buf = new short[count];
        Random rng = new Random(1337L + (long) (pitchScale * 100));
        double lp = 0.0;
        for (int i = 0; i < count; i++) {
            double t = (double) i / SAMPLE_RATE;
            double attack = Math.min(1.0, i / 12.0);

            double rawNoise = rng.nextDouble() * 2.0 - 1.0;
            lp = lp * 0.45 + rawNoise * 0.55;
            double clickEnv = Math.exp(-t * 320.0);
            double click = lp * clickEnv * 0.65;

            double bodyEnv = Math.exp(-t * 78.0);
            double highEnv = Math.exp(-t * 175.0);
            double body = 0.55 * Math.sin(2.0 * Math.PI * (320.0 * pitchScale) * t) * bodyEnv
                    + 0.38 * Math.sin(2.0 * Math.PI * (740.0 * pitchScale) * t) * bodyEnv
                    + 0.28 * Math.sin(2.0 * Math.PI * (1580.0 * pitchScale) * t) * highEnv
                    + 0.16 * Math.sin(2.0 * Math.PI * (2650.0 * pitchScale) * t) * highEnv;

            double sample = (click + body) * attack * volume;
            buf[i] = clampToShort(sample);
        }
        return buf;
    }

    /**
     * Имитация перебора и вытягивания костяшки из кучи (базара):
     * лёгкий сухой шорох скольжения + 3 быстрых касания костяшек друг о друга.
     */
    private short[] synthesizeBoneyardRattle() {
        int totalMs = 195;
        int count = (SAMPLE_RATE * totalMs) / 1000;
        short[] buf = new short[count];
        Random rng = new Random(90210L);
        double lp1 = 0.0;
        double lp2 = 0.0;

        // Временные точки лёгких соударений костяшек в куче (в секундах)
        double[] tapTimes = {0.012, 0.068, 0.128};
        double[] tapFreqs = {1380.0, 1720.0, 1520.0};
        double[] tapAmps  = {0.42, 0.52, 0.48};

        for (int i = 0; i < count; i++) {
            double t = (double) i / SAMPLE_RATE;
            double norm = (double) i / count;

            // Полосовой шум трения костяшек о стол (шорох «шр-шр»)
            double raw = rng.nextDouble() * 2.0 - 1.0;
            lp1 = lp1 * 0.55 + raw * 0.45;
            lp2 = lp2 * 0.88 + lp1 * 0.12;
            double bandNoise = lp1 - lp2;

            // Две волны шороха («шах-шах»)
            double wave1 = Math.exp(-Math.pow((t - 0.045) / 0.028, 2.0));
            double wave2 = Math.exp(-Math.pow((t - 0.125) / 0.036, 2.0));
            double scrape = bandNoise * (0.45 * wave1 + 0.55 * wave2) * 0.85;

            // Костяные микро-щелчки при переборе
            double clicks = 0.0;
            for (int k = 0; k < tapTimes.length; k++) {
                double dt = t - tapTimes[k];
                if (dt >= 0.0 && dt < 0.032) {
                    double env = Math.min(1.0, dt / 0.0012) * Math.exp(-dt * 190.0);
                    double tone = 0.55 * Math.sin(2.0 * Math.PI * tapFreqs[k] * dt)
                            + 0.30 * Math.sin(2.0 * Math.PI * (tapFreqs[k] * 1.85) * dt)
                            + 0.25 * bandNoise;
                    clicks += tone * env * tapAmps[k];
                }
            }

            double masterEnv = Math.min(1.0, norm / 0.05) * Math.min(1.0, (1.0 - norm) / 0.12);
            buf[i] = clampToShort((scrape + clicks) * masterEnv * 0.85);
        }
        return buf;
    }

    private short[] synthesizeTableKnock(int durationMs, double volume) {
        int count = (SAMPLE_RATE * durationMs) / 1000;
        short[] buf = new short[count];
        Random rng = new Random(777L);
        double lp = 0.0;
        for (int i = 0; i < count; i++) {
            double t = (double) i / SAMPLE_RATE;
            double attack = Math.min(1.0, i / 18.0);
            double rawNoise = rng.nextDouble() * 2.0 - 1.0;
            lp = lp * 0.80 + rawNoise * 0.20;
            double thump = Math.sin(2.0 * Math.PI * 195.0 * t) * Math.exp(-t * 62.0)
                    + 0.35 * Math.sin(2.0 * Math.PI * 410.0 * t) * Math.exp(-t * 110.0)
                    + 0.25 * lp * Math.exp(-t * 190.0);
            buf[i] = clampToShort(thump * attack * volume);
        }
        return buf;
    }

    private static short clampToShort(double sample) {
        int val = (int) (sample * 32767.0);
        if (val > 32767) return 32767;
        if (val < -32768) return -32768;
        return (short) val;
    }

    private static short[] concat(short[]... parts) {
        int total = 0;
        for (short[] p : parts) total += p.length;
        short[] out = new short[total];
        int pos = 0;
        for (short[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }

    private void playTonesAsync(final double[] freqs, final int[] durationsMs, final double volume) {
        if (!enabled) return;
        int totalSamples = 0;
        for (int d : durationsMs) {
            totalSamples += (SAMPLE_RATE * d) / 1000;
        }
        short[] buffer = new short[totalSamples];
        int offset = 0;
        for (int n = 0; n < freqs.length; n++) {
            int count = (SAMPLE_RATE * durationsMs[n]) / 1000;
            double freq = freqs[n];
            for (int i = 0; i < count; i++) {
                double t = (double) i / SAMPLE_RATE;
                double env = Math.min(1.0, i / 35.0) * Math.exp(-4.2 * i / (double) count);
                double sample = Math.sin(2.0 * Math.PI * freq * t)
                        + 0.22 * Math.sin(4.0 * Math.PI * freq * t);
                buffer[offset + i] = clampToShort(sample * env * volume);
            }
            offset += count;
        }
        playBufferAsync(buffer);
    }

    private void playBufferAsync(final short[] buffer) {
        if (!enabled || buffer == null || buffer.length == 0) return;
        new Thread(() -> {
            try {
                int minBuf = AudioTrack.getMinBufferSize(
                        SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                int bufBytes = Math.max(minBuf, buffer.length * 2);

                AudioTrack track;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    track = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_GAME)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build())
                            .setAudioFormat(new AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(SAMPLE_RATE)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build())
                            .setBufferSizeInBytes(bufBytes)
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .build();
                } else {
                    track = new AudioTrack(
                            AudioManager.STREAM_MUSIC,
                            SAMPLE_RATE,
                            AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            bufBytes,
                            AudioTrack.MODE_STATIC);
                }

                track.write(buffer, 0, buffer.length);
                track.play();
                Thread.sleep((buffer.length * 1000L) / SAMPLE_RATE + 40);
                track.stop();
                track.release();
            } catch (Throwable ignored) {
            }
        }).start();
    }
}
