package dev.gegarin.paisaproof;

import org.springframework.boot.SpringApplication;

public class TestPaisaproofApplication {

	public static void main(String[] args) {
		SpringApplication.from(PaisaproofApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
