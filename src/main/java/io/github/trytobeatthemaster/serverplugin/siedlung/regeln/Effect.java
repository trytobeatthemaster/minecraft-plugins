package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Was ein Bauwerk über Betten, Arbeit und Lager hinaus bewirkt. Je Stufe mit einer Stärke. */
public enum Effect {
    /** erspart den Gang zum Bach */
    WASSER,
    LICHT,
    WEG,
    /** warnt früher vor Gefahr */
    WARNUNG,
    SCHUTZ,
    TREFFPUNKT,
    /** trägt Schnee, brennt schlechter */
    FEST,
    WAHRZEICHEN,
    /** Werkzeug hält länger */
    WERKZEUGPFLEGE,
    /** Händler nehmen mehr mit */
    KARREN,
    /** mehr Kekse aus derselben Nahrung */
    OFEN,
    /** Nachbarorte bleiben gewogen */
    POST
}
