# Movie Booking Backend API

## Architecture & Tech Stack
- **Java 17** & **Spring Boot 3**
- **Database**: MySQL (Hibernate/JPA)
- **Cache & Rate Limiting**: Redis, Bucket4j
- **Migration**: Flyway
- **Authentication**: JWT (JSON Web Tokens)
- **Testing**: JUnit 5, Testcontainers, Mockito
- **API Docs**: Swagger / OpenAPI

## Prerequisites
- Docker & Docker Compose (running locally)
- Java 17
- Maven 3.8+

## How to Run

1. **Start the Infrastructure (MySQL, Redis)**
   First, copy `.env.example` to `.env` and fill in the values:
   ```bash
   cp .env.example .env
   ```
   Make sure Docker Desktop is running, then clean up any old volumes and start fresh:
   ```bash
   docker-compose down -v
   docker-compose up -d
   ```

2. **Run the Application with Seed Data**
   The application uses Spring Profiles. We load the `local` profile for database/Redis configuration and the `dev` profile to trigger the `DataSeeder` which populates sample Movies, Cinemas, Rooms, Showtimes, and Users.
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=local,dev
   ```

3. **Access Swagger Documentation**
   Once the application is running on port 8080, open your browser:
   [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)

## How to Test via Postman

1. Import `movie-booking-collection.json` into Postman.
2. The collection has a built-in pre-request/test script on the `Login` endpoint.
3. First, execute the **Auth -> Login (Admin)** or **Login (Customer)** request.
4. The test script will automatically extract the `token` from the response and save it to the `jwt_token` environment variable.
5. All subsequent protected requests will automatically use `Bearer {{jwt_token}}`.

> [!WARNING]
> **Important Constraint (BR-010):** A single user is only allowed to have **1 ACTIVE hold** per showtime. If you try to hold seats twice on the same showtime without consuming/canceling the first hold, the API will return `400 Bad Request`. To test multiple holds, either create a new booking from the hold or cancel the hold first.

## cURL Walkthrough: Full Booking Flow

Below is the full end-to-end flow using `curl`. 

**1. Register a new Customer**
```bash
curl -i -X POST http://localhost:8080/auth/register \
-H "Content-Type: application/json" \
-d '{"email":"demo@test.com","password":"password123","fullName":"Demo User"}'
```

**2. Login to get JWT Token**
```bash
curl -s -X POST http://localhost:8080/auth/login \
-H "Content-Type: application/json" \
-d '{"email":"demo@test.com","password":"password123"}'
```
*(Copy the `token` from the JSON response and replace `<YOUR_JWT_TOKEN>` below)*

**3. Browse Showtimes**
```bash
curl -i -X GET http://localhost:8080/showtimes
```
*(Pick a `showtimeId` from the response, e.g., `1`, and replace `<SHOWTIME_ID>` below)*

**4. Check Seat Map**
```bash
curl -i -X GET http://localhost:8080/showtimes/<SHOWTIME_ID>/seat-map
```
*(Pick an available `seatId` from the response, e.g., `1`, and replace `<SEAT_ID>` below)*

**5. Hold a Seat**
```bash
curl -i -X POST http://localhost:8080/holds \
-H "Authorization: Bearer <YOUR_JWT_TOKEN>" \
-H "Content-Type: application/json" \
-d '{
  "showtimeId": <SHOWTIME_ID>,
  "showtimeSeatIds": [<SEAT_ID>],
  "idempotencyKey": "hold-req-12345"
}'
```
*(Copy the `id` from the Hold response, replace `<HOLD_ID>` below)*

**6. Book the Held Seat**
```bash
curl -i -X POST http://localhost:8080/bookings/hold \
-H "Authorization: Bearer <YOUR_JWT_TOKEN>" \
-H "Content-Type: application/json" \
-d '{
  "holdId": <HOLD_ID>,
  "idempotencyKey": "book-req-12345"
}'
```
*(Copy the `id` and `totalAmount` from the Booking response, replace `<BOOKING_ID>` and `<AMOUNT>` below)*

**7. Pay for the Booking**
```bash
curl -i -X POST http://localhost:8080/customer/payments \
-H "Authorization: Bearer <YOUR_JWT_TOKEN>" \
-H "Content-Type: application/json" \
-d '{
  "bookingId": <BOOKING_ID>,
  "amount": <AMOUNT>,
  "paymentMethod": "CREDIT_CARD",
  "idempotencyKey": "pay-req-12345"
}'
```

The booking is now `PAID` and the seat is `BOOKED`. You can verify this by checking the seat map again!
