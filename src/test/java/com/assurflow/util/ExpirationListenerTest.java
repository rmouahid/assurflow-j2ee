package com.assurflow.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Duration;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class ExpirationListenerTest {

    private static final LocalDateTime JOUR = LocalDateTime.of(2026, 11, 22, 0, 0);

    @Test
    void avantDeuxHeuresLaProchaineExecutionEstLeJourMeme() {
        assertEquals(Duration.ofHours(1), ExpirationListener.delaiJusqua(JOUR.withHour(1), ExpirationListener.HEURE_QUOTIDIENNE));
        assertEquals(Duration.ofMinutes(1),
                ExpirationListener.delaiJusqua(JOUR.withHour(1).withMinute(59), ExpirationListener.HEURE_QUOTIDIENNE));
    }

    @Test
    void aDeuxHeuresPileOuApresLaProchaineExecutionEstLeLendemain() {
        assertEquals(Duration.ofHours(24), ExpirationListener.delaiJusqua(JOUR.withHour(2), ExpirationListener.HEURE_QUOTIDIENNE));
        assertEquals(Duration.ofHours(23), ExpirationListener.delaiJusqua(JOUR.withHour(3), ExpirationListener.HEURE_QUOTIDIENNE));
    }

    @Test
    void lArretDeLApplicationNeLaissePasDeThreadActif() throws InterruptedException {
        ExpirationListener listener = new ExpirationListener();
        listener.contextInitialized(null);
        listener.contextDestroyed(null);

        // Le thread a fini son travail ; on lui laisse le temps de se terminer.
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if (t.getName().equals("assurflow-expiration-contrats")) {
                t.join(2000);
            }
        }
        boolean threadActif = Thread.getAllStackTraces().keySet().stream()
                .anyMatch(t -> t.getName().equals("assurflow-expiration-contrats") && t.isAlive());
        assertFalse(threadActif);
    }

    @Test
    void sansHibernateDemarreLExpirationNeLevePasDErreur() {
        new ExpirationListener().expirer();
    }
}
