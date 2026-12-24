package com.aman.LibraryManagementSystem;

import com.aman.LibraryManagementSystem.config.CirculationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(CirculationProperties.class)
public class LibraryApplication {

    public static void main(String[] args) {
        System.out.println("Welcome to library management system");
        SpringApplication.run(LibraryApplication.class, args);
    }
}
