package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/** Eine Neuigkeit wurde gerade weitererzählt. */
public record Told(Mind teller, Memory news) {
}
