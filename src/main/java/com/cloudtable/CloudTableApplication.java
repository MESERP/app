package com.cloudtable;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.cloudtable.mapper")
public class CloudTableApplication {

    public static void main(String[] args) {
        SpringApplication.run(CloudTableApplication.class, args);
    }
}
