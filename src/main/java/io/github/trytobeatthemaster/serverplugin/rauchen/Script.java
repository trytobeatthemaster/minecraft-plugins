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
    /** Länger darf ein Wortwechsel nicht dauern, sonst passt der Rest nicht mehr dazu */
    static final int MAX_TALK = 20 * 20;
    private static final int BREATHER = 22;

    private static final int TAKE = 26;
    private static final int LIGHT = 26;
    private static final int GIVE = 38;
    private static final int DRAW = 28;
    private static final int HOLD = 12;
    private static final int EXHALE = 30;
    private static final int COUGH = 30;
    private static final int STAMP = 24;
    /** Jeder zieht mal kürzer, mal länger */
    private static final double SPREAD = 0.2;
    private static final int LONGEST_PUFF = (int) Math.ceil((DRAW + HOLD + EXHALE) * (1 + SPREAD)) + 2;
    private static final double COUGH_CHANCE = 0.35;

    private final RandomGenerator random;
    private final boolean brisk;
    private final List<Beat> beats = new ArrayList<>();
    /** Bis wann jeder beschäftigt ist */
    private final int[] free;

    private Script(int smokers, List<Saying> lines, RandomGenerator random) {
        this.random = random;
        // Bei langen Texten kürzere Züge und Pausen, damit noch Zeit zum Austreten bleibt.
        brisk = lines.stream().mapToInt(line -> line.ticks() + BREATHER).sum() > 14 * 20;
        free = new int[smokers];
    }

    /** Einer allein, höchstens zwei Sprüche. */
    static List<Beat> solo(List<Saying> sayings, RandomGenerator random) {
        Script script = new Script(1, sayings, random);
        script.add(0, Act.TAKE, TAKE);
        script.wait(0, 4, 8);
        script.add(0, Act.LIGHT, LIGHT);
        script.puff(0);
        script.maybeCough(0, sayings);
        script.wait(0, 16, 40);
        for (int i = 0; i < 2; i++) {
            if (i < sayings.size()) {
                script.say(0, sayings.get(i));
            }
            if (i == 1 && script.brisk) {
                break;
            }
            script.wait(0, 16, 34);
            script.puff(0);
        }
        script.finish();
        return script.sorted();
    }

    /** Zu zweit: Einer gibt Feuer, dann reden sie abwechselnd. Wer zuhört, raucht. Oder erst wird um Feuer gebeten. */
    static List<Beat> pair(List<Saying> dialogue, int opener, RandomGenerator random) {
        Script script = new Script(2, dialogue, random);
        int other = 1 - opener;
        boolean asks = !dialogue.isEmpty() && dialogue.getFirst().occasion() == Occasion.FEUER;
        int giver = asks ? other : opener;
        int taker = 1 - giver;
        script.add(opener, Act.TAKE, TAKE);
        script.wait(other, 10, 16);
        script.add(other, Act.TAKE, TAKE);
        if (asks) {
            script.breather();
            script.talk(dialogue, opener, false);
        }
        script.wait(giver, 4, 8);
        script.add(giver, Act.LIGHT, LIGHT);
        script.sync();
        script.add(taker, Act.ACCEPT, GIVE);
        script.add(giver, Act.OFFER, GIVE);
        script.puff(giver);
        script.lag(taker);
        script.puff(taker);
        script.maybeCough(random.nextInt(2), dialogue);
        script.breather();
        if (!asks) {
            script.talk(dialogue, opener, true);
        }
        script.finish();
        return script.sorted();
    }

    static int length(List<Beat> beats) {
        return beats.stream().mapToInt(Beat::end).max().orElse(0);
    }

    private void talk(List<Saying> dialogue, int opener, boolean lit) {
        for (int i = 0; i < dialogue.size(); i++) {
            int speaker = i % 2 == 0 ? opener : 1 - opener;
            int listener = 1 - speaker;
            say(speaker, dialogue.get(i));
            int[] puff = puff();
            // Der Zug des Zuhörers beginnt irgendwo im Satz und ist vorbei, bevor er antwortet
            int spare = free[speaker] - free[listener] - Arrays.stream(puff).sum() - 4;
            if (lit && spare >= 8) {
                wait(listener, 8, spare);
                puff(listener, puff);
            }
            breather();
        }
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
        free[who] += brisk ? min : random.nextInt(min, max + 1);
    }

    /** Der zweite kommt ein bis zwei Sekunden später dran, sonst sieht es einstudiert aus. */
    private void lag(int who) {
        wait(who, 20, 40);
    }

    /** Alle fertig, dann ein kurzer Moment Ruhe. */
    private void breather() {
        sync();
        wait(0, 10, BREATHER);
        sync();
    }

    private void puff(int who) {
        puff(who, puff());
    }

    private void puff(int who, int[] ticks) {
        add(who, Act.DRAW, ticks[0]);
        add(who, Act.HOLD, ticks[1]);
        add(who, Act.EXHALE, ticks[2]);
    }

    /** Wie lange ein Zug dieses Mal dauert. */
    private int[] puff() {
        double pace = random.nextDouble(1 - SPREAD, brisk ? 0.9 : 1 + SPREAD);
        return new int[] {(int) Math.round(DRAW * pace), (int) Math.round(HOLD * pace), (int) Math.round(EXHALE * pace)};
    }

    /** Hustet nachher ohnehin jemand mit Ansage, nähme das hier die Pointe weg. */
    private void maybeCough(int who, List<Saying> sayings) {
        if (!brisk && sayings.stream().noneMatch(Saying::coughs) && random.nextDouble() < COUGH_CHANCE) {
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
        int limit = MAX_TICKS - LONGEST_PUFF - STAMP - 90;
        // Zu zweit braucht auch derjenige einen zweiten Zug, der beim Zuhören nicht gezogen hat.
        boolean lastPuff = free.length == 2 || latest() < limit;
        while (lastPuff || latest() + STAMP < MIN_TICKS) {
            lastPuff = false;
            breather();
            for (int who = 0; who < free.length; who++) {
                if (who > 0) {
                    lag(who);
                }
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
