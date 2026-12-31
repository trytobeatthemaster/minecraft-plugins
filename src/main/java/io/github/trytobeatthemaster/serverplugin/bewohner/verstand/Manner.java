package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/**
 * Wie sein Wesen färbt, was er im Auftrag tut. Der Auftrag bleibt derselbe, zwei Bewohner führen ihn trotzdem verschieden
 * aus.
 *
 * @param pace    Aufschlag auf das Tempo, um 1
 * @param flight  so weit läuft er vor etwas weg
 * @param alarm   so nah darf ein Gegner kommen, bevor er stehen bleibt, 0 wenn ihn das nicht aufhält
 * @param shy     kommt ein Gegner so nah heran, läuft auch der Mutigste davon
 * @param calming Sekunden, bis er sich nach einer Gefahr wieder hinaustraut
 * @param chatty  spricht unterwegs auch von sich aus
 */
public record Manner(double pace, double flight, double alarm, double shy, int calming, boolean chatty) {

    private static final double WEARY = 20;

    public static Manner of(Mind mind) {
        int brave = mind.traits().get(Trait.MUTIG);
        double pace = 1 + 0.05 * mind.traits().get(Trait.FLEISSIG) + (mind.adult() ? 0 : 0.1)
            - (mind.needs().get(Need.RUHE) < WEARY ? 0.1 : 0);
        return new Manner(pace, 14 - 2 * brave, brave < 0 ? 12 - brave : brave > 0 ? 0 : 10, brave > 0 ? 6 : 9, 3 - brave,
            mind.traits().get(Trait.GESELLIG) >= 0);
    }

    /** Abstand, den er zu jemandem hält, mit dem er geht. */
    public static double company(Standing standing) {
        return switch (standing) {
            case VERFEINDET, MISSTRAUISCH -> 5;
            case FREMD -> 3.5;
            case BEKANNT -> 3;
            case BEFREUNDET, ENG_BEFREUNDET -> 2.2;
        };
    }
}
