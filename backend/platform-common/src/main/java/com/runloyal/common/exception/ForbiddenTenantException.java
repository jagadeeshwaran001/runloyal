package com.runloyal.common.exception;

import org.springframework.http.HttpStatus;

public class ForbiddenTenantException extends DomainException {
    public ForbiddenTenantException(String message) {
        super(HttpStatus.FORBIDDEN, "TENANT_ACCESS_DENIED", message);
    }
}
