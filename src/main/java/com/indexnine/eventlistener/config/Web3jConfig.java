package com.indexnine.eventlistener.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.http.HttpService;

@Configuration
@EnableConfigurationProperties(EthereumProperties.class)
public class Web3jConfig {

    /**
     * HTTP JSON-RPC client used for all chain reads: eth_getLogs and
     * eth_blockNumber, for the historical sync, the on-demand backfill API,
     * and the live event poller alike.
     */
    @Bean
    public Web3j rpcWeb3j(EthereumProperties properties) {
        return Web3j.build(new HttpService(properties.getRpcUrl()));
    }
}
