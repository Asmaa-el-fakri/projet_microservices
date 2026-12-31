package com.ticketflow.ticketservice.exceptions;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    // Deux controles simultanes du meme billet : le second recoit 409
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail handleConflict(ObjectOptimisticLockingFailureException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Le billet vient d'etre modifie : reessayez");
    }
}