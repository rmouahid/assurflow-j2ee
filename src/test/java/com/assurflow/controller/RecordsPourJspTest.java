package com.assurflow.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Les records lus par les JSP exposent leurs composants en propriétés JavaBean :
 * sans getters, l'EL de Tomcat 10.1 lève PropertyNotFoundException.
 */
class RecordsPourJspTest {

    private static Set<String> proprietes(Class<?> type) throws IntrospectionException {
        return Arrays.stream(Introspector.getBeanInfo(type, Object.class).getPropertyDescriptors())
                .filter(p -> p.getReadMethod() != null)
                .map(PropertyDescriptor::getName)
                .collect(Collectors.toSet());
    }

    @Test
    void flashLisibleEnEl() throws IntrospectionException {
        assertEquals(Set.of("type", "message"), proprietes(Flash.class));
    }

    @Test
    void utilisateurSessionLisibleEnEl() throws IntrospectionException {
        assertEquals(Set.of("id", "prenom", "nom", "role", "clientId"), proprietes(UtilisateurSession.class));
    }
}
