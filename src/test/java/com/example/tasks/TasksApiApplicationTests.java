package com.example.tasks;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.tasks.support.PostgresTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(PostgresTestSupport.Configuration.class)
@DisplayName("The one where the application boots against PostgreSQL")
class TasksApiApplicationTests {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	@DisplayName("The one where Flyway creates the tasks table before the context loads")
	void contextLoads() {
		Integer tableCount = this.jdbcTemplate.queryForObject(
				"SELECT count(*) FROM information_schema.tables WHERE table_name = 'tasks'", Integer.class);
		assertThat(tableCount).isEqualTo(1);
	}

}
