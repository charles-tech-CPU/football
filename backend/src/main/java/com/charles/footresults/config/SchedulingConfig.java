package com.charles.footresults.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Active les taches planifiees (cf. service.NightlyJobs). */
@Configuration
@EnableScheduling
public class SchedulingConfig {}
