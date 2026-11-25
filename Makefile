.PHONY: backend-run backend-test
backend-run:
	cd backend && mvn spring-boot:run

backend-test:
	cd backend && mvn test
