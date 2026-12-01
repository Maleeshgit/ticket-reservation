package com.example.ticket_reservation;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"app.jwt.secret=test-only-secret-key-for-ticket-reservation-tests-48-bytes",
		"app.jwt.expiration-ms=3600000"
})
class TicketReservationApplicationTests {

	@Test
	void contextLoads() {
	}

}
