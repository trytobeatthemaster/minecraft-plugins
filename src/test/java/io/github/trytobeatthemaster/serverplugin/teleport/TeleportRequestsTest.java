package io.github.trytobeatthemaster.serverplugin.teleport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class TeleportRequestsTest {

    private final UUID anna = UUID.randomUUID();
    private final UUID ben = UUID.randomUUID();
    private final UUID cleo = UUID.randomUUID();
    private final TeleportRequests requests = new TeleportRequests();

    @Test
    void newestRequestIsAnsweredFirstAndOnlyOnce() {
        requests.add(anna, cleo, false, 0);
        requests.add(ben, cleo, true, 1);
        assertEquals(ben, requests.take(cleo, null, 2).sender());
        assertEquals(anna, requests.take(cleo, null, 2).sender());
        assertNull(requests.take(cleo, null, 2));
    }

    @Test
    void canAnswerASpecificPlayer() {
        requests.add(anna, cleo, false, 0);
        requests.add(ben, cleo, false, 1);
        assertEquals(anna, requests.take(cleo, anna, 2).sender());
        assertNull(requests.take(cleo, anna, 2));
    }

    @Test
    void requestsExpire() {
        requests.add(anna, ben, false, 0);
        assertNull(requests.take(ben, anna, TeleportRequests.LIFETIME_MILLIS));
    }

    @Test
    void leavingPlayerIsForgotten() {
        requests.add(anna, ben, false, 0);
        requests.forget(anna);
        assertNull(requests.take(ben, null, 1));
    }
}
