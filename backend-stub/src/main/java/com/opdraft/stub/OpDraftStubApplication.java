package com.opdraft.stub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;

@SpringBootApplication(exclude = {SecurityAutoConfiguration.class})
public class OpDraftStubApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpDraftStubApplication.class, args);
    }
}
