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
                        createDefaultPolicy(MembershipType.STUDENT),
                        createDefaultPolicy(MembershipType.FACULTY),
                        createDefaultPolicy(MembershipType.STAFF));

        for (CirculationPolicy policy : defaultPolicies) {
            if (!circulationPolicyRepository.existsById(policy.getMembershipType())) {
                circulationPolicyRepository.save(policy);
            }
        }
    }

    private CirculationPolicy createDefaultPolicy(MembershipType type) {
        return new CirculationPolicy(
                type,
                type.getLoanDurationDays(),
                type.getMaxActiveLoans(),
                type.getMaxRenewals(),
                type.getRenewalDurationDays(),
                type.getMaxActiveHolds(),
                type.getHoldPickupWindowDays());
    }
}
