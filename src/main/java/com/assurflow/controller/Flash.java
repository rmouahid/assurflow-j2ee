package com.assurflow.controller;

import java.io.Serializable;

/**
 * Message affiché une fois, après une redirection.
 *
 * @param type    classe d'alerte Bootstrap : {@code success}, {@code danger}, {@code warning} ou {@code info}
 * @param message texte affiché à l'utilisateur
 */
public record Flash(String type, String message) implements Serializable {
}
