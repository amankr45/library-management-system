package com.aman.LibraryManagementSystem.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnExpression(
        "${library.circulation.overdue.enabled:true} or ${library.circulation.holds.enabled:true}")
public class SchedulingConfig {}
