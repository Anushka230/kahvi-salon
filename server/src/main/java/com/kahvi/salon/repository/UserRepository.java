package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findFirstByPhoneAndRole(String phone, com.kahvi.salon.entity.Role role);
    boolean existsByEmailIgnoreCase(String email);
}
