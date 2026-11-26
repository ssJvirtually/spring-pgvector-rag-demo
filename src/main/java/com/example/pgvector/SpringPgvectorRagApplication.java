package com.example.pgvector;

import io.hypersistence.utils.spring.repository.BaseJpaRepositoryImpl;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication
@EnableJpaRepositories(
    basePackages = "com.example.pgvector.repository",
    repositoryBaseClass = BaseJpaRepositoryImpl.class
)
public class SpringPgvectorRagApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpringPgvectorRagApplication.class, args);
    }
}
