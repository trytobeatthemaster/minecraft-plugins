package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.OptionalDouble;

/** Körper einer Figur: das Einzige, was ein Paket für seine Figuren selbst schreiben muss. */
public interface Body {

    /** Eine laufende Handlung. */
    interface Act {
        /** So oft, wie die Figur {@link Agenda#tick} ruft. */
        Status tick();

        /** Genau einmal und immer, auch nach {@link Status#DONE}. Nimmt alles zurück, was die Handlung verändert hat. */
        default void stop() {
        }
    }

    /** @param problem nur bei misslungenen Handlungen, sonst null */
    record Status(boolean finished, Reason problem) {
        public static final Status RUNNING = new Status(false, null);
        public static final Status DONE = new Status(true, null);

        public static Status failed(Reason problem) {
            return new Status(true, problem);
        }
    }

    /**
     * Beginnt eine Handlung. {@link Action.Mark} und {@link Target.InRole} kommen hier nie an.
     *
     * @param assignment wozu sie gehört: Der Rang bestimmt die Farbe der Sprechblase, eine Probe hinterlässt nichts
     */
    Act begin(Action action, Assignment assignment);

    /** Leer, wenn einer von beiden fehlt oder in einer anderen Welt ist. */
    OptionalDouble distance(Target from, Target to);

    /** 0 bis 1 */
    double health();

    /** 0 bis 23999 */
    long dayTime();
}
