package io.github.trytobeatthemaster.serverplugin.auftrag;

/** Ein Nein. text ist ein fertiger Satz ohne Namen davor und sagt, was stattdessen ginge. */
public record Refusal(Reason reason, String text) {

    public Refusal(Reason reason) {
        this(reason, reason.text());
    }
}
