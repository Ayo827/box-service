package com.example.boxservice.service;

public class DuplicateTxrefException extends RuntimeException {

    public DuplicateTxrefException(String txref) {
        super("A box with txref %s already exists".formatted(txref));
    }
}
