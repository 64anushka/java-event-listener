package com.indexnine.eventlistener.exception;

public class RpcCallException extends RuntimeException {

    public RpcCallException(String message, Throwable cause) {
        super(message, cause);
    }

    public RpcCallException(String message) {
        super(message);
    }
}
