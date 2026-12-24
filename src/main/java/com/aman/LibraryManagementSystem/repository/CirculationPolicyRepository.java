package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CirculationPolicyRepository
        extends JpaRepository<CirculationPolicy, MembershipType> {}
