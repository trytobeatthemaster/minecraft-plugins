package io.github.trytobeatthemaster.serverplugin.pokern;

import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Priority;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Traits;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Bubbles;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Layer;
import io.github.trytobeatthemaster.serverplugin.pokern.Sayings.Occasion;
import io.github.trytobeatthemaster.serverplugin.pokern.Sayings.Saying;
import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Event;
import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Match;
import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Move;
import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Nature;
import io.github.trytobeatthemaster.serverplugin.pokern.spiel.Round;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

/** Ein Pokerabend: einladen, spielen, auflösen. Die Regeln stehen in {@link Match}, was man sieht, macht der {@link Table}. */
final class Evening {

    /** Danach beginnt keine neue Hand mehr, sonst würde sie mittendrin abgebrochen */
    private static final int LAST_HAND = 11_300;
    /** Ab hier schickt Vanilla sie ins Bett */
    private static final int BEDTIME = 11_950;
    private static final int MORNING = 23_500;
    /** So lange geht es höchstens, wenn ein Admin mitten am Tag anfängt */
    private static final int LONGEST = 3000;
    private static final int MOST = 4;
    /** So viele reichen für den Anfang, die anderen setzen sich zur nächsten Hand dazu */
    private static final int ENOUGH = 3;
    private static final int LEAST = 2;
    /** So lange warten zwei auf den dritten */
    private static final int WAY_TICKS = 45 * 20;
    /** Aus dem vierten Stock eines großen Gasthauses dauert es über eine Minute */
    private static final int GIVE_UP_TICKS = 100 * 20;
    private static final int STAGGER = 60;
    /** So viele Stellen je Tick sieht sich die Suche nach dem Weg an. Nach gut einer Sekunde ist sie fertig */
    private static final int SEARCH = 200;
    private static final int DEAL_TICKS = 3;
    private static final double WITNESS = 48;
    /** Wer weiter vom Zuschauer weg ist, wacht gar nicht erst auf */
    private static final double NEARBY = 40;
    private static final int LONELY_TICKS = 20 * 20;
    private static final double HEARING = 12;
    private static final int COVER_TICKS = 7 * 20;
    private static final int KIEBITZ_PAUSE = 45 * 20;
    private static final double BEHIND = 1.8;
    /** Pause zwischen zwei Sprüchen, die nicht zusammengehören */
    private static final int HUSH = 5 * 20;
    private static final double CHATTY = 0.35;
    private static final double LOUD = 0.8;

    private static final class Guest {
        private final Resident resident;
        private final Nature nature;
        private final int seat;
        private final PlayAct act;
        /** Eingeladen wird nacheinander, damit es nicht nach Umzug aussieht */
        private final int goesAt;
        private boolean invited;
        private boolean playing;

        private Guest(Resident resident, Nature nature, int seat, PlayAct act, int goesAt) {
            this.resident = resident;
            this.nature = nature;
            this.seat = seat;
            this.act = act;
            this.goesAt = goesAt;
        }

        private LivingEntity body() {
            return resident.villager();
        }
    }

    private record Reply(Guest speaker, Saying saying, int at) {
    }

    private final PokerModule module;
    private final Residents residents;
    private final Den den;
    private final Table table;
    private final Stake stake;
    private final Match match;
    private final WayIn way;
    private final World world;
    private final int begun = Bukkit.getCurrentTick();
    /** Alle, die noch dabei oder auf dem Weg sind */
    private final List<Guest> guests = new ArrayList<>();
    private final Map<UUID, Integer> visitors = new HashMap<>();
    private Round round;
    /** Vorräte vor der laufenden Hand, danach sieht man, wer verloren hat */
    private int[] before;
    private Guest thinking;
    private boolean laid;
    private boolean closing;
    private boolean over;
    private int waitUntil;
    private int seenAt = begun;
    private int hushUntil;
    private int coveredUntil;
    private int kiebitzAt;
    private Reply reply;
    /** Karten, die noch auf den Tisch kommen. Eine nach der anderen, alle zugleich wäre für einen Tick zu viel */
    private final Deque<Runnable> dealing = new ArrayDeque<>();
    /** Der Verlierer des Abends steht fest: wer zuerst pleite war, sonst wer am Ende am wenigsten hat */
    private boolean blamed;
    private int hands;

    private Evening(PokerModule module, Residents residents, Den den, Table table, Stake stake, World world) {
        this.module = module;
        this.residents = residents;
        this.den = den;
        this.table = table;
        this.stake = stake;
        this.world = world;
        way = WayIn.to(table.seat(0));
        match = new Match(table.seats(), ThreadLocalRandom.current().nextLong());
    }

    // ----------------------------------------------------------------- Einladen

    /** null, wenn Schlafenszeit ist, der Tisch fehlt oder zu wenige Zeit haben. */
    static Evening begin(PokerModule module, Residents residents, World world, Den den) {
        Stake stake = Stake.values()[ThreadLocalRandom.current().nextInt(Stake.values().length)];
        Table table = Table.at(module.plugin(), world, den, module.marker(), stake);
        if (table == null) {
            return null;
        }
        Evening evening = new Evening(module, residents, den, table, stake, world);
        return evening.awake() && evening.invite() ? evening : null;
    }

    private boolean invite() {
        List<Resident> free = new ArrayList<>(residents.near().stream().filter(this::free)
            // Wer gerade mit anderen zusammensteht, kommt nur mit, wenn es sonst nicht reicht
            .sorted(Comparator.comparing((Resident one) -> one.priority().above(Priority.ALLTAG))
                .thenComparingDouble(one -> one.villager().getLocation().distanceSquared(table.middle()))).toList());
        List<Resident> chosen = new ArrayList<>();
        // Erst möglichst verschiedene, dann wer am nächsten ist
        for (boolean mixed : new boolean[] {true, false}) {
            for (Resident one : free) {
                if (chosen.size() < Math.min(MOST, table.seats()) && !chosen.contains(one)
                    && (!mixed || chosen.stream().noneMatch(other -> nature(other) == nature(one)))) {
                    chosen.add(one);
                }
            }
        }
        if (chosen.size() < ENOUGH) {
            return false;
        }
        Collections.shuffle(chosen);
        for (Resident one : chosen) {
            int seat = guests.size();
            guests.add(new Guest(one, nature(one), seat, new PlayAct(one.hand(), table.seat(seat), this::inside, way), begun + seat * STAGGER));
        }
        return true;
    }

    /** Ein paar Sekunden nach dem Laden sind die Villager da, aber noch keine Bewohner. */
    static boolean isWaking(Residents residents, Location viewer, Den den) {
        World world = viewer.getWorld();
        Pos table = den.table().getFirst();
        Location middle = new Location(world, table.x(), table.y(), table.z());
        return residents.near().stream().filter(one -> one.villager().getWorld() == world
                && one.villager().getLocation().distance(middle) <= WITNESS).count() < ENOUGH
            && world.getNearbyEntitiesByType(Villager.class, middle, WITNESS).stream()
                .filter(one -> one.isAdult() && one.getLocation().distance(viewer) <= NEARBY).count() >= ENOUGH;
    }

    /** Wie er spielt, folgt aus seinem Wesen. */
    static Nature nature(Resident resident) {
        Traits traits = resident.mind().traits();
        return Nature.of(traits.get(Trait.MUTIG), traits.get(Trait.GROSSZUEGIG), traits.get(Trait.ALBERN));
    }

    private boolean free(Resident resident) {
        return resident.alive() && resident.mind().adult() && !resident.held() && resident.foe() == null
            && !resident.priority().above(Priority.TREFFEN) && resident.villager().getWorld() == world
            && resident.villager().getLocation().distance(table.middle()) <= WITNESS;
    }

    // -------------------------------------------------------------------- Takt

    boolean over() {
        return over;
    }

    boolean at(Den other) {
        return den.table().getFirst().equals(other.table().getFirst());
    }

    /** So weit hört man die Glocke, auch hier unten. */
    boolean hears(Location bell) {
        return bell.getWorld() == world && bell.distance(table.middle()) < WITNESS;
    }

    void tick() {
        int now = Bukkit.getCurrentTick();
        if ((now % 20 == 0 || guests.size() < LEAST) && !closing) {
            Reason why = problem(now);
            if (why != null) {
                if (why == Reason.TIME_UP) {
                    farewell();
                }
                end(why);
                return;
            }
        }
        way.explore(SEARCH);
        for (Guest guest : List.copyOf(guests)) {
            if (!guest.invited && way.explored() && now >= guest.goesAt) {
                guest.invited = true;
                if (!residents.take(guest.resident, Priority.BEGLEITUNG, guest.act, reason -> gone(guest, reason))) {
                    guests.remove(guest);
                }
            }
        }
        guests.stream().filter(guest -> guest.act.seated()).forEach(guest -> guest.act.turn());
        if (closing) {
            over = guests.isEmpty() || !awake();
            if (over) {
                end(Reason.TIME_UP);
            }
            return;
        }
        if (now % 5 == 0 && laid) {
            greet(now);
        }
        table.cover(now < coveredUntil);
        if (!dealing.isEmpty() && now % DEAL_TICKS == 0) {
            dealing.poll().run();
        }
        if (reply != null && now >= reply.at) {
            Reply due = reply;
            reply = null;
            if (guests.contains(due.speaker)) {
                speak(due.speaker, due.saying);
            }
        }
        if (now >= waitUntil && now >= coveredUntil && dealing.isEmpty()) {
            advance(now);
        }
    }

    /** Warum sofort Schluss ist, null wenn alles gut ist. */
    private Reason problem(int now) {
        if (!table.intact()) {
            return Reason.TARGET_GONE;
        }
        if (!awake()) {
            return Reason.TIME_UP;
        }
        if (guests.stream().anyMatch(guest -> guest.resident.foe() != null)) {
            return Reason.DANGER;
        }
        if (!table.middle().getNearbyPlayers(WITNESS, residents.real()::watches).isEmpty()) {
            seenAt = now;
        }
        long here = guests.stream().filter(guest -> guest.act.seated()).count();
        boolean late = now - begun > GIVE_UP_TICKS;
        return now - seenAt > LONELY_TICKS || guests.size() < LEAST || late && here < LEAST ? Reason.LOST : null;
    }

    private boolean awake() {
        return world.getTime() < BEDTIME || world.getTime() > MORNING;
    }

    /** Zeit für eine weitere Hand? */
    private boolean early(int now) {
        return now - begun < LONGEST && (world.getTime() < LAST_HAND || world.getTime() > MORNING);
    }

    private void advance(int now) {
        if (round == null || round.over()) {
            if (!bust()) {
                deal(now);
            }
            return;
        }
        if (round.turn() < 0) {
            show(round.next(), now);
            return;
        }
        Guest actor = guest(round.turn());
        if (thinking != actor) {
            thinking = actor;
            look(actor);
            waitUntil = now + 12 + ThreadLocalRandom.current().nextInt(actor.nature == Nature.ANGSTHASE ? 24 : 14);
            return;
        }
        thinking = null;
        show(round.act(match.decide()), now);
    }

    private Guest guest(int seat) {
        return guests.stream().filter(guest -> guest.seat == seat).findFirst().orElseThrow();
    }

    private void deal(int now) {
        List<Guest> seated = guests.stream().filter(guest -> guest.act.seated()).toList();
        boolean coming = seated.size() < guests.size() && now - begun < WAY_TICKS;
        if (!laid && seated.size() < ENOUGH && coming || seated.size() < LEAST) {
            waitUntil = now + 10;
            return;
        }
        if (!laid) {
            laid = true;
            table.layCloth();
            // Wer schon dasteht und zusieht, überrascht niemanden
            inside().forEach(player -> visitors.put(player.getUniqueId(), now));
        }
        seated.stream().filter(guest -> !guest.playing).forEach(guest -> {
            guest.playing = true;
            match.sit(guest.seat, guest.nature);
        });
        table.clear();
        IntStream.range(0, table.seats()).forEach(seat -> note(seat, ""));
        if (!early(now) || !match.ready()) {
            close();
            return;
        }
        before = stacks();
        if (hands++ == 0) {
            anyone(Occasion.BEGINN, now, 1);
        }
        round = match.deal();
        look(null);
        stakes();
        waitUntil = now + 25;
    }

    private int[] stacks() {
        return IntStream.range(0, table.seats()).map(match::stack).toArray();
    }

    private void stakes() {
        // Wem der Topf zufällt, nachdem er gegangen ist, vor dessen leerem Platz liegt trotzdem nichts
        table.stakes(IntStream.range(0, table.seats())
            .map(seat -> guests.stream().anyMatch(guest -> guest.playing && guest.seat == seat) ? match.stack(seat) : 0).toArray(),
            round == null ? 0 : round.pot());
    }

    /** Wer nichts mehr hat, steht auf. true, wenn gerade jemand gegangen ist. */
    private boolean bust() {
        for (Guest guest : guests) {
            if (guest.playing && match.stack(guest.seat) == 0) {
                say(guest, Occasion.PLEITE, Bukkit.getCurrentTick(), 1);
                blame(guest);
                stand(guest);
                guests.remove(guest);
                module.sulk(residents, guest.resident, guest.act);
                waitUntil = Bukkit.getCurrentTick() + 40;
                if (guests.size() < LEAST) {
                    close();
                }
                return true;
            }
        }
        return false;
    }

    private void stand(Guest guest) {
        if (guest.playing) {
            guest.playing = false;
            match.stand(guest.seat);
            table.fold(guest.seat);
            note(guest.seat, "");
            stakes();
        }
        if (thinking == guest) {
            thinking = null;
        }
    }

    /** Jemand ist weg: gerufen, angesprochen, erschreckt oder einfach zu Hause angekommen. */
    private void gone(Guest guest, Reason reason) {
        if (!guests.remove(guest) || over || closing) {
            return;
        }
        boolean played = guest.playing;
        stand(guest);
        if (played && reason != Reason.DANGER && guests.size() >= LEAST) {
            anyone(Occasion.FORT, Bukkit.getCurrentTick(), LOUD);
        }
    }

    // ---------------------------------------------------------------- Eine Hand

    private void show(Event event, int now) {
        switch (event) {
            case Event.Dealt dealt -> {
                for (int i = 0; i < 2; i++) {
                    int card = i;
                    guests.stream().filter(guest -> round.plays(guest.seat)).forEach(guest -> dealing.add(() -> {
                        if (guest.playing) {
                            table.deal(guest.seat, card, round.hand(guest.seat).get(card));
                        }
                    }));
                }
                waitUntil = now + 30;
            }
            case Event.Blinds blinds -> {
                stakes();
                table.sound(Sound.ENTITY_ITEM_PICKUP, 0.7f);
                waitUntil = now + 15;
            }
            case Event.Moved moved -> moved(moved, now);
            case Event.Board board -> {
                board.cards().forEach(card -> dealing.add(() -> table.open(card)));
                IntStream.range(0, table.seats()).filter(round::plays).forEach(seat -> note(seat, ""));
                look(null);
                waitUntil = now + 25;
            }
            case Event.Shown shown -> {
                Guest guest = guest(shown.seat());
                table.show(shown.seat(), round.hand(shown.seat()));
                note(shown.seat(), shown.rank().title());
                look(guest);
                waitUntil = now + 30;
                if (guest.nature == Nature.AHNUNGSLOSER) {
                    say(guest, Occasion.FALSCH, now, LOUD);
                }
            }
            case Event.Won won -> {
                stakes();
                table.sound(Sound.ENTITY_ITEM_PICKUP, 0.5f);
                waitUntil = now + 60;
                settled(now);
            }
            case Event.Cheated cheated -> {
                stakes();
                Guest cheater = guest(cheated.seat());
                note(cheated.seat(), "Schon wieder " + cheated.card());
                look(cheater);
                waitUntil = now + 60;
                hushUntil = 0;
                guests.stream().filter(guest -> guest.playing && guest != cheater).findAny()
                    .ifPresent(other -> exchange(other, cheater, Occasion.ERWISCHT, now));
            }
        }
    }

    private void moved(Event.Moved moved, int now) {
        Guest guest = guest(moved.seat());
        waitUntil = now + 8;
        if (moved.move() == Move.PASSEN) {
            table.fold(moved.seat());
        } else if (moved.paid() > 0) {
            stakes();
            table.sound(Sound.ENTITY_ITEM_PICKUP, moved.move() == Move.ERHOEHEN ? 1.1f : 0.8f);
        }
        note(moved.seat(), moved.allIn() ? "setzt alles" : switch (moved.move()) {
            case PASSEN -> "passt";
            case MITGEHEN -> moved.paid() == 0 ? "schiebt" : "geht mit";
            case ERHOEHEN -> "erhöht";
        });
        if (moved.allIn()) {
            say(guest, Occasion.ALLES, now, LOUD);
        } else if (moved.move() != Move.MITGEHEN || moved.paid() > 0) {
            say(guest, switch (moved.move()) {
                case PASSEN -> Occasion.PASSEN;
                case MITGEHEN -> Occasion.MITGEHEN;
                case ERHOEHEN -> Occasion.ERHOEHEN;
            }, now, CHATTY);
        }
    }

    /** Die Hand ist vorbei: Der größte Gewinner freut sich, oder der größte Verlierer jammert. */
    private void settled(int now) {
        List<Guest> players = guests.stream().filter(guest -> guest.playing)
            .sorted(Comparator.comparingInt(guest -> match.stack(guest.seat) - before[guest.seat])).toList();
        if (players.isEmpty()) {
            return;
        }
        Guest loser = players.getFirst();
        Guest winner = players.getLast();
        look(winner);
        winner.resident.hand().sound(Sound.ENTITY_VILLAGER_CELEBRATE, 0.4f, 1);
        if (match.stack(loser.seat) == 0 || ThreadLocalRandom.current().nextBoolean()) {
            say(winner, Occasion.GEWINN, now, LOUD);
        } else if (match.stack(loser.seat) < before[loser.seat]) {
            loser.resident.hand().sound(Sound.ENTITY_VILLAGER_NO, 0.4f, 1);
            say(loser, Occasion.VERLUST, now, LOUD);
        }
    }

    private void note(int seat, String text) {
        table.note(seat, text);
    }

    // ------------------------------------------------------- Reden und Schauen

    /** Alle schauen zu ihm, er selbst in seine Karten. null: Jeder schaut in seine Karten. */
    private void look(Guest at) {
        guests.forEach(guest -> guest.act.face(at == null || at == guest ? null : () -> at.body().getEyeLocation()));
    }

    private void say(Guest guest, Occasion occasion, int now, double chance) {
        if (now >= hushUntil && ThreadLocalRandom.current().nextDouble() < chance) {
            module.sayings().pick(guest.nature, occasion, ThreadLocalRandom.current()).ifPresent(saying -> speak(guest, saying));
        }
    }

    private void anyone(Occasion occasion, int now, double chance) {
        List<Guest> choice = guests.stream().filter(guest -> guest.act.seated()).toList();
        if (!choice.isEmpty()) {
            say(choice.get(ThreadLocalRandom.current().nextInt(choice.size())), occasion, now, chance);
        }
    }

    /** Der eine sagt etwas, der andere antwortet, wenn man es gelesen hat. */
    private void exchange(Guest first, Guest second, Occasion occasion, int now) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        module.sayings().pick(first.nature, occasion, random).ifPresent(saying -> {
            speak(first, saying);
            module.sayings().answer(saying, second.nature, random)
                .ifPresent(answer -> reply = new Reply(second, answer, now + Bubbles.readingTicks(saying.text())));
        });
    }

    /** Hören kann es, wer im Raum ist oder den Sprecher sieht. Durch die Decke dringt nichts, sonst wäre der Raum kein Geheimnis. */
    private void speak(Guest guest, Saying saying) {
        int now = Bukkit.getCurrentTick();
        int reading = Bubbles.readingTicks(saying.text());
        hushUntil = now + reading + HUSH;
        waitUntil = Math.max(waitUntil, now + reading / 2);
        List<Player> audience = guest.body().getLocation().getNearbyPlayers(HEARING, residents.real()::watches).stream()
            .filter(player -> inside(player.getLocation()) || player.hasLineOfSight(guest.body())).toList();
        guest.resident.hand().bubbles().speak(guest.body(), Layer.EVERYDAY, guest.resident.mind().name(), saying.text(), audience);
    }

    /** Auch auf den tieferen Plätzen ist man im Raum. */
    private boolean inside(Location feet) {
        return den.contains(feet.getBlockX(), feet.clone().add(0, 0.6, 0).getBlockY(), feet.getBlockZ());
    }

    private List<Player> inside() {
        return table.middle().getNearbyPlayers(WITNESS / 2, residents.real()::watches).stream().filter(player -> inside(player.getLocation())).toList();
    }

    /** Kommt jemand zum ersten Mal herein, spielt hier niemand Karten. Steht er länger hinter einem, fällt auch das auf. */
    private void greet(int now) {
        for (Player player : inside()) {
            Location feet = player.getLocation();
            if (visitors.putIfAbsent(player.getUniqueId(), now) == null) {
                List<Guest> seated = guests.stream().filter(guest -> guest.act.seated())
                    .sorted(Comparator.comparingDouble(guest -> guest.body().getLocation().distanceSquared(feet))).toList();
                if (seated.size() >= LEAST) {
                    coveredUntil = now + COVER_TICKS;
                    kiebitzAt = now + KIEBITZ_PAUSE;
                    seated.forEach(guest -> guest.act.face(player::getEyeLocation));
                    exchange(seated.getFirst(), seated.getLast(), Occasion.BESUCH, now);
                }
            } else if (now >= kiebitzAt) {
                guests.stream().filter(guest -> guest.playing && behind(guest, feet)).findFirst().ifPresent(guest -> {
                    kiebitzAt = now + KIEBITZ_PAUSE;
                    say(guest, Occasion.KIEBITZ, now, 1);
                });
            }
        }
    }

    private boolean behind(Guest guest, Location feet) {
        Location seat = table.seat(guest.seat);
        return feet.distance(seat) < BEHIND && feet.toVector().subtract(seat.toVector()).dot(seat.getDirection()) < 0;
    }

    // -------------------------------------------------------------------- Ende

    /** Feierabend: ein letzter Spruch, Tuch weg, jeder geht heim. */
    private void close() {
        closing = true;
        farewell();
        table.remove();
        table.sound(Sound.BLOCK_WOOL_BREAK, 0.8f);
        guests.forEach(guest -> guest.act.leave());
    }

    private void farewell() {
        guests.stream().filter(guest -> guest.playing).min(Comparator.comparingInt(guest -> match.stack(guest.seat))).ifPresent(this::blame);
        hushUntil = 0;
        anyone(Occasion.SCHLUSS, Bukkit.getCurrentTick(), 1);
    }

    private void blame(Guest guest) {
        if (!blamed && match.stack(guest.seat) < Match.START) {
            blamed = true;
            module.grudges().lost(world, guest.resident);
        }
    }

    /** Sofort Schluss, alle sind frei, nichts bleibt liegen. */
    void end(Reason why) {
        over = true;
        table.remove();
        for (Guest guest : List.copyOf(guests)) {
            residents.dismiss(guest.resident, guest.act, why);
        }
        guests.clear();
    }

    /** Für den Admin. */
    String describe() {
        long seated = guests.stream().filter(guest -> guest.act.seated()).count();
        return closing ? "Gerade ist Schluss, sie gehen heim."
            : seated + " von " + guests.size() + " sitzen, Hand " + hands + ", es geht um " + stake.title() + ".";
    }
}
