package com.example.tasks.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.tasks.support.PostgresTestSupport;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestSupport.Configuration.class)
@DisplayName("The one where tasks are persisted in PostgreSQL")
class TaskRepositoryTest {

	@Autowired
	private TaskRepository repository;

	@Autowired
	private EntityManager entityManager;

	@Test
	@DisplayName("The one where a task gets its assigned UUID without a sequence")
	void save_roundTripsAssignedUuidWithoutUsingASequence() {
		UUID id = UUID.fromString("3fa85f64-5717-4562-b3fc-2c963f66afa6");
		Instant createdAt = Instant.parse("2026-12-25T10:15:30.123456Z");
		Task task = new Task(id, "Buy milk", null, createdAt);

		Task saved = this.repository.save(task);
		this.entityManager.flush();
		this.entityManager.clear();

		Task reloaded = this.repository.findById(id).orElseThrow();
		assertThat(saved).isSameAs(task);
		assertThat(task.isNew()).isFalse();
		assertThat(reloaded.getId()).isEqualTo(id);
		assertThat(reloaded.getTitle()).isEqualTo("Buy milk");
		assertThat(reloaded.getCompletedAt()).isNull();
		assertThat(reloaded.getCreatedAt()).isEqualTo(createdAt);
		Number sequenceCount = (Number) this.entityManager
				.createNativeQuery("SELECT count(*) FROM information_schema.sequences WHERE sequence_schema = 'public'")
				.getSingleResult();
		assertThat(sequenceCount.longValue()).isZero();
	}

	@Test
	@DisplayName("The one where open and completed timestamps survive a database round trip")
	void save_roundTripsNullAndUtcCompletedAt() {
		UUID openId = UUID.fromString("00000000-0000-4000-8000-000000000010");
		UUID completedId = UUID.fromString("00000000-0000-4000-8000-000000000011");
		Instant completedAt = Instant.parse("2026-12-25T10:15:30.123456Z");
		this.repository.save(new Task(openId, "Open task", null, Instant.parse("2026-12-25T09:00:00Z")));
		this.repository.save(new Task(completedId, "Done task", completedAt, Instant.parse("2026-12-25T09:00:01Z")));
		this.entityManager.flush();
		this.entityManager.clear();

		assertThat(this.repository.findById(openId).orElseThrow().getCompletedAt()).isNull();
		assertThat(this.repository.findById(completedId).orElseThrow().getCompletedAt()).isEqualTo(completedAt);
	}

	@Test
	@DisplayName("The one where tasks page in creation order with UUID ties broken")
	void findAllByOrderByCreatedAtAscIdAsc_ordersByCreationTimeThenIdAndPages() {
		Instant firstInstant = Instant.parse("2026-12-25T09:00:00Z");
		Instant secondInstant = Instant.parse("2026-12-25T09:30:00Z");
		Instant tiedInstant = Instant.parse("2026-12-25T10:00:00Z");
		UUID firstId = UUID.fromString("00000000-0000-4000-8000-000000000003");
		UUID secondId = UUID.fromString("00000000-0000-4000-8000-000000000004");
		UUID tiedHighId = UUID.fromString("00000000-0000-4000-8000-000000000002");
		UUID tiedLowId = UUID.fromString("00000000-0000-4000-8000-000000000001");
		this.repository.saveAll(List.of(new Task(tiedHighId, "Tied high", null, tiedInstant),
				new Task(secondId, "Second", null, secondInstant), new Task(tiedLowId, "Tied low", null, tiedInstant),
				new Task(firstId, "First", null, firstInstant)));
		this.entityManager.flush();
		this.entityManager.clear();

		Page<Task> firstPage = this.repository.findAllByOrderByCreatedAtAscIdAsc(PageRequest.of(0, 2));
		Page<Task> secondPage = this.repository.findAllByOrderByCreatedAtAscIdAsc(PageRequest.of(1, 2));

		assertThat(firstPage.getTotalElements()).isEqualTo(4);
		assertThat(firstPage.getContent()).extracting(Task::getId).containsExactly(firstId, secondId);
		assertThat(secondPage.getContent()).extracting(Task::getId).containsExactly(tiedLowId, tiedHighId);
	}

	@Test
	@DisplayName("The one where deleting a task removes the row")
	void countAndDelete_removeRowsPermanently() {
		UUID firstId = UUID.fromString("00000000-0000-4000-8000-000000000020");
		UUID secondId = UUID.fromString("00000000-0000-4000-8000-000000000021");
		this.repository.save(new Task(firstId, "First", null, Instant.parse("2026-12-25T09:00:00Z")));
		this.repository.save(new Task(secondId, "Second", null, Instant.parse("2026-12-25T09:00:01Z")));
		this.entityManager.flush();
		assertThat(this.repository.count()).isEqualTo(2);

		this.repository.deleteById(firstId);
		this.entityManager.flush();
		this.entityManager.clear();

		assertThat(this.repository.findById(firstId)).isEmpty();
		assertThat(this.repository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("The one where PostgreSQL rejects an untrimmed title")
	void save_rejectsUntrimmedTitleAtDatabase() {
		Task task = new Task(UUID.randomUUID(), " Buy milk ", null, Instant.parse("2026-12-25T09:00:00Z"));

		assertThatThrownBy(() -> this.repository.saveAndFlush(task))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("The one where PostgreSQL rejects a blank title")
	void save_rejectsBlankTitleAtDatabase() {
		Task task = new Task(UUID.randomUUID(), "   ", null, Instant.parse("2026-12-25T09:00:00Z"));

		assertThatThrownBy(() -> this.repository.saveAndFlush(task))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("The one where PostgreSQL rejects a title longer than 255 characters")
	void save_rejectsTitleLongerThan255CharactersAtDatabase() {
		Task task = new Task(UUID.randomUUID(), "a".repeat(256), null, Instant.parse("2026-12-25T09:00:00Z"));

		assertThatThrownBy(() -> this.repository.saveAndFlush(task))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

}
