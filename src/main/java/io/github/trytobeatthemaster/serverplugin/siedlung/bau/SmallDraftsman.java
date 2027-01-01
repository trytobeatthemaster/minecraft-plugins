package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.hausbau.Terrain;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung.Instructions;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung.Palette;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung.Sheet;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Zeichnet alles mit eigener Anleitung: Steg, Brunnen, Markt und so weiter. */
public final class SmallDraftsman implements Draftsman {

    @Override
    public boolean draws(String work) {
        return Instructions.find(work).isPresent();
    }

    @Override
    public Optional<BuildPlan> draw(Order order, Backup before) {
        return draw(order, Terrain.site(before, new Tract(order.parcel()))).map(Drawn::drawing);
    }

    /** Die Straßen auf dem Bauplatz, genauso gedreht wie er. */
    private static Site ways(Parcel parcel, Site site) {
        Set<Parcel.Way> ways = Set.copyOf(parcel.ways());
        return new Site(site.extent(), site.street(), (x, z) -> ways.contains(new Parcel.Way(parcel.x() + x, parcel.z() + z)));
    }

    Optional<Drawn> draw(Order order, Site site) {
        Instructions.Entry entry = Instructions.find(order.work()).orElseThrow();
        Sheet sheet = new Sheet(site, ways(order.parcel(), site), Palette.of(order.town().style()), order.seed());
        if (sheet.isEmpty() || sheet.width() < entry.width() || sheet.length() < entry.depth()) {
            return Optional.empty();
        }
        entry.instruction().draw(sheet, Math.clamp(order.stage(), 1, entry.stages()));
        Sheet.Result result = sheet.finish();
        Map<Pos, Drawing.Column> columns = new HashMap<>();
        result.columns().forEach((pos, ground) -> columns.put(pos, new Drawing.Column(ground.level(), ground.fills())));
        Drawing drawing = new Drawing(site.extent() + 1, result.depth(), result.parts(), result.floor(), columns);
        return Optional.of(order.ruin() ? new Drawn(Ruin.of(drawing, order.seed()), Furnishing.NONE, null)
            : new Drawn(drawing, new Furnishing(result.door(), result.beds(), result.workplaces(), result.stores()), null));
    }
}
