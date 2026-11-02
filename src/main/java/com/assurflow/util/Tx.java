package com.assurflow.util;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityTransaction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Transactions explicites des services, sur l'{@code EntityManager} de la requête.
 *
 * <pre>{@code
 * Client client = Tx.call(em -> { ...; return client; });
 * Tx.run(em -> contrat.setStatut(StatutContrat.ACTIF));
 * }</pre>
 *
 * <p>Sans transaction active : {@code begin}, travail, {@code commit} ; en cas
 * de {@code RuntimeException}, {@code rollback} puis relance. Si une
 * transaction est déjà active, le travail y participe simplement : un service
 * peut en appeler un autre sans ouvrir de transaction imbriquée.
 */
public final class Tx {

    private Tx() {
    }

    /**
     * Exécute {@code travail} dans une transaction et renvoie son résultat.
     */
    public static <T> T call(Function<EntityManager, T> travail) {
        EntityManager em = JpaUtil.em();
        EntityTransaction tx = em.getTransaction();
        if (tx.isActive()) {
            return travail.apply(em);
        }
        tx.begin();
        try {
            T resultat = travail.apply(em);
            tx.commit();
            return resultat;
        } catch (RuntimeException e) {
            if (tx.isActive()) {
                tx.rollback();
            }
            throw e;
        }
    }

    /**
     * Exécute {@code travail} dans une transaction.
     */
    public static void run(Consumer<EntityManager> travail) {
        call(em -> {
            travail.accept(em);
            return null;
        });
    }
}
