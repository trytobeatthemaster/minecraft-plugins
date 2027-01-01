package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Look.Tiling;
import io.github.trytobeatthemaster.serverplugin.hausbau.Look.Wall;
import io.github.trytobeatthemaster.serverplugin.hausbau.Look.Window;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Baustil einer Stadt: eine {@link Habit Bauweise} und dazu je Haus eine Auswahl der Baustoffe, damit Nachbarn
 * verwandt, aber nicht gleich aussehen.
 */
public enum Style {

    /** Nordischer Hafen: farbige Giebel, breite Dächer unter Schnee, Gestelle mit Fisch im Hof. */
    RAUREIFHAFEN("Raureifhafen") {
        @Override
        void describe(Habit habit) {
            habit.gableFront = 0.5;
            habit.jetty = 0.35;
            habit.halfHipped = 0.12;
            habit.snow = 0.62;
            habit.porch = 0.3;
            habit.racks = 0.6;
            habit.fences = List.of("{w}_fence", "{a}_fence", "{a}_fence", "cobblestone_wall");
            habit.plants = Habit.WINTER_BEDS;
            habit.leaves = "spruce_leaves[persistent=true]";
        }

        @Override
        void choose(Look look, Dice pick, Purpose purpose, int wealth) {
            pick.pick(NORDIC).paint(look);
            look.upper = Wall.TIMBER;
            look.ground = pick.chance((purpose.isSolid() ? 0.5 : 0.12) + 0.05 * wealth) ? Wall.STONE : Wall.TIMBER;
            double deck = pick.next();
            if (deck < 0.34) {
                // Rot-weiße Reihen wie Zuckerstangen
                look.roof = "mangrove";
                look.roof2 = "pale_oak";
                look.tiling = Tiling.STRIPED;
            } else if (deck < 0.5) {
                look.roof = "acacia";
                look.roof2 = "acacia";
            } else if (deck < 0.6 + 0.04 * wealth) {
                look.roof = "deepslate_tile";
            } else {
                look.roof = pick.pick(List.of("dark_oak", "dark_oak", "spruce"));
            }
            if (look.roof.equals("spruce")) {
                look.verge = "dark_oak";
            }
            look.stone = List.of("cobblestone", "cobblestone", "stone", "andesite", "mossy_cobblestone");
            look.ashlar = pick.chance(0.5) ? List.of("cobblestone", "cobblestone", "andesite") : List.of("stone_bricks", "stone_bricks", "cracked_stone_bricks", "andesite");
            look.shutters = pick.chance(0.8);
            look.cloth = pick.pick(List.of("red", "white", "green", "light_gray"));
        }
    },

    /** Bergstadt aus hellem Stein: schmale Häuser, nach oben im Wohlstand höher, Schieferdächer, dunkles Holz. */
    HOHENLICHT("Hohenlicht") {
        @Override
        void describe(Habit habit) {
            habit.gableFront = 0.55;
            habit.gableRow = 0.5;
            habit.halfHipped = 0.08;
            habit.jetty = 0;
            habit.widest = 9;
            habit.most = 3;
            habit.graded = true;
            habit.tall = 0.6;
            habit.veranda = 0.06;
            habit.porch = 0.25;
            habit.porchGable = 0.3;
            habit.balcony = 0.3;
            habit.helms = new int[][] {{0, 1, 2, 3}, {0, 2, 5, 8}, {0, 1, 3, 4}};
            habit.snow = 0.12;
            habit.bush = "azalea_leaves[persistent=true]";
            habit.boxes = 0.12;
            habit.fences = List.of("{k}_wall", "{k}_wall", "{g}");
            habit.plants = List.of("lily_of_the_valley", "azure_bluet", "fern", "short_grass", "allium", "white_tulip");
            habit.leaves = "birch_leaves[persistent=true]";
        }

        @Override
        void choose(Look look, Dice pick, Purpose purpose, int wealth) {
            look.timber = pick.chance(0.5) ? "stripped_dark_oak_log" : "spruce_log";
            look.wood = "spruce";
            look.accent = pick.chance(0.7) ? "dark_oak" : "spruce";
            look.boards = "oak_planks";
            look.ground = Wall.STONE;
            look.upper = Wall.STONE;
            look.stone = List.of("andesite", "andesite", "stone_bricks", "stone_bricks", "tuff", "mossy_stone_bricks");
            look.plinth = true;
            // Nachbarn sollen sich im Ton unterscheiden: warm, weiß, grau oder verputzt, Ecken und Gesimse setzen sich ab
            switch (pick.next(4)) {
                case 0 -> {
                    look.ashlar = List.of("smooth_sandstone", "smooth_sandstone", "smooth_sandstone", "smooth_sandstone", "cut_sandstone", "sandstone");
                    look.quoin = pick.chance(0.5) ? "polished_andesite" : "stone_bricks";
                    look.trimStone = "andesite";
                    look.gable = "smooth_sandstone";
                }
                case 1 -> {
                    look.ashlar = List.of("calcite", "calcite", "calcite", "polished_diorite");
                    look.quoin = pick.chance(0.6) ? "cut_sandstone" : "polished_andesite";
                    look.trimStone = "smooth_sandstone";
                    look.gable = "calcite";
                }
                case 2 -> {
                    look.ashlar = List.of("polished_diorite");
                    look.quoin = pick.chance(0.5) ? "stone_bricks" : "cut_sandstone";
                    look.trimStone = "stone_brick";
                    look.gable = "polished_diorite";
                }
                default -> {
                    look.ashlar = List.of("sandstone", "sandstone", "smooth_sandstone", "cut_sandstone");
                    look.quoin = "calcite";
                    look.trimStone = "polished_diorite";
                    look.gable = "sandstone";
                }
            }
            look.plaster = look.gable;
            look.roof = "deepslate_tile";
            look.roof2 = pick.chance(0.5) ? "deepslate_brick" : "cobbled_deepslate";
            look.tiling = Tiling.PATCHED;
            look.verge = pick.chance(0.5) ? look.trimStone : "polished_deepslate";
            look.steep = pick.chance(0.35);
            look.stepped = pick.chance(0.12 + 0.05 * wealth);
            look.corbels = true;
            look.window = Window.TALL;
            look.shutters = pick.chance(0.4);
            look.cloth = pick.pick(List.of("blue", "white", "yellow", "light_gray"));
            look.path = List.of("andesite", "stone_bricks", "stone_bricks", "smooth_stone");
            look.chimney = look.quoin.equals("calcite") ? "sandstone" : "stone_bricks";
            look.chimneyTop = look.quoin.equals("calcite") ? "sandstone" : "stone_brick";
        }
    },

    /** Niedriges Eichenfachwerk, Krüppelwalme und Galerien, rote Dächer mit Moos, viel Grün. */
    NEUNFADEN("Neunfaden") {
        @Override
        void describe(Habit habit) {
            habit.gableFront = 0.3;
            habit.gableRow = 0.1;
            habit.halfHipped = 0.75;
            habit.jetty = 0.65;
            habit.widest = 9;
            habit.stores = 2;
            habit.veranda = 0.22;
            habit.porch = 0.2;
            habit.balcony = 0.7;
            habit.gallery = true;
            habit.helms = new int[][] {{0, 1, 2, 3}, {0, 1, 3, 4}};
            habit.moss = 0.2;
            habit.bush = "flowering_azalea_leaves[persistent=true]";
            habit.boxes = 0.6;
            habit.fences = List.of("{w}_fence", "{w}_fence", "{g}");
            habit.plants = List.of("poppy", "orange_tulip", "oxeye_daisy", "allium", "fern", "short_grass", "pink_tulip");
        }

        @Override
        void choose(Look look, Dice pick, Purpose purpose, int wealth) {
            look.timber = pick.pick(List.of("stripped_oak_log", "stripped_oak_log", "oak_log", "stripped_spruce_log"));
            look.wood = "oak";
            look.accent = pick.pick(List.of("spruce", "dark_oak", "oak"));
            look.boards = "oak_planks";
            look.plaster = pick.pick(List.of("white_terracotta", "calcite", "white_terracotta", "smooth_sandstone"));
            look.gable = pick.chance(0.5) ? look.plaster : "oak_planks";
            look.ground = pick.chance((purpose.isSolid() ? 0.7 : 0.2) + 0.04 * wealth) ? Wall.STONE : Wall.TIMBER;
            look.stone = List.of("andesite", "andesite", "tuff", "tuff", "cobbled_deepslate");
            look.ashlar = List.of("tuff_bricks", "tuff_bricks", "andesite", "tuff");
            look.quoin = "polished_tuff";
            look.trimStone = "tuff_brick";
            look.roof = "brick";
            look.roof2 = pick.pick(List.of("mangrove", "granite"));
            look.tiling = Tiling.PATCHED;
            look.verge = pick.chance(0.6) ? "spruce" : "oak";
            look.shutters = pick.chance(0.7);
            look.cloth = pick.pick(List.of("orange", "white", "green", "yellow"));
            look.path = List.of("gravel", "coarse_dirt", "tuff", "andesite");
            look.chimney = pick.chance(0.5) ? "tuff_bricks" : "cobblestone";
            look.chimneyTop = look.chimney.equals("tuff_bricks") ? "tuff_brick" : "cobblestone";
        }
    },

    /** Handelshafen: gemauerte Schaufronten mit Treppengiebeln, Ladebalken über dem Kai, Fachwerk nur nach hinten. */
    KANALHAFEN("Kanalhafen") {
        @Override
        void describe(Habit habit) {
            habit.gableFront = 0.88;
            habit.gableRow = 0.95;
            habit.halfHipped = 0;
            habit.jetty = 0;
            habit.widest = 9;
            habit.most = 3;
            habit.graded = true;
            habit.tall = 0.45;
            habit.veranda = 0;
            habit.porch = 0.12;
            habit.porchGable = 0;
            habit.balcony = 0;
            habit.helms = new int[][] {{0, 1, 2, 3}, {0, 2, 4, 6}};
            habit.bush = "azalea_leaves[persistent=true]";
            habit.boxes = 0.25;
            habit.fences = List.of("{k}_wall", "{w}_fence", "{g}");
            habit.plants = List.of("red_tulip", "white_tulip", "cornflower", "fern", "short_grass");
        }

        @Override
        void choose(Look look, Dice pick, Purpose purpose, int wealth) {
            boolean store = purpose == Purpose.LAGER || purpose == Purpose.HAFENHAUS || purpose == Purpose.RATHAUS;
            look.timber = pick.pick(List.of("stripped_oak_log", "stripped_spruce_log", "stripped_dark_oak_log"));
            look.wood = "spruce";
            look.accent = pick.pick(List.of("dark_oak", "spruce", "mangrove"));
            look.plaster = pick.pick(List.of("smooth_sandstone", "white_terracotta"));
            look.gable = look.plaster;
            look.front = true;
            look.upper = pick.chance(store ? 0.85 : 0.45) ? Wall.STONE : Wall.TIMBER;
            look.ground = look.upper == Wall.STONE || pick.chance(0.6) ? Wall.STONE : Wall.TIMBER;
            look.stone = List.of("stone_bricks", "stone_bricks", "andesite", "stone_bricks", "cracked_stone_bricks", "mossy_stone_bricks");
            look.ashlar = pick.pick(List.of(
                List.of("smooth_sandstone", "smooth_sandstone", "smooth_sandstone", "cut_sandstone", "sandstone"),
                List.of("smooth_sandstone", "smooth_sandstone", "sandstone"),
                List.of("bricks", "bricks", "bricks", "bricks", "granite"),
                List.of("bricks"),
                List.of("yellow_terracotta")));
            boolean pale = look.ashlar.contains("smooth_sandstone");
            look.quoin = pale ? "stone_bricks" : "smooth_sandstone";
            look.trimStone = pale ? "stone_brick" : "smooth_sandstone";
            look.roof = "brick";
            look.roof2 = pick.pick(List.of("granite", "mud_brick"));
            look.tiling = pick.chance(0.7) ? Tiling.PATCHED : Tiling.PLAIN;
            look.verge = pick.chance(0.5) ? "spruce" : "dark_oak";
            look.steep = pick.chance(0.45);
            look.stepped = true;
            look.corbels = look.upper == Wall.STONE;
            look.window = store || pick.chance(0.6) ? Window.TALL : Window.WIDE;
            look.shutters = pick.chance(0.6);
            look.cloth = pick.pick(List.of("blue", "red", "white", "cyan"));
            look.path = List.of("stone_bricks", "andesite", "cobblestone", "stone_bricks");
        }
    },

    /** Pfahlhütten im Moor: dunkles Holz, bemooste Dächer, die über die Laube herunterlaufen, schiefe rote Schlote. */
    NACHSEND("Nachsend") {
        @Override
        void describe(Habit habit) {
            habit.gableFront = 0.12;
            habit.halfHipped = 0.4;
            habit.jetty = 0;
            habit.widest = 7;
            habit.stilts = 3;
            habit.most = 1;
            habit.stores = 1;
            habit.low = true;
            habit.rows = false;
            habit.veranda = 0.8;
            habit.porch = 0.5;
            habit.porchGable = 0.2;
            habit.balcony = 0;
            habit.crooked = true;
            habit.helms = new int[][] {{0, 1, 2, 3}};
            habit.moss = 0.4;
            habit.bush = "mangrove_leaves[persistent=true]";
            habit.fences = List.of("{w}_fence", "{a}_fence");
            habit.plants = List.of("fern", "fern", "firefly_bush", "bush", "short_grass", "dead_bush");
            habit.soil = "podzol";
            habit.turf = "podzol";
            habit.leaves = "mangrove_leaves[persistent=true]";
        }

        @Override
        void choose(Look look, Dice pick, Purpose purpose, int wealth) {
            look.timber = pick.chance(0.7) ? "dark_oak_log" : "stripped_dark_oak_log";
            look.wood = "spruce";
            look.accent = pick.pick(List.of("dark_oak", "spruce"));
            look.upper = Wall.TIMBER;
            look.ground = look.upper;
            look.plaster = pick.pick(List.of("spruce_planks", "spruce_planks", "mud_bricks", "stripped_spruce_log"));
            look.gable = "spruce_planks";
            look.stone = List.of("mud_bricks", "mud_bricks", "packed_mud", "mossy_cobblestone");
            look.ashlar = List.of("mud_bricks", "mud_bricks", "packed_mud");
            look.quoin = "mud_bricks";
            look.trimStone = "mud_brick";
            look.roof = "dark_oak";
            look.roof2 = "spruce";
            look.tiling = Tiling.PATCHED;
            look.verge = "dark_oak";
            look.window = Window.SMALL;
            look.shutters = pick.chance(0.6);
            look.cloth = pick.pick(List.of("brown", "light_gray", "green", "white"));
            look.path = List.of("coarse_dirt", "podzol", "coarse_dirt", "gravel");
            look.chimney = "bricks";
            look.chimneyTop = "brick";
        }
    },

    /** Bergwerksdorf: unten dunkler Bruchstein, oben Blockbau, steile Dächer tief im Schnee, Galerien, Türen wie Stollen. */
    FUENFLICHT("Fünflicht") {
        @Override
        void describe(Habit habit) {
            habit.gableFront = 0.65;
            habit.halfHipped = 0.05;
            habit.jetty = 0;
            habit.widest = 8;
            habit.veranda = 0;
            habit.porch = 0.15;
            habit.balcony = 0.95;
            habit.gallery = true;
            habit.frame = true;
            habit.rows = false;
            habit.helms = new int[][] {{0, 2, 5, 7}, {0, 2, 4, 6}};
            habit.snow = 0.95;
            habit.fences = List.of("cobblestone_wall", "cobbled_deepslate_wall", "{w}_fence");
            habit.plants = Habit.WINTER_BEDS;
            habit.leaves = "spruce_leaves[persistent=true]";
        }

        @Override
        void choose(Look look, Dice pick, Purpose purpose, int wealth) {
            look.timber = pick.chance(0.6) ? "spruce_log" : "stripped_spruce_log";
            look.accent = pick.pick(List.of("spruce", "dark_oak", "mangrove"));
            look.ground = Wall.STONE;
            look.upper = pick.chance(0.5) ? Wall.LOGS : Wall.TIMBER;
            look.plaster = pick.pick(List.of("spruce_planks", "stripped_spruce_log", "dark_oak_planks"));
            look.gable = pick.chance(0.6) ? "spruce_planks" : "dark_oak_planks";
            look.stone = List.of("cobblestone", "cobblestone", "andesite", "tuff", "cobbled_deepslate");
            look.ashlar = pick.chance(0.5) ? List.of("cobbled_deepslate", "cobbled_deepslate", "tuff") : List.of("cobblestone", "cobblestone", "andesite", "cobbled_deepslate");
            look.quoin = "polished_deepslate";
            look.trimStone = "cobbled_deepslate";
            look.roof = pick.pick(List.of("spruce", "dark_oak", "cobbled_deepslate"));
            look.verge = look.roof.equals("spruce") ? "dark_oak" : "spruce";
            look.steep = pick.chance(0.85);
            look.window = pick.chance(0.6) ? Window.WIDE : Window.SMALL;
            look.cloth = pick.pick(List.of("red", "green", "white", "brown"));
            look.chimney = "cobblestone";
            look.chimneyTop = "cobblestone";
        }
    };

    /** Farben, die zusammenpassen: Balken, Gefache, Giebel, Ortgang und Läden. */
    private record Colours(String timber, String plaster, String gable, String trim, String accent) {

        void paint(Look look) {
            look.timber = timber;
            look.plaster = plaster;
            look.gable = gable;
            look.verge = trim;
            look.accent = accent;
        }
    }

    private static final List<Colours> NORDIC = List.of(
        // Rot und Ocker mit hellen Balken, wie an nordischen Kais
        new Colours("stripped_birch_log", "red_terracotta", "red_terracotta", "birch", "birch"),
        new Colours("stripped_pale_oak_log", "red_terracotta", "white_terracotta", "pale_oak", "pale_oak"),
        new Colours("stripped_spruce_log", "red_terracotta", "yellow_terracotta", "spruce", "dark_oak"),
        new Colours("stripped_pale_oak_log", "yellow_terracotta", "yellow_terracotta", "pale_oak", "dark_oak"),
        new Colours("stripped_birch_log", "yellow_terracotta", "red_terracotta", "birch", "spruce"),
        // Dunkles Fachwerk auf hellem oder gelbem Putz
        new Colours("spruce_log", "calcite", "calcite", "spruce", "spruce"),
        new Colours("stripped_dark_oak_log", "calcite", "red_terracotta", "spruce", "dark_oak"),
        new Colours("spruce_log", "yellow_terracotta", "yellow_terracotta", "spruce", "spruce"),
        // Rote Bretter
        new Colours("spruce_log", "mangrove_planks", "mangrove_planks", "birch", "birch"));

    public final String title;
    final Habit habit = new Habit();

    Style(String title) {
        this.title = title;
        describe(habit);
    }

    abstract void describe(Habit habit);

    abstract void choose(Look look, Dice pick, Purpose purpose, int wealth);

    final Look look(Dice dice, Purpose purpose, int wealth, Site site) {
        Look look = new Look();
        choose(look, dice.of("aussehen"), purpose, wealth);
        look.shown = site.shown();
        if (purpose == Purpose.KAPELLE) {
            look.window = Window.TALL;
        }
        return look;
    }

    /** Stehen die Häuser hier Wand an Wand? Sonst einzeln, versetzt am Hang oder am Steg. */
    public boolean buildsRows() {
        return habit.rows;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Style> byId(String id) {
        return Stream.of(values()).filter(style -> style.id().equalsIgnoreCase(id) || style.title.equalsIgnoreCase(id)).findFirst();
    }
}
