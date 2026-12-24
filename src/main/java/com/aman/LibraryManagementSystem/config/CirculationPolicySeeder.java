package com.aman.LibraryManagementSystem.config;

import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.repository.CirculationPolicyRepository;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class CirculationPolicySeeder implements ApplicationRunner {

    private final CirculationPolicyRepository circulationPolicyRepository;

    public CirculationPolicySeeder(CirculationPolicyRepository circulationPolicyRepository) {
        this.circulationPolicyRepository = circulationPolicyRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedDefaultPolicies();
    }

    public void seedDefaultPolicies() {
        List<CirculationPolicy> defaultPolicies =
                List.of(
                        new CirculationPolicy(MembershipType.STUDENT, 14, 3, 2, 7),
                        new CirculationPolicy(MembershipType.FACULTY, 30, 10, 3, 14),
                        new CirculationPolicy(MembershipType.STAFF, 21, 5, 2, 7));

        for (CirculationPolicy policy : defaultPolicies) {
            if (!circulationPolicyRepository.existsById(policy.getMembershipType())) {
                circulationPolicyRepository.save(policy);
            }
        }
    }
}
