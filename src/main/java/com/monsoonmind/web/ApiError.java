package com.monsoonmind.web;

import java.time.Instant;

/** The error shape from the API contract: {timestamp, status, error, message}. */
public record ApiError(Instant timestamp, int status, String error, String message) {}