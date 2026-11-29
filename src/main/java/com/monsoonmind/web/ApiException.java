package com.monsoonmind.web;

import org.springframework.http.HttpStatus;

/** Throw this from a service or controller to send a clean error to the browser. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}