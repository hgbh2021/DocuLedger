package com.docledger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DocLedgerApplication {

    public static void main(String[] args) {
        SpringApplication.run(DocLedgerApplication.class, args);
    }
}
