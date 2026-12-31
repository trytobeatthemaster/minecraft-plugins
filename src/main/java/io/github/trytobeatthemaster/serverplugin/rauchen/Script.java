package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;

/** Ablauf einer Raucherpause als Folge von Schritten, ganz ohne Bukkit. Dauert immer 20 bis 40 Sekunden. */
final class Script {

    static final int MIN_TICKS = 20 * 20;
    static final int MAX_TICKS = 40 * 20;

    private static final int TAKE = 24;
    private static final int LIGHT = 26;
    private static final int DRAW = 28;
    private static final int HOLD = 12;
    private static final int EXHALE = 30;
    private static final int COUGH = 30;
    private static final int STAMP = 24;
    private static final int PUFF = DRAW + HOLD + EXHALE;
    private static final double COUGH_CHANCE = 0.35;

    private final RandomGenerator random;
    private final List<Beat> beats = new ArrayList<>();
    /** Bis wann jeder beschäftigt ist */
    private final int[] free;

    private Script(int smokers, RandomGenerator random) {
        this.random = random;
        free = new int[smokers];
    }

    /** Einer allein, höchstens zwei Sprüche. */
    static List<Beat> solo(List<Saying> sayings, RandomGenerator random) {
        Script script = new Script(1, random);
        script.add(0, Act.TAKE, TAKE);
        script.wait(0, 4, 8);
        script.add(0, Act.LIGHT, LIGHT);
        script.puff(0);
        script.maybeCough(0);
        script.wait(0, 16, 40);
        for (int i = 0; i < 2; i++) {
            if (i < sayings.size()) {
                script.say(0, sayings.get(i));
            }
            script.wait(0, 16, 34);
            script.puff(0);
        }
        script.finish();
        return script.sorted();
    }

    /** Zu zweit: Einer gibt Feuer, dann reden sie abwechselnd. Wer zuhört, raucht. */
    static List<Beat> pair(List<Saying> dialogue, int opener, RandomGenerator random) {
        Script script = new Script(2, random);
        int other = 1 - opener;
        script.add(opener, Act.TAKE, TAKE);
        script.wait(other, 10, 16);
        script.add(other, Act.TAKE, TAKE);
        script.wait(opener, 4, 8);
        script.add(opener, Act.LIGHT, LIGHT);
        script.sync();
        script.beats.add(new Beat(script.free[other], other, Act.LIGHT, LIGHT, null));
        script.add(opener, Act.OFFER, LIGHT);
        script.free[other] = script.free[opener];
        script.puff(opener);
        script.wait(other, 4, 8);
        script.puff(other);
        script.maybeCough(random.nextInt(2));
        script.sync();
        script.wait(0, 10, 24);
        script.sync();
        for (int i = 0; i < dialogue.size(); i++) {
            int speaker = i % 2 == 0 ? opener : other;
            int listener = 1 - speaker;
            script.say(speaker, dialogue.get(i));
            // Der Zug des Zuhörers muss vorbei sein, bevor er antwortet
            if (script.free[speaker] - script.free[listener] >= PUFF + 4) {
                script.wait(listener, 4, 6);
                script.puff(listener);
            }
            script.sync();
            script.wait(0, 12, 22);
            script.sync();
        }
        script.finish();
        return script.sorted();
    }

    static int length(List<Beat> beats) {
        return beats.stream().mapToInt(Beat::end).max().orElse(0);
    }

    private void add(int who, Act act, int ticks) {
        beats.add(new Beat(free[who], who, act, ticks, null));
        free[who] += ticks;
    }

    private void say(int who, Saying saying) {
        beats.add(new Beat(free[who], who, Act.TALK, saying.ticks(), saying));
        free[who] += saying.ticks();
    }

    private void wait(int who, int min, int max) {
        free[who] += random.nextInt(min, max + 1);
    }

    private void puff(int who) {
        add(who, Act.DRAW, DRAW);
        add(who, Act.HOLD, HOLD);
        add(who, Act.EXHALE, EXHALE);
    }

    private void maybeCough(int who) {
        if (random.nextDouble() < COUGH_CHANCE) {
            add(who, Act.COUGH, COUGH);
        }
    }

    private void sync() {
        int latest = latest();
        Arrays.fill(free, latest);
    }

    private int latest() {
        return Arrays.stream(free).max().orElse(0);
    }

    /** Letzte Züge, so viele die Zeit verlangt oder erlaubt, dann austreten. */
    private void finish() {
        int limit = MAX_TICKS - PUFF - STAMP - 80;
        for (int round = 0; latest() < limit && (round == 0 || latest() + STAMP < MIN_TICKS); round++) {
            sync();
            for (int who = 0; who < free.length; who++) {
                free[who] += who * 12;
                wait(who, 14, 26);
                puff(who);
            }
        }
        sync();
        for (int who = 0; who < free.length; who++) {
            free[who] += who * 10;
            wait(who, 6, 10);
            add(who, Act.STAMP, STAMP);
        }
    }

    private List<Beat> sorted() {
        beats.sort(Comparator.comparingInt(Beat::at));
        return Collections.unmodifiableList(beats);
    }
}
