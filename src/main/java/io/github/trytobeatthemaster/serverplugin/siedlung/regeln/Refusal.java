package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.UUID;

/** Ein abgelehnter Antrag und wer am schärfsten dagegen war. */
record Refusal(String work, UUID speaker, UUID opponent, int day, int times) {
}
