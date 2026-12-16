package com.ticketflow.notificationservice.service;

// Evenement qui ne respecte pas le contrat : il part dans le topic d'echec (DLT).
public class InvalidEventException extends RuntimeException {

    public InvalidEventException(String message) {
        super(message);
    }
}