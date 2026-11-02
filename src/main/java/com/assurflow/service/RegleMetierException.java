package com.assurflow.service;

/**
 * Règle métier non respectée. Le message est destiné à l'utilisateur, qui le
 * voit en message flash.
 */
public class RegleMetierException extends RuntimeException {

    public RegleMetierException(String message) {
        super(message);
    }
}
