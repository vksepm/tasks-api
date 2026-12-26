package com.example.tasks.task;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskRepository extends JpaRepository<Task, UUID> {

	// Static creation-order sorting. Source:
	// https://docs.spring.io/spring-data/jpa/reference/repositories/query-methods-details.html
	Page<Task> findAllByOrderByCreatedAtAscIdAsc(Pageable pageable);

}
