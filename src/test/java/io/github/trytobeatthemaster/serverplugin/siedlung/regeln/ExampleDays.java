package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

public final class ExampleDays {
    private final World world = new World(33, Player.GELEGENTLICH, new Start(true, true));

    public Realm realm() {
        return world.realm;
    }

    public void next() {
        world.near = true;
        world.step(Nudges.NONE);
    }
}
