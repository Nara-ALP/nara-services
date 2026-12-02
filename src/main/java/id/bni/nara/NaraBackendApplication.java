package id.bni.nara;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class NaraBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(NaraBackendApplication.class, args);
    }
}
