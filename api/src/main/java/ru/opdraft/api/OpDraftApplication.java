package ru.opdraft.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class OpDraftApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpDraftApplication.class, args);
    }
}
