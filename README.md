# Cafe Radar

Angular + Spring Boot. Cafe data from OpenStreetMap; cafes are cached in the database.

## Run

Two terminals, both starting in `cafe-radar`:

    cd backend; .\mvnw.cmd spring-boot:run    # :8080

    cd frontend; npm start                    # http://localhost:4200

## Use Neon instead of the in-memory database

Fill in `backend/neon.properties` (gitignored, holds your password), then restart the backend. The backend talks to Neon over HTTPS (port 443), so a blocked port 5432 does not matter.
To turn Neon off again, put `#` back in front of the three lines.
