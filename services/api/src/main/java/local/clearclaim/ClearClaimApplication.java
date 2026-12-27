package local.clearclaim;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ClearClaimApplication {
    public static void main(String[] args) { SpringApplication.run(ClearClaimApplication.class, args); }
}
