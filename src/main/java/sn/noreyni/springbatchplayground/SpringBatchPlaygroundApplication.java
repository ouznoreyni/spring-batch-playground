package sn.noreyni.springbatchplayground;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import sn.noreyni.springbatchplayground.config.MsisdnGenerationProperties;

@SpringBootApplication
@EnableConfigurationProperties(MsisdnGenerationProperties.class)
public class SpringBatchPlaygroundApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpringBatchPlaygroundApplication.class, args);
    }
}
