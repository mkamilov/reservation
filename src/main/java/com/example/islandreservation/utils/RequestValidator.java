package com.example.islandreservation.utils;

import com.example.islandreservation.exception.InvalidRequestException;
import com.example.islandreservation.model.CreateReservationRequest;
import com.example.islandreservation.model.UpdateReservationRequest;

import java.time.LocalDate;

import static java.time.temporal.ChronoUnit.DAYS;

public class RequestValidator {
    public static void validateAvailabilityDates(LocalDate arrivalDate, LocalDate departureDate) {
        if (departureDate.compareTo(arrivalDate) < 0) {
            throw new InvalidRequestException("End date cannot be earlier than start date");
        }
    }

    public static void validateCreateReservationRequest(final CreateReservationRequest createReservationRequest) {
        validateReservationDates(createReservationRequest.getArrivalDate(), createReservationRequest.getDepartureDate());
    }

    public static void validateUpdateReservationRequest(final UpdateReservationRequest updateReservationRequest) {
        validateReservationDates(updateReservationRequest.getArrivalDate(), updateReservationRequest.getDepartureDate());
    }

    private static void validateReservationDates(final LocalDate arrivalDate, final LocalDate departureDate) {
        if (departureDate.compareTo(arrivalDate) < 0) {
            throw new InvalidRequestException("End date cannot be earlier than start date");
        }

        if (DAYS.between(arrivalDate, departureDate) > 3) {
            throw new InvalidRequestException("Maximum 3 days reservation allowed");
        }

        LocalDate now = LocalDate.now();
        LocalDate minArrivalDate = now.plusDays(1);
        LocalDate maxArrivalDate = now.plusMonths(1);

        if (arrivalDate.isBefore(minArrivalDate) || arrivalDate.isAfter(maxArrivalDate)) {
            throw new InvalidRequestException("Arrival date must be between tomorrow and one month from today");
        }
    }
}
