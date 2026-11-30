# 5GIS

Optimal 5G tower planner built with Java 17 and Spring Boot.

## Run

Start the application with Maven:

```sh
mvn spring-boot:run
```

The health endpoint is available at `GET http://localhost:8080/api/health` and returns:

```json
{"status":"UP"}
```

Run the tests with:

```sh
mvn test
```
