package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Example;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;

public final class ExampleLand {
    public static void write(Path folder) throws IOException {
        for (String name : List.of("stadtentwurf.json", "zielplan.json", "ortsblatt.json")) {
            Files.writeString(folder.resolve(name), Example.text(name));
        }
    }

    public static Land survey(Drafts.Plan plan) {
        var town = plan.place("beispiel", "winter", Path.of("."));
        var plots = new Plots(town.x(), town.z(), Catalog.standard(),
            plan.town().plan(), new Allotment());
        var territory = new Territory(town, plan.layout(), plots, new Territory.Saved(Sample.FIELD, new HashMap<>()));
        for (int x = town.x() + 65; x < town.x() + 79; x++) {
            for (int z = town.z() - 57; z < town.z() - 44; z++) {
                territory.prints.computeIfAbsent(Field.key(x >> 4, z >> 4), any -> Prints.none()).place(x, 75, z, true);
            }
        }
        territory.use(territory.drawing().get());
        return new Land(territory.terrain(), plots);
    }
}
