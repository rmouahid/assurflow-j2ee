package com.assurflow.controller;

import java.io.Serializable;

/**
 * Message affiché une fois, après une redirection.
 *
 * <p>Les getters {@code getType()} et {@code getMessage()} existent pour les JSP :
 * l'EL de Tomcat 10.1 (EL 5.0) ne lit pas les composants d'un record,
 * seulement les propriétés JavaBean ({@code ${flash.type}}).
 *
 * @param type    classe d'alerte Bootstrap : {@code success}, {@code danger}, {@code warning} ou {@code info}
 * @param message texte affiché à l'utilisateur
 */
public record Flash(String type, String message) implements Serializable {

    public String getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }
}
