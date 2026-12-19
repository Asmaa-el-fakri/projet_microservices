package com.ticketflow.mcptoolserver.catalog;

public class CatalogUnavailableException extends RuntimeException {

    public CatalogUnavailableException(Throwable cause) {
        super("Catalogue indisponible", cause);
    }
}