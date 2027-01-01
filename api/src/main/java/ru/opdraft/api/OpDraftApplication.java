package ru.opdraft.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Import;
import ru.opdraft.aiclient.AiClientConfiguration;

@SpringBootApplication
@EnableCaching
@Import(AiClientConfiguration.class)
public class OpDraftApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpDraftApplication.class, args);
    }
}
