package com.ticketflow.mcptoolserver.mcp;

// Erreur d'exécution d'un outil (arguments invalides, événement introuvable) : renvoyée au modèle
// dans le résultat de l'outil, avec isError=true, pour qu'il puisse corriger son appel.
public class ToolException extends RuntimeException {

    public ToolException(String message) {
        super(message);
    }
}