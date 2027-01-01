package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.sprache.Talk;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/** Eine Seite gilt nur im aktuellen Fenster und nur mit den Knöpfen, die wirklich zu sehen sind. */
final class TalkWindow {

    private static final Key KEY = Key.key("serverplugin", "gespraech");
    private static final int FRONT = 4;
    private static final int READING = 8;
    static final String BARGAIN = "handel:";
    static final String TEXT = "text";
    static final int MAX_TEXT = 120;
    private static final Choice SAY = new Choice("sagen", "Sagen", NamedTextColor.YELLOW);
    private static final Choice EXIT = new Choice("ende", "Tschüss", NamedTextColor.WHITE);
    static final List<Choice> QUESTIONS = List.of(
        new Choice("befinden", "Wie geht es dir?", NamedTextColor.WHITE),
        new Choice("neues", "Was gibt es Neues?", NamedTextColor.WHITE),
        new Choice("tun", "Was machst du gerade?", NamedTextColor.WHITE),
        new Choice("witz", "Erzähl einen Witz", NamedTextColor.WHITE));

    record Choice(String id, String label, NamedTextColor color, String hint) {
        Choice(String id, String label, NamedTextColor color) {
            this(id, label, color, null);
        }
    }

    record Page(int number, long since, List<Choice> buttons) {

        Choice clicked(Float shown, String id, long now) {
            if (shown == null || shown != number || id == null || id.startsWith(BARGAIN) && now - since < READING) {
                return null;
            }
            return EXIT.id().equals(id) ? EXIT : buttons.stream().filter(button -> button.id().equals(id)).findFirst().orElse(null);
        }
    }

    private Page page;
    private List<Choice> choices = List.of();

    static boolean matches(Key key) {
        return KEY.equals(key);
    }

    Choice clicked(DialogResponseView view, Mind mind) {
        return page == null || !mind.id().toString().equals(view.getText("wer")) ? null
            : page.clicked(view.getFloat("seite"), view.getText("tat"), Kit.tick());
    }

    void hide() {
        page = null;
    }

    static List<Choice> buttons(List<Choice> choices, boolean waiting, boolean more) {
        List<Choice> buttons = new ArrayList<>(List.of(SAY));
        if (!waiting) {
            int split = Math.min(FRONT, choices.size());
            if (more) {
                buttons.add(new Choice("vorne", "Zurück", NamedTextColor.WHITE));
                buttons.addAll(QUESTIONS);
                buttons.addAll(choices.subList(split, choices.size()));
            } else {
                buttons.add(new Choice("plaudern", "Plaudern …", NamedTextColor.AQUA));
                buttons.addAll(choices.subList(0, split));
            }
        }
        return buttons;
    }

    void show(Player player, Mind mind, Kit kit, Dialogue dialogue, List<Choice> actions, String note, String waiting, boolean more) {
        if (actions != null) {
            choices = List.copyOf(actions);
        }
        List<Choice> buttons = buttons(choices, waiting != null, more);
        int number = page == null ? ThreadLocalRandom.current().nextInt(1, 10_000_000) : page.number() + 1;
        page = new Page(number, Kit.tick(), buttons);
        String state = mind.mood(kit.now()).title() + " · " + mind.bonds().standing(player.getUniqueId()).title();
        List<DialogBody> body = new ArrayList<>();
        List<Talk.Line> lines = dialogue.visible();
        int past = lines.size();
        if (past > 0 && !lines.getLast().visitor()) {
            past--;
        }
        // Ein einziger Absatz, jeder weitere kostet Höhe für die Knöpfe
        String history = lines.subList(0, past).stream().map(line -> "\n" + (line.visitor() ? "Du" : mind.name()) + ": " + line.text())
            .collect(Collectors.joining());
        body.add(DialogBody.plainMessage(Component.text(state, NamedTextColor.DARK_AQUA)
            .append(Component.text(history, NamedTextColor.GRAY)), 300));
        if (past < lines.size()) {
            body.add(DialogBody.plainMessage(Component.text(mind.name() + ": " + lines.getLast().text(), NamedTextColor.WHITE), 300));
        }
        if (waiting != null) {
            body.add(DialogBody.plainMessage(Component.text(waiting, NamedTextColor.WHITE), 300));
        }
        if (note != null) {
            body.add(DialogBody.plainMessage(Component.text(note, NamedTextColor.GRAY), 300));
        }
        if (kit.actor(player).isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text(mind.name() + " merkt sich davon nichts, das zählt nur im normalen Spiel.",
                NamedTextColor.GRAY), 300));
        }
        Component title = Component.text(mind.title(), NamedTextColor.GOLD);
        List<ActionButton> shown = buttons.stream().map(choice -> button(choice, mind, number)).toList();
        player.showDialog(Dialog.create(factory -> factory.empty().base(DialogBase.builder(title).pause(false)
            .afterAction(DialogBase.DialogAfterAction.NONE).body(body)
            .inputs(List.of(DialogInput.text(TEXT, Component.text("Etwas anderes sagen")).maxLength(MAX_TEXT).width(300).build())).build())
            .type(DialogType.multiAction(shown, button(EXIT, mind, number), 2))));
    }

    private ActionButton button(Choice choice, Mind mind, int number) {
        return ActionButton.builder(Component.text(choice.label(), choice.color())).width(150)
            .tooltip(choice.hint() == null ? null : Component.text(choice.hint()))
            .action(DialogAction.customClick(KEY, BinaryTagHolder.binaryTagHolder(
                "{\"wer\":\"" + mind.id() + "\",\"tat\":\"" + choice.id() + "\",\"seite\":" + number + "}"))).build();
    }
}
