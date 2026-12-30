package com.matchme;

import com.matchme.common.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class MatchmeApplication {

    public static void main(String[] args) {
        SpringApplication.run(MatchmeApplication.class, args);
    }
}
