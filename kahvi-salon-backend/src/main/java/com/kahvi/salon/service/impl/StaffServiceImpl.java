package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.BreakDto;
import com.kahvi.salon.dto.StaffRequest;
import com.kahvi.salon.dto.StaffResponse;
import com.kahvi.salon.dto.TimeWindowDto;
import com.kahvi.salon.entity.Staff;
import com.kahvi.salon.entity.StaffAvailability;
import com.kahvi.salon.entity.StaffBreak;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.exception.ConflictException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.mapper.CatalogMapper;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.StaffRepository;
import com.kahvi.salon.service.StaffService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class StaffServiceImpl implements StaffService {

    private final StaffRepository staffRepo;
    private final AppointmentRepository appointments;
    private final CatalogMapper mapper;

    public StaffServiceImpl(StaffRepository staffRepo, AppointmentRepository appointments, CatalogMapper mapper) {
        this.staffRepo = staffRepo;
        this.appointments = appointments;
        this.mapper = mapper;
    }

    @Override
    public List<StaffResponse> listActive() {
        return staffRepo.findByActiveTrueOrderByFullNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override
    public List<StaffResponse> listAll() {
        return staffRepo.findAllByOrderByFullNameAsc().stream().map(mapper::toResponse).toList();
    }

    @Override
    public StaffResponse get(UUID id) {
        return mapper.toResponse(find(id));
    }

    private Staff find(UUID id) {
        return staffRepo.findById(id).orElseThrow(() -> new NotFoundException("Staff member not found"));
    }

    @Override @Transactional
    public StaffResponse create(StaffRequest r) {
        Staff s = new Staff();
        apply(s, r);
        return mapper.toResponse(staffRepo.save(s));
    }

    @Override @Transactional
    public StaffResponse update(UUID id, StaffRequest r) {
        Staff s = find(id);
        apply(s, r);
        return mapper.toResponse(staffRepo.save(s));
    }

    private void apply(Staff s, StaffRequest r) {
        s.setFullName(r.fullName().trim());
        s.setSpecialization(r.specialization() == null || r.specialization().isBlank() ? null : r.specialization().trim());
        s.setPhotoUrl(r.photoUrl() == null || r.photoUrl().isBlank() ? null : r.photoUrl());
        s.setActive(r.active());

        List<TimeWindowDto> windows = r.availability() == null ? List.of() : r.availability();
        Set<Integer> days = new HashSet<>();
        for (TimeWindowDto w : windows) {
            if (!w.startTime().isBefore(w.endTime())) throw new BusinessRuleException("Working hours: start must be before end");
            if (!days.add(w.dayOfWeek())) throw new BusinessRuleException("Only one working window per weekday is supported");
        }
        // Update in place (a unique (staff, day) constraint makes delete-then-insert unsafe in one flush).
        Map<Integer, StaffAvailability> existing = s.getAvailability().stream()
                .collect(Collectors.toMap(StaffAvailability::getDayOfWeek, Function.identity()));
        s.getAvailability().removeIf(a -> !days.contains(a.getDayOfWeek()));
        for (TimeWindowDto w : windows) {
            StaffAvailability a = existing.get(w.dayOfWeek());
            if (a == null || !s.getAvailability().contains(a)) {
                a = new StaffAvailability();
                a.setStaff(s);
                a.setDayOfWeek(w.dayOfWeek());
                s.getAvailability().add(a);
            }
            a.setStartTime(w.startTime());
            a.setEndTime(w.endTime());
        }

        s.getBreaks().clear();
        if (r.breaks() != null) {
            for (BreakDto b : r.breaks()) {
                if (!b.startTime().isBefore(b.endTime())) throw new BusinessRuleException("Break: start must be before end");
                StaffBreak br = new StaffBreak();
                br.setStaff(s);
                br.setDayOfWeek(b.dayOfWeek());
                br.setStartTime(b.startTime());
                br.setEndTime(b.endTime());
                br.setLabel(b.label());
                s.getBreaks().add(br);
            }
        }
    }

    @Override @Transactional
    public void delete(UUID id) {
        Staff s = find(id);
        if (appointments.existsByStaffId(id)) {
            throw new ConflictException("This specialist has appointments and cannot be deleted. Deactivate them instead.");
        }
        staffRepo.delete(s);
    }
}
