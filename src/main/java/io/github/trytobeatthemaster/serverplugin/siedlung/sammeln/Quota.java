package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

/** Nachpflanzen gehört zum Fällen. Für die Schonung gibt es eigene Setzlinge. */
record Quota(int day, int trees, int seedlings) {

    Quota today(int now) {
        return now == day ? this : new Quota(now, 0, 0);
    }

    boolean canFell() {
        return trees < 6;
    }

    boolean canPlant() {
        return seedlings < 4;
    }

    Quota fell() {
        return new Quota(day, trees + 1, seedlings);
    }

    Quota plant() {
        return new Quota(day, trees, seedlings + 1);
    }
}
