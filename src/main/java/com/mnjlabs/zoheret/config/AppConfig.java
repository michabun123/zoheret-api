package com.mnjlabs.zoheret.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AppConfig {

    /** "Today" is always today in Israel, wherever the server runs. */
    @Bean
    Clock clock(AppProperties properties) {
        return Clock.system(properties.zone());
    }
}
