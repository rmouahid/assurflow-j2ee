package com.assurflow.dao;

import com.assurflow.model.BaseEntity;
import java.util.List;
import java.util.Optional;

/**
 * Opérations CRUD communes à tous les DAO.
 *
 * <p><b>Un DAO n'ouvre jamais de transaction</b> : c'est le rôle du service,
 * via {@code Tx.run} ou {@code Tx.call}. Un DAO ne contient aucune règle métier.
 *
 * @param <T> type d'entité géré
 */
public interface GenericDao<T extends BaseEntity> {

    /** Renvoie l'entité d'identifiant {@code id}, si elle existe. */
    Optional<T> findById(Long id);

    /** Renvoie toutes les entités, triées par identifiant. */
    List<T> findAll();

    /** Renvoie la page {@code page} (à partir de 0) de {@code taille} entités, triées par identifiant. */
    List<T> findPage(int page, int taille);

    /** Renvoie le nombre total d'entités. */
    long count();

    /** Enregistre l'entité : {@code persist} si elle est nouvelle, {@code merge} sinon ; renvoie l'entité gérée. */
    T save(T entite);

    /** Supprime l'entité. */
    void delete(T entite);
}
