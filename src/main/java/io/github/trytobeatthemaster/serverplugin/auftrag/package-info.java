/**
 * Aufträge an Figuren: der gemeinsame Vertrag zwischen Auftraggebern und allen, die Figuren
 * führen, zuerst den Dorfbewohnern.
 *
 * <p>Wer Figuren führt, schreibt einen {@link io.github.trytobeatthemaster.serverplugin.auftrag.Body} und meldet eine
 * {@link io.github.trytobeatthemaster.serverplugin.auftrag.Troupe} an. Ablauf, Zeitgrenzen, Rang und Rückmeldung
 * übernimmt {@link io.github.trytobeatthemaster.serverplugin.auftrag.Agenda}.
 *
 * <p>Ohne Bukkit, damit sich alles testen lässt. Alles hier läuft nur im Haupt-Thread.
 */
package io.github.trytobeatthemaster.serverplugin.auftrag;
