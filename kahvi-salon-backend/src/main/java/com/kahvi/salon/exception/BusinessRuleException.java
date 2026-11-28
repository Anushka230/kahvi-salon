package com.kahvi.salon.exception;

import org.springframework.http.HttpStatus;

/** A request that is well-formed but violates a business rule (closed day, past date, bad transition...). */
public class BusinessRuleException extends ApiException {
    public BusinessRuleException(String message) { super(HttpStatus.UNPROCESSABLE_ENTITY, message); }
}
