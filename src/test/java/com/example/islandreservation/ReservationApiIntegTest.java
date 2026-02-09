package com.example.islandreservation;

import com.example.islandreservation.model.CreateReservationRequest;
import com.example.islandreservation.model.GetReservationResponse;
import com.example.islandreservation.model.UpdateReservationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static java.time.temporal.ChronoUnit.DAYS;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class ReservationApiIntegTest {

    @Autowired
    private TestRestTemplate template;

    @BeforeEach
    public void setup() {
        template.getRestTemplate().setRequestFactory(new HttpComponentsClientHttpRequestFactory());
    }

    @Test
    public void getAvailabilityReturns1MonthByDefault() {
        ResponseEntity<List> response = template.getForEntity("/v1/reservation/availability", List.class);
        List<String> monthlyDates = new ArrayList<>();
        LocalDate now = LocalDate.now();
        for (LocalDate date = now; date.compareTo(now.plusMonths(1)) < 0; date = date.plusDays(1)) {
            monthlyDates.add(date.toString());
        }
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<String> responseBody = response.getBody();
        assertThat(responseBody.size()).isEqualTo(monthlyDates.size());
        assertThat(response.getBody()).containsAll(monthlyDates);
    }

    @Test
    public void getAvailabilityReturnsAvailabilityForGivenDate() {
        LocalDate arrivalDate = tomorrow();
        LocalDate departureDate = arrivalDate.plusDays(1);
        getAndAssertAvailability(arrivalDate, departureDate);
    }

    @Test
    public void createReservationRequestMakesDateUnavailable() {
        final String arrivalDate = tomorrow().toString();
        final String departureDate = tomorrow().plusDays(2).toString();
        createAndAssertReservation("johnsmith@mail.com", arrivalDate, departureDate);

        ResponseEntity<List> getAvailabilityResponse = template.getForEntity(String.format(
                "/v1/reservation/availability?arrivalDate=%s&departureDate=%s", arrivalDate, departureDate), List.class);
        assertThat(getAvailabilityResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(getAvailabilityResponse.getBody().size()).isEqualTo(0);
    }

    @Test
    public void createReservationRequestThrowsExceptionWhenDatesAreInvalid() {
        LocalDate arrivalDate = tomorrow();
        CreateReservationRequest createReservationRequest = new CreateReservationRequest("John Smith", "johnsmith@mail.com",
                arrivalDate, arrivalDate.plusDays(4));
        ResponseEntity<String> createReservationResponse = template.postForEntity("/v1/reservation", createReservationRequest, String.class);

        assertThat(createReservationResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(createReservationResponse.getBody()).isNotEmpty();
    }

    @Test
    public void createReservationRequestThrowsExceptionWhenArrivalDateIsOutsideAllowedWindow() {
        CreateReservationRequest createReservationRequest = new CreateReservationRequest("John Smith", "johnsmith@mail.com",
                LocalDate.now(), LocalDate.now().plusDays(1));
        ResponseEntity<String> createReservationResponse = template.postForEntity("/v1/reservation", createReservationRequest, String.class);

        assertThat(createReservationResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(createReservationResponse.getBody()).contains("tomorrow");
    }

    @Test
    public void createReservationRequestThrowsExceptionWhenDatesAreUnavailable() {
        LocalDate arrivalDate = tomorrow().plusDays(3);
        LocalDate departureDate = arrivalDate.plusDays(3);
        CreateReservationRequest createReservationRequest = new CreateReservationRequest("John Smith", "johnsmith@mail.com",
                arrivalDate, departureDate);
        ResponseEntity<String> createReservationResponse = template.postForEntity("/v1/reservation", createReservationRequest, String.class);

        assertThat(createReservationResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createReservationResponse.getBody()).isNotEmpty();

        CreateReservationRequest createReservationRequest2 = new CreateReservationRequest("Michael Jonson", "michael@mail.com",
                arrivalDate.plusDays(1), arrivalDate.plusDays(2));
        ResponseEntity<String> createReservationResponse2 = template.postForEntity("/v1/reservation", createReservationRequest2, String.class);

        assertThat(createReservationResponse2.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(createReservationResponse2.getBody()).isNotEmpty();
    }

    @Test
    public void createReservationRequestThrowsExceptionWhenEmailIsInvalid() {
        CreateReservationRequest createReservationRequest = new CreateReservationRequest("John Smith", "not-an-email",
                tomorrow(), tomorrow().plusDays(1));
        ResponseEntity<String> createReservationResponse = template.postForEntity("/v1/reservation", createReservationRequest, String.class);

        assertThat(createReservationResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void getNewlyCreatedReservation() {
        final String email = "johnsmith@mail.com";
        final String arrivalDate = tomorrow().plusDays(6).toString();
        final String departureDate = tomorrow().plusDays(7).toString();
        String reservationId = createAndAssertReservation(email, arrivalDate, departureDate);
        getAndAssertReservation(reservationId, email, arrivalDate, departureDate);
    }

    @Test
    public void updateCreatedReservation() {
        final String email = "johnsmith@mail.com";
        LocalDate arrivalDate = tomorrow().plusDays(8);
        LocalDate departureDate = arrivalDate.plusDays(2);
        String reservationId = createAndAssertReservation(email, arrivalDate.toString(), departureDate.toString());

        UpdateReservationRequest updateReservationRequest = new UpdateReservationRequest("John Smith", email,
                arrivalDate.plusDays(1), departureDate.plusDays(1));
        HttpEntity<UpdateReservationRequest> updateHttpEntity = new HttpEntity<>(updateReservationRequest);

        ResponseEntity<String> updateReservationResponse = template.exchange(String.format("/v1/reservation/%s",
                reservationId), HttpMethod.PATCH, updateHttpEntity, String.class);

        assertThat(updateReservationResponse.getStatusCode()).isEqualTo(HttpStatusCode.valueOf(200));
        getAndAssertReservation(reservationId, email, arrivalDate.plusDays(1).toString(), departureDate.plusDays(1).toString());
    }

    @Test
    public void updateReservationThrowsExceptionWhenMoreThan3Days() {
        final String email = "johnsmith@mail.com";
        LocalDate arrivalDate = tomorrow().plusDays(11);
        String reservationId = createAndAssertReservation(email, arrivalDate.toString(), arrivalDate.plusDays(1).toString());

        UpdateReservationRequest updateReservationRequest = new UpdateReservationRequest("John Smith", email,
                arrivalDate, arrivalDate.plusDays(4));
        HttpEntity<UpdateReservationRequest> updateHttpEntity = new HttpEntity<>(updateReservationRequest);

        ResponseEntity<String> updateReservationResponse = template.exchange(String.format("/v1/reservation/%s",
                reservationId), HttpMethod.PATCH, updateHttpEntity, String.class);

        assertThat(updateReservationResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(updateReservationResponse.getBody()).contains("Maximum 3 days");
    }

    @Test
    public void deleteCreatedReservation() {
        final String email = "johnsmith@mail.com";
        LocalDate arrivalDate = tomorrow().plusDays(13);
        LocalDate departureDate = arrivalDate.plusDays(2);
        String reservationId = createAndAssertReservation(email, arrivalDate.toString(), departureDate.toString());

        HttpEntity<String> deleteHttpEntity = new HttpEntity<>(email);
        ResponseEntity<String> deleteReservationResponse = template.exchange(String.format("/v1/reservation/%s?email=%s", reservationId, email),
                HttpMethod.DELETE, deleteHttpEntity, String.class);

        assertThat(deleteReservationResponse.getStatusCode()).isEqualTo(HttpStatusCode.valueOf(200));
        getAndAssertAvailability(arrivalDate, departureDate);
    }

    @Test
    public void createReservationWhenMultipleRequestsForTheSameDate() throws InterruptedException {
        int numberOfThreads = 100;
        AtomicInteger okResponseCount = new AtomicInteger();
        AtomicInteger conflictResponseCount = new AtomicInteger();
        ExecutorService service = Executors.newFixedThreadPool(numberOfThreads);
        CountDownLatch latch = new CountDownLatch(numberOfThreads);
        LocalDate arrivalDate = tomorrow().plusDays(20);
        LocalDate departureDate = arrivalDate.plusDays(2);

        for (int i = 0; i < numberOfThreads; i++) {
            final String email = String.format("johnsmith%s@mail.com", i);
            service.execute(() -> {
                CreateReservationRequest createReservationRequest = new CreateReservationRequest("John Smith", email,
                        arrivalDate, departureDate);
                ResponseEntity<String> createReservationResponse = template.postForEntity("/v1/reservation", createReservationRequest, String.class);
                if (createReservationResponse.getStatusCode() == HttpStatus.CREATED) {
                    okResponseCount.getAndIncrement();
                } else if (createReservationResponse.getStatusCode() == HttpStatus.CONFLICT) {
                    conflictResponseCount.getAndIncrement();
                }
                latch.countDown();
            });
        }
        latch.await();
        assertThat(okResponseCount.get()).isEqualTo(1);
        assertThat(conflictResponseCount.get()).isEqualTo(numberOfThreads - 1);
    }

    private LocalDate tomorrow() {
        return LocalDate.now().plusDays(1);
    }

    private String createAndAssertReservation(final String email, final String arrivalDate, final String departureDate) {
        CreateReservationRequest createReservationRequest = new CreateReservationRequest("John Smith", email,
                LocalDate.parse(arrivalDate), LocalDate.parse(departureDate));
        ResponseEntity<String> createReservationResponse = template.postForEntity("/v1/reservation", createReservationRequest, String.class);
        assertThat(createReservationResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createReservationResponse.getBody()).isNotEmpty();
        return createReservationResponse.getBody();
    }

    private void getAndAssertReservation(final String reservationId, final String email, final String arrivalDate,
                                         final String departureDate) {
        ResponseEntity<GetReservationResponse> getReservationResponseEntity = template.getForEntity(
                String.format("/v1/reservation/%s?email=%s", reservationId, email), GetReservationResponse.class);
        assertThat(getReservationResponseEntity.getStatusCode()).isEqualTo(HttpStatusCode.valueOf(200));
        GetReservationResponse getReservationResponse = getReservationResponseEntity.getBody();
        assertThat(getReservationResponse.getReservationId()).isEqualTo(reservationId);
        assertThat(getReservationResponse.getArrivalDate()).isEqualTo(arrivalDate);
        assertThat(getReservationResponse.getDepartureDate()).isEqualTo(departureDate);
    }

    private void getAndAssertAvailability(final LocalDate arrivalDate, final LocalDate departureDate) {
        ResponseEntity<List> response = template.getForEntity(String.format(
                "/v1/reservation/availability?arrivalDate=%s&departureDate=%s", arrivalDate, departureDate), List.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<String> responseBody = response.getBody();
        long totalAvailabilityDays = DAYS.between(arrivalDate, departureDate);
        assertThat(responseBody.size()).isEqualTo(totalAvailabilityDays);
        int i = 0;
        for (LocalDate date = arrivalDate; date.compareTo(departureDate) < 0; date = date.plusDays(1)) {
            assertThat(response.getBody().get(i++)).isEqualTo(date.toString());
        }
    }
}
