# ShopCart

A small Java 21 and Spring Boot storefront for practicing application delivery. Open the store, change item quantities, and verify the price against the API. Prices are in whole Indian rupees. Refreshing clears the browser cart. The service stores no customer data and processes no payments.

## Build and run in PowerShell

Install a JDK 21 and Maven 3.9+. Run from the directory containing pom.xml. The first build downloads dependencies from Maven Central.

```powershell
java -version
mvn -version
mvn clean package
java -jar .\target\shopcart-1.0.0.jar
```

Wait for the startup log, then visit [the store](http://localhost:8080/). Stop with Ctrl+C. To use another port, set `$env:PORT = "8081"` before launching and adjust the URLs.

## Smoke test in a second terminal

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8080/api/products
$body = @{desk=2; mouse=1} | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/cart/quote -ContentType 'application/json' -Body $body
```

Expect UP, four products, then quantity 3 and totalInr 2597. Repeat the same cart in the browser. Unknown product IDs and quantities outside 1–99 return HTTP 400. An empty JSON object clears the quote.

## Deployment handover

- Run `mvn test` for the Spring MVC tests. The package command also runs them.
- The executable JAR includes the static site. No database, separate frontend server or credentials are needed.
- Liveness uses GET `/actuator/health/liveness` and readiness uses GET `/actuator/health/readiness`.
- Logs go to the console. Use a local or isolated development environment. The demo has no authentication.
- Commit the source, pom.xml, README and .gitignore. Leave target/ out of Git.
- Practice tasks include building a container, running tests in CI, and deploying with health checks. Infrastructure files are intentionally left for the learner.

## CI Pipeline
Automated builds and Docker image publishing using Jenkins and AWS ECR.
