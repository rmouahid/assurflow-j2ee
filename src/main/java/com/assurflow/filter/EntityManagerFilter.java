package com.assurflow.filter;

import com.assurflow.util.JpaUtil;
import jakarta.persistence.EntityManager;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import java.io.IOException;
import java.util.function.Supplier;

/**
 * Ouvre un {@code EntityManager} par requête, le lie au thread, puis le ferme
 * quoi qu'il arrive. Une transaction restée ouverte (exception non gérée) est
 * annulée. Déclaré dans {@code web.xml}, pour maîtriser l'ordre des filtres.
 */
public class EntityManagerFilter implements Filter {

    private final Supplier<EntityManager> fabrique;

    public EntityManagerFilter() {
        this(() -> JpaUtil.emf().createEntityManager());
    }

    EntityManagerFilter(Supplier<EntityManager> fabrique) {
        this.fabrique = fabrique;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        EntityManager em = fabrique.get();
        JpaUtil.bind(em);
        try {
            chain.doFilter(request, response);
        } finally {
            try {
                if (em.getTransaction().isActive()) {
                    em.getTransaction().rollback();
                }
            } finally {
                em.close();
                JpaUtil.unbind();
            }
        }
    }
}
