package com.runloyal.booking.query;

/**
 * Display-level booking status used by the bookings list tabs.
 * UPCOMING and COMPLETED are both CONFIRMED bookings, split by whether they have ended.
 */
public enum BookingView {
    UPCOMING,
    COMPLETED,
    CANCELLED
}
