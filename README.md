# Cafe Radar

Angular + Spring Boot. Cafe data from OpenStreetMap; cafes are cached in the database.

## Run

Two terminals, both starting in `cafe-radar`:

    cd backend; .\mvnw.cmd spring-boot:run    # :8080

    cd frontend; npm start                    # http://localhost:4200

## Use Neon instead of the in-memory database

Fill in `backend/neon.properties` (gitignored, holds your password), then restart the backend. The backend talks to Neon over HTTPS (port 443), so a blocked port 5432 does not matter.
To turn Neon off again, put `#` back in front of the three lines.

## Deploy on Render

New Web Service → this repo → language Docker → instance type Free.
To cache cafes in Neon, set `SPRING_DATASOURCE_URL` (`jdbc:postgresql://<host>/<database>`), `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` under Environment.
