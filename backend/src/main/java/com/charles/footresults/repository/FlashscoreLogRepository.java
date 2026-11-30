package com.charles.footresults.repository;

import com.charles.footresults.domain.FlashscoreLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlashscoreLogRepository extends JpaRepository<FlashscoreLog, Long> {

    List<FlashscoreLog> findByRunIdOrderById(Long runId);
}
