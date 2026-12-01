package com.indexnine.eventlistener.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.retry.annotation.EnableRetry;

@AutoConfiguration
@AutoConfigurationPackage(basePackages = "com.indexnine.eventlistener")
@ComponentScan(basePackages = {
        "com.indexnine.eventlistener.service",
        "com.indexnine.eventlistener.handler",
        "com.indexnine.eventlistener.web3",
        "com.indexnine.eventlistener.controller",
        "com.indexnine.eventlistener.exception",
        "com.indexnine.eventlistener.config"
})
@EnableRetry
public class EventListenerAutoConfiguration {
}
