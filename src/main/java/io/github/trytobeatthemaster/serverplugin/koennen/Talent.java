package io.github.trytobeatthemaster.serverplugin.koennen;

import static io.github.trytobeatthemaster.serverplugin.koennen.Field.*;



/** Die Kennungen stehen auch in den Spielerdaten und im Textbuch. Nie ändern. */
public enum Talent {
    STEIN("stein", BERGBAU, 1),
    TRITT("tritt", BERGBAU, 2),
    SETZLING("setzling", HOLZ, 1),
    SCHWUNG("schwung", HOLZ, 2),
    SAAT("saat", FELD, 1),
    NAEHE("naehe", FELD, 2),
    GESPUER("gespuer", ANGELN, 1),
    POST("post", ANGELN, 2),
    ARM("arm", BAUEN, 1),
    REIHE("reihe", BAUEN, 2),
    FUSS("fuss", REISEN, 1),
    NORDEN("norden", REISEN, 2),
    RUECKEN("ruecken", KAMPF, 1),
    STAND("stand", KAMPF, 2),
    AMBOSS("amboss", HANDWERK, 1),
    KUECHE("kueche", HANDWERK, 2),
    AUGE("auge", LEUTE, 1),
    OHR("ohr", LEUTE, 2);

    final String id;
    public final Field field;
    final int level;

    Talent(String id, Field field, int level) {
        this.id = id;
        this.field = field;
        this.level = level;
    }
}
