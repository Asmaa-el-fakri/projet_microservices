package com.ticketflow.notificationservice.config;


import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @SuppressWarnings("unused")
    private void sample(String value) {
    }

    @Test
    void aValidationFailureListsTheInvalidFields() throws Exception {
        BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "request");
        result.addError(new FieldError("request", "quantity", "doit être positif"));
        MethodParameter parameter = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("sample", String.class), 0);

        ProblemDetail problem = handler.handleValidation(new MethodArgumentNotValidException(parameter, result));

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getProperties()).containsKey("errors");
        assertThat(String.valueOf(problem.getProperties().get("errors"))).contains("quantity");
    }

    @Test
    void anUnreadableBodyAnswers400() {
        ProblemDetail problem = handler.handleUnreadable(
                new HttpMessageNotReadableException("illisible", new MockHttpInputMessage(new byte[0])));

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getDetail()).doesNotContain("Exception");
    }

    @Test
    void aConcurrentUpdateAnswers409() {
        ProblemDetail problem = handler.handleConcurrentUpdate(
                new ObjectOptimisticLockingFailureException(Object.class, 1L));

        assertThat(problem.getStatus()).isEqualTo(409);
    }

    @Test
    void anIntegrityViolationAnswers409WithoutLeakingTheSql() {
        ProblemDetail problem = handler.handleIntegrity(
                new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getDetail()).doesNotContain("constraint").doesNotContain("SQL");
    }
}