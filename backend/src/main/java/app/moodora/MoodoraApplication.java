package app.moodora;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MoodoraApplication {
    public static void main(String[] args) {
        SpringApplication.run(MoodoraApplication.class, args);
    }
}
