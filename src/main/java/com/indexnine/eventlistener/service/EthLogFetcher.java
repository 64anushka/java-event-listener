package com.indexnine.eventlistener.service;

import com.indexnine.eventlistener.exception.RpcCallException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthBlockNumber;
import org.web3j.protocol.core.methods.response.EthLog;

import java.io.IOException;
import java.util.List;

/**
 * Thin wrapper around {@code eth_getLogs} with automatic retry/backoff for
 * transient RPC failures (network blips, rate limiting, node timeouts).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EthLogFetcher {

    private final Web3j rpcWeb3j;

    @Retryable(
            retryFor = RpcCallException.class,
            maxAttempts = 5,
            backoff = @Backoff(delay = 500, multiplier = 2.0, maxDelay = 10000)
    )
    public List<EthLog.LogResult> fetchLogs(EthFilter filter) {
        try {
            EthLog ethLog = rpcWeb3j.ethGetLogs(filter).send();
            if (ethLog.hasError()) {
                throw new RpcCallException("eth_getLogs RPC error: " + ethLog.getError().getMessage()
                        + " (code " + ethLog.getError().getCode() + ")");
            }
            return ethLog.getLogs();
        } catch (IOException e) {
            throw new RpcCallException("eth_getLogs call failed: " + e.getMessage(), e);
        }
    }

    @Recover
    public List<EthLog.LogResult> recover(RpcCallException e, EthFilter filter) {
        log.error("eth_getLogs exhausted all retry attempts", e);
        throw e;
    }

    @Retryable(
            retryFor = RpcCallException.class,
            maxAttempts = 5,
            backoff = @Backoff(delay = 500, multiplier = 2.0, maxDelay = 10000)
    )
    public long fetchLatestBlockNumber() {
        try {
            EthBlockNumber response = rpcWeb3j.ethBlockNumber().send();
            if (response.hasError()) {
                throw new RpcCallException("eth_blockNumber RPC error: " + response.getError().getMessage()
                        + " (code " + response.getError().getCode() + ")");
            }
            return response.getBlockNumber().longValue();
        } catch (IOException e) {
            throw new RpcCallException("eth_blockNumber call failed: " + e.getMessage(), e);
        }
    }

    @Recover
    public long recoverLatestBlockNumber(RpcCallException e) {
        log.error("eth_blockNumber exhausted all retry attempts", e);
        throw e;
    }
}
