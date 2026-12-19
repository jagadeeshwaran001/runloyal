package com.runloyal.catalog.service;

import com.runloyal.catalog.domain.AvailabilityType;
import com.runloyal.catalog.domain.StaffAvailabilityOverrideEntity;
import com.runloyal.catalog.repository.StaffAvailabilityOverrideRepository;
import com.runloyal.catalog.repository.StaffAvailabilityRepository;
import com.runloyal.catalog.repository.StaffRepository;
import com.runloyal.catalog.web.dto.AvailabilityOverrideRequest;
import com.runloyal.catalog.web.dto.AvailabilityOverrideResponse;
import com.runloyal.common.exception.ConflictException;
import com.runloyal.common.exception.ResourceNotFoundException;
import com.runloyal.common.exception.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Date-specific availability. A date's effective availability is its weekday's weekly windows plus
 * the overrides for that date; overrides for dates before today (tenant timezone) are immutable.
 */
@Service
@RequiredArgsConstructor
public class StaffAvailabilityOverrideService {

    private static final long MAX_RANGE_DAYS = 92;

    private final StaffRepository staffRepository;
    private final StaffAvailabilityRepository availabilityRepository;
    private final StaffAvailabilityOverrideRepository overrideRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<AvailabilityOverrideResponse> getOverrides(UUID tenantId, UUID staffId, LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new ValidationException("'to' must not be before 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw new ValidationException("Date range must not exceed " + MAX_RANGE_DAYS + " days");
        }
        staffRepository.findByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
        return overrideRepository
                .findAllByTenantIdAndStaffIdAndDateBetweenOrderByDateAscStartTimeAsc(tenantId, staffId, from, to)
                .stream().map(AvailabilityOverrideResponse::from).toList();
    }

    @Transactional
    public AvailabilityOverrideResponse addOverride(
            UUID tenantId, ZoneId tenantZone, UUID staffId, AvailabilityOverrideRequest request) {
        if (!request.startTime().isBefore(request.endTime())) {
            throw new ValidationException("Availability startTime must be strictly before endTime");
        }
        requireNotPast(request.date(), tenantZone);

        // Same row lock as weekly edits, so weekly and date-specific changes for one staff member serialize.
        staffRepository.lockByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));

        List<Window> effective = effectiveWindows(tenantId, staffId, request.date());
        boolean isWorking = request.type() == AvailabilityType.WORKING;

        boolean overlaps = effective.stream()
                .filter(w -> w.working() == isWorking)
                .anyMatch(w -> w.start().isBefore(request.endTime()) && w.end().isAfter(request.startTime()));
        if (overlaps) {
            throw new ConflictException("AVAILABILITY_OVERLAP", isWorking
                    ? "Overlaps an existing WORKING window on " + request.date()
                    : "Overlaps an existing BREAK/UNAVAILABLE window on " + request.date());
        }

        if (!isWorking) {
            boolean insideWorking = effective.stream()
                    .filter(Window::working)
                    .anyMatch(w -> !w.start().isAfter(request.startTime()) && !w.end().isBefore(request.endTime()));
            if (!insideWorking) {
                throw new ValidationException(request.type() + " window must fall entirely within a WORKING window on "
                        + request.date());
            }
        }

        StaffAvailabilityOverrideEntity entity = new StaffAvailabilityOverrideEntity(
                UUID.randomUUID(), tenantId, staffId, request.date(),
                request.startTime(), request.endTime(), request.type()
        );
        overrideRepository.save(entity);
        return AvailabilityOverrideResponse.from(entity);
    }

    @Transactional
    public void deleteOverride(UUID tenantId, ZoneId tenantZone, UUID staffId, UUID overrideId) {
        staffRepository.lockByIdAndTenantId(staffId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
        StaffAvailabilityOverrideEntity entity = overrideRepository.findByIdAndTenantIdAndStaffId(overrideId, tenantId, staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Availability override not found"));
        requireNotPast(entity.getDate(), tenantZone);

        if (entity.getType() == AvailabilityType.WORKING) {
            boolean hasNested = overrideRepository
                    .findAllByTenantIdAndStaffIdInAndDate(tenantId, List.of(staffId), entity.getDate()).stream()
                    .anyMatch(o -> o.getType() != AvailabilityType.WORKING
                            && !o.getStartTime().isBefore(entity.getStartTime())
                            && !o.getEndTime().isAfter(entity.getEndTime()));
            if (hasNested) {
                throw new ConflictException("AVAILABILITY_IN_USE",
                        "Remove the BREAK/UNAVAILABLE changes inside this WORKING window first");
            }
        }
        overrideRepository.delete(entity);
    }

    private void requireNotPast(LocalDate date, ZoneId tenantZone) {
        if (date.isBefore(LocalDate.now(clock.withZone(tenantZone)))) {
            throw new ValidationException("Availability for past dates cannot be changed");
        }
    }

    private List<Window> effectiveWindows(UUID tenantId, UUID staffId, LocalDate date) {
        short dayOfWeek = (short) date.getDayOfWeek().getValue();
        Stream<Window> weekly = availabilityRepository
                .findAllByTenantIdAndStaffIdInAndDayOfWeek(tenantId, List.of(staffId), dayOfWeek).stream()
                .map(w -> new Window(w.getStartTime(), w.getEndTime(), w.getType() == AvailabilityType.WORKING));
        Stream<Window> overrides = overrideRepository
                .findAllByTenantIdAndStaffIdInAndDate(tenantId, List.of(staffId), date).stream()
                .map(o -> new Window(o.getStartTime(), o.getEndTime(), o.getType() == AvailabilityType.WORKING));
        return Stream.concat(weekly, overrides).toList();
    }

    private record Window(LocalTime start, LocalTime end, boolean working) {}
}
