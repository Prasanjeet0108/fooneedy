package com.foodbridge.service;

/** The request is valid but clashes with the current state (e.g. delivering a cancelled allocation). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
