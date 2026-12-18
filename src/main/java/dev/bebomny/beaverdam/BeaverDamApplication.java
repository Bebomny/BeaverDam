package dev.bebomny.beaverdam;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BeaverDamApplication {

    public static void main(String[] args) {
        SpringApplication.run(BeaverDamApplication.class, args);
    }

}
