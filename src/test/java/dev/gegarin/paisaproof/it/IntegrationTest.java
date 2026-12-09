package dev.gegarin.paisaproof.it;

import dev.gegarin.paisaproof.TestcontainersConfiguration;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Full app on a random port, against real MySQL 8.4 and MongoDB 7 in Docker (one pair shared by all tests). */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"paisaproof.admin.username=" + Api.ADMIN, "paisaproof.admin.password=" + Api.ADMIN_PASSWORD})
@Import(TestcontainersConfiguration.class)
public @interface IntegrationTest {}
