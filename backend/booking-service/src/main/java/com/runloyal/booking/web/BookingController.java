package com.runloyal.booking.web;

import com.runloyal.booking.service.AvailabilityEngineService;
import com.runloyal.booking.service.BookingService;
import com.runloyal.booking.web.dto.AvailableStaffResponse;
import com.runloyal.booking.web.dto.BookingResponse;
import com.runloyal.booking.web.dto.BookingSearchRequest;
import com.runloyal.booking.web.dto.CreateBookingRequest;
import com.runloyal.common.pagination.CursorPage;
import com.runloyal.common.security.TenantContextHolder;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BookingController {

    private final AvailabilityEngineService availabilityEngine;
    private final BookingService bookingService;

    @GetMapping("/services/{serviceId}/available-staff")
    public List<AvailableStaffResponse> getAvailableStaff(
            @PathVariable UUID serviceId,
            @RequestParam Instant startAt
    ) {
        return availabilityEngine.findEligibleStaff(TenantContextHolder.require(), serviceId, startAt);
    }

    @GetMapping("/bookings")
    public List<BookingResponse> getCalendarBookings(
            @RequestParam Instant from,
            @RequestParam Instant to,
            @RequestParam(required = false) UUID serviceId,
            @RequestParam(required = false) UUID staffId
    ) {
        return bookingService.getCalendarBookings(
                TenantContextHolder.requireTenantId(), from, to, serviceId, staffId);
    }

    @GetMapping("/bookings/search")
    public CursorPage<BookingResponse> searchBookings(BookingSearchRequest request) {
        return bookingService.searchBookings(TenantContextHolder.requireTenantId(), request);
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createBooking(
            @Valid @RequestBody CreateBookingRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return bookingService.createBooking(TenantContextHolder.require(), request, idempotencyKey);
    }

    @GetMapping("/bookings/{id}")
    public BookingResponse getBooking(@PathVariable UUID id) {
        return bookingService.getBooking(TenantContextHolder.requireTenantId(), id);
    }

    @PostMapping("/bookings/{id}/cancel")
    @PreAuthorize("hasRole('TENANT_ADMIN')")
    public BookingResponse cancelBooking(@PathVariable UUID id) {
        return bookingService.cancelBooking(TenantContextHolder.requireTenantId(), id);
    }
}
