package com.kahvi.salon.service.impl;

import com.kahvi.salon.dto.AdminAppointmentResponse;
import com.kahvi.salon.dto.CustomerDetail;
import com.kahvi.salon.dto.CustomerSummary;
import com.kahvi.salon.dto.PageResponse;
import com.kahvi.salon.entity.Appointment;
import com.kahvi.salon.entity.Customer;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.mapper.AppointmentMapper;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.CustomerRepository;
import com.kahvi.salon.repository.PaymentRepository;
import com.kahvi.salon.service.CustomerService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customers;
    private final AppointmentRepository appointments;
    private final PaymentRepository payments;
    private final AppointmentMapper mapper;

    public CustomerServiceImpl(CustomerRepository customers, AppointmentRepository appointments, PaymentRepository payments, AppointmentMapper mapper) {
        this.customers = customers;
        this.appointments = appointments;
        this.payments = payments;
        this.mapper = mapper;
    }

    @Override
    public PageResponse<CustomerSummary> search(String q, int page, int size) {
        Specification<Customer> spec = (root, query, cb) -> {
            if (q == null || q.isBlank()) return cb.conjunction();
            String term = "%" + q.trim().toLowerCase().replace("%", "").replace("_", "") + "%";
            String digits = q.replaceAll("\\D", "");
            List<Predicate> any = new ArrayList<>();
            any.add(cb.like(cb.lower(root.get("fullName")), term));
            any.add(cb.like(cb.lower(root.get("email")), term));
            if (!digits.isEmpty()) any.add(cb.like(root.get("phone"), "%" + digits + "%"));
            return cb.or(any.toArray(new Predicate[0]));
        };
        var result = customers.findAll(spec, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Direction.DESC, "createdAt")));
        Map<UUID, Object[]> stats = stats(result.getContent().stream().map(Customer::getId).toList());
        Map<UUID, java.math.BigDecimal> spent = spent(result.getContent().stream().map(Customer::getId).toList());
        return PageResponse.of(result.map(c -> summary(c, stats.get(c.getId()), spent.get(c.getId()))));
    }

    private Map<UUID, Object[]> stats(Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        return appointments.statsForCustomers(ids).stream().collect(Collectors.toMap(r -> (UUID) r[0], r -> r));
    }

    private Map<UUID, java.math.BigDecimal> spent(Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        return payments.spentByCustomer(ids).stream().collect(Collectors.toMap(r -> (UUID) r[0], r -> (java.math.BigDecimal) r[1]));
    }

    private CustomerSummary summary(Customer c, Object[] stat, java.math.BigDecimal spent) {
        long count = stat == null ? 0 : (Long) stat[1];
        Instant last = stat == null ? null : (Instant) stat[2];
        return new CustomerSummary(c.getId(), c.getFullName(), c.getEmail(), c.getPhone(), c.isSmsConsent(), count, mapper.local(last), mapper.local(c.getCreatedAt()), spent == null ? java.math.BigDecimal.ZERO : spent);
    }

    private Customer find(UUID id) {
        return customers.findById(id).orElseThrow(() -> new NotFoundException("Customer not found"));
    }

    @Override
    public CustomerDetail detail(UUID id) {
        Customer c = find(id);
        List<Appointment> list = appointments.findByCustomerIdOrderByStartAtDesc(id);
        List<AdminAppointmentResponse> history = list.stream().map(a -> mapper.toAdmin(a, payments.sumForAppointment(a.getId()), payments.findFirstByAppointmentIdAndRefundedAtIsNullOrderByRecordedAtDesc(a.getId()).map(p -> p.getMethod()).orElse(null))).toList();
        Instant last = list.isEmpty() ? null : list.get(0).getStartAt();
        CustomerSummary s = new CustomerSummary(c.getId(), c.getFullName(), c.getEmail(), c.getPhone(), c.isSmsConsent(), list.size(), mapper.local(last), mapper.local(c.getCreatedAt()), spent(List.of(id)).getOrDefault(id, java.math.BigDecimal.ZERO));
        return new CustomerDetail(s, c.getNotes(), history);
    }

    @Override @Transactional
    public CustomerDetail updateNotes(UUID id, String notes) {
        Customer c = find(id);
        c.setNotes(notes == null || notes.isBlank() ? null : notes.trim());
        customers.save(c);
        return detail(id);
    }

    @Override
    public String exportCsv() {
        List<Customer> all = customers.findAll(Sort.by("fullName"));
        Map<UUID, Object[]> stats = stats(all.stream().map(Customer::getId).toList());
        StringBuilder sb = new StringBuilder("Name,Email,Phone,SMS consent,Appointments,Last appointment,Customer since,Lifetime spend,Notes\n");
        Map<UUID, java.math.BigDecimal> spent = spent(all.stream().map(Customer::getId).toList());
        for (Customer c : all) {
            CustomerSummary s = summary(c, stats.get(c.getId()), spent.get(c.getId()));
            sb.append(text(s.fullName())).append(',').append(text(s.email())).append(',').append(s.phone()).append(',')
              .append(s.smsConsent() ? "yes" : "no").append(',').append(s.appointmentCount()).append(',')
              .append(s.lastAppointmentAt() == null ? "" : s.lastAppointmentAt().toLocalDate()).append(',')
              .append(s.createdAt() == null ? "" : s.createdAt().toLocalDate()).append(',').append(s.totalSpent()).append(',').append(text(c.getNotes())).append('\n');
        }
        return sb.toString();
    }

    /** CSV-escapes a text cell and neutralises spreadsheet formulas (=, +, -, @) so exports cannot run code in Excel/Sheets. */
    static String text(String v) {
        if (v == null) return "";
        String s = v;
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) s = "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }
}
