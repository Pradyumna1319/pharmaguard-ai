package com.caseintake.exception;

/** The daily allowance is used up, so further documents cannot be processed either. */
public class QuotaExhaustedException extends LlmException {

    public QuotaExhaustedException(String message) {
        super(message);
    }
}
