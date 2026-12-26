package com.example.tasks.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.tasks.error.TaskNotFoundException;
import com.example.tasks.task.dto.PageResponse;
import com.example.tasks.task.dto.PatchTaskRequest;
import com.example.tasks.task.dto.TaskResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
@DisplayName("The one where task business rules are enforced")
class TaskServiceTest {

	private static final UUID TASK_ID = UUID.fromString("3fa85f64-5717-4562-b3fc-2c963f66afa6");

	private static final UUID SECOND_ID = UUID.fromString("9b2c4d6e-1f3a-4b5c-8d7e-6f0a1b2c3d4e");

	private static final Instant CREATED_AT = Instant.parse("2026-12-25T09:00:00Z");

	private static final Instant NOW = Instant.parse("2026-12-25T10:15:30Z");

	@Mock
	private TaskRepository repository;

	private MutableClock clock;

	private TaskService service;

	@BeforeEach
	void setUp() {
		this.clock = new MutableClock(NOW);
		this.service = new TaskService(this.repository, this.clock);
	}

	@Test
	@DisplayName("The one where create assigns a UUID, stamps createdAt, and leaves the task open")
	void create_assignsUuidStampsCreatedAtAndLeavesTaskOpen() {
		given(this.repository.save(any(Task.class))).willAnswer((invocation) -> invocation.getArgument(0));

		TaskResponse response = this.service.create("Buy milk");

		ArgumentCaptor<Task> saved = ArgumentCaptor.forClass(Task.class);
		verify(this.repository).save(saved.capture());
		Task task = saved.getValue();
		assertThat(task.getId()).isEqualTo(response.id());
		assertThat(task.getTitle()).isEqualTo("Buy milk");
		assertThat(task.getCompletedAt()).isNull();
		assertThat(task.getCreatedAt()).isEqualTo(NOW);
		assertThat(response).isEqualTo(new TaskResponse(task.getId(), "Buy milk", null));
	}

	@Test
	@DisplayName("The one where create is not idempotent and generates a distinct UUID per call")
	void create_generatesADistinctIdPerCall() {
		given(this.repository.save(any(Task.class))).willAnswer((invocation) -> invocation.getArgument(0));

		TaskResponse first = this.service.create("Buy milk");
		TaskResponse second = this.service.create("Buy milk");

		assertThat(first.id()).isNotEqualTo(second.id());
		assertThat(first.title()).isEqualTo(second.title());
		verify(this.repository, times(2)).save(any(Task.class));
	}

	@Test
	@DisplayName("The one where the service stores an already-normalized title verbatim")
	void create_storesTitleVerbatim() {
		given(this.repository.save(any(Task.class))).willAnswer((invocation) -> invocation.getArgument(0));

		TaskResponse response = this.service.create("Buy oat milk");

		assertThat(response.title()).isEqualTo("Buy oat milk");
	}

	@Test
	@DisplayName("The one where get returns the stored task")
	void get_returnsStoredTask() {
		given(this.repository.findById(TASK_ID))
				.willReturn(Optional.of(new Task(TASK_ID, "Buy milk", null, CREATED_AT)));

		TaskResponse response = this.service.get(TASK_ID);

		assertThat(response).isEqualTo(new TaskResponse(TASK_ID, "Buy milk", null));
	}

	@Test
	@DisplayName("The one where get throws TaskNotFoundException for a missing task")
	void get_throwsNotFoundWhenMissing() {
		given(this.repository.findById(TASK_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> this.service.get(TASK_ID)).isInstanceOf(TaskNotFoundException.class)
				.hasMessageContaining(TASK_ID.toString()).satisfies(
						(exception) -> assertThat(((TaskNotFoundException) exception).getTaskId()).isEqualTo(TASK_ID));
		verify(this.repository, never()).save(any(Task.class));
		verify(this.repository, never()).delete(any(Task.class));
	}

	@Test
	@DisplayName("The one where completing an open task stamps completedAt from the clock")
	void patch_completingOpenTaskStampsClockInstant() {
		givenExistingTask(new Task(TASK_ID, "Buy milk", null, CREATED_AT));

		TaskResponse response = this.service.patch(TASK_ID, completed(true));

		Task saved = this.savedTask();
		assertThat(saved.getCompletedAt()).isEqualTo(NOW);
		assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
		assertThat(response).isEqualTo(new TaskResponse(TASK_ID, "Buy milk", NOW));
	}

	@Test
	@DisplayName("The one where repeating completed=true keeps the original timestamp even as the clock advances")
	void patch_repeatedTrueDoesNotMoveCompletedAt() {
		Task existing = new Task(TASK_ID, "Buy milk", NOW, CREATED_AT);
		given(this.repository.findById(TASK_ID)).willReturn(Optional.of(existing));
		this.clock.advanceTo(Instant.parse("2026-12-25T11:00:00Z"));

		TaskResponse response = this.service.patch(TASK_ID, completed(true));

		assertThat(existing.getCompletedAt()).isEqualTo(NOW);
		assertThat(response.completedAt()).isEqualTo(NOW);
		verify(this.repository, never()).save(any(Task.class));
	}

	@Test
	@DisplayName("The one where completed=false reopens a completed task")
	void patch_reopeningClearsCompletedAt() {
		Task existing = new Task(TASK_ID, "Buy milk", NOW, CREATED_AT);
		givenExistingTask(existing);

		TaskResponse response = this.service.patch(TASK_ID, completed(false));

		assertThat(this.savedTask().getCompletedAt()).isNull();
		assertThat(existing.getCreatedAt()).isEqualTo(CREATED_AT);
		assertThat(response.completedAt()).isNull();
	}

	@Test
	@DisplayName("The one where completed=false on an open task is a no-op")
	void patch_repeatedFalseOnOpenTaskIsNoOp() {
		Task existing = new Task(TASK_ID, "Buy milk", null, CREATED_AT);
		given(this.repository.findById(TASK_ID)).willReturn(Optional.of(existing));

		TaskResponse response = this.service.patch(TASK_ID, completed(false));

		assertThat(response.completedAt()).isNull();
		verify(this.repository, never()).save(any(Task.class));
	}

	@Test
	@DisplayName("The one where reopening then completing again stamps a fresh timestamp")
	void patch_reopenThenCompleteStampsFreshTimestamp() {
		Instant recompletedAt = Instant.parse("2026-12-25T12:00:00Z");
		Task existing = new Task(TASK_ID, "Buy milk", NOW, CREATED_AT);
		given(this.repository.findById(TASK_ID)).willReturn(Optional.of(existing));
		given(this.repository.save(any(Task.class))).willAnswer((invocation) -> invocation.getArgument(0));

		this.service.patch(TASK_ID, completed(false));
		this.clock.advanceTo(recompletedAt);
		TaskResponse response = this.service.patch(TASK_ID, completed(true));

		assertThat(response.completedAt()).isEqualTo(recompletedAt);
		assertThat(existing.getCompletedAt()).isEqualTo(recompletedAt);
		verify(this.repository, times(2)).save(any(Task.class));
	}

	@Test
	@DisplayName("The one where a title-only update changes the title and preserves timestamps")
	void patch_titleOnlyPreservesCompletedAtAndCreatedAt() {
		Task existing = new Task(TASK_ID, "Buy milk", NOW, CREATED_AT);
		givenExistingTask(existing);

		TaskResponse response = this.service.patch(TASK_ID, title("Buy oat milk"));

		Task saved = this.savedTask();
		assertThat(saved.getTitle()).isEqualTo("Buy oat milk");
		assertThat(saved.getCompletedAt()).isEqualTo(NOW);
		assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
		assertThat(response).isEqualTo(new TaskResponse(TASK_ID, "Buy oat milk", NOW));
	}

	@Test
	@DisplayName("The one where a title-only update on an open task leaves it open")
	void patch_titleOnlyOnOpenTaskLeavesItOpen() {
		Task existing = new Task(TASK_ID, "Buy milk", null, CREATED_AT);
		givenExistingTask(existing);

		TaskResponse response = this.service.patch(TASK_ID, title("Buy oat milk"));

		assertThat(response.completedAt()).isNull();
		assertThat(this.savedTask().getTitle()).isEqualTo("Buy oat milk");
	}

	@Test
	@DisplayName("The one where setting the title to its current value is a no-op")
	void patch_sameTitleIsNoOp() {
		Task existing = new Task(TASK_ID, "Buy milk", null, CREATED_AT);
		given(this.repository.findById(TASK_ID)).willReturn(Optional.of(existing));

		TaskResponse response = this.service.patch(TASK_ID, title("Buy milk"));

		assertThat(response).isEqualTo(new TaskResponse(TASK_ID, "Buy milk", null));
		verify(this.repository, never()).save(any(Task.class));
	}

	@Test
	@DisplayName("The one where title and completed can be updated together")
	void patch_titleAndCompletedTogether() {
		Task existing = new Task(TASK_ID, "Buy milk", null, CREATED_AT);
		givenExistingTask(existing);

		PatchTaskRequest request = new PatchTaskRequest();
		request.setTitle("Buy oat milk");
		request.setCompleted(true);
		TaskResponse response = this.service.patch(TASK_ID, request);

		Task saved = this.savedTask();
		assertThat(saved.getTitle()).isEqualTo("Buy oat milk");
		assertThat(saved.getCompletedAt()).isEqualTo(NOW);
		assertThat(response).isEqualTo(new TaskResponse(TASK_ID, "Buy oat milk", NOW));
	}

	@Test
	@DisplayName("The one where patch throws TaskNotFoundException for a missing task")
	void patch_throwsNotFoundWhenMissing() {
		given(this.repository.findById(TASK_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> this.service.patch(TASK_ID, completed(true))).isInstanceOf(TaskNotFoundException.class)
				.satisfies(
						(exception) -> assertThat(((TaskNotFoundException) exception).getTaskId()).isEqualTo(TASK_ID));
		verify(this.repository, never()).save(any(Task.class));
		verify(this.repository, never()).delete(any(Task.class));
	}

	@Test
	@DisplayName("The one where delete permanently removes an existing task")
	void delete_removesExistingTask() {
		Task existing = new Task(TASK_ID, "Buy milk", null, CREATED_AT);
		given(this.repository.findById(TASK_ID)).willReturn(Optional.of(existing));

		this.service.delete(TASK_ID);

		verify(this.repository).delete(existing);
	}

	@Test
	@DisplayName("The one where delete throws TaskNotFoundException for a missing task")
	void delete_throwsNotFoundWhenMissing() {
		given(this.repository.findById(TASK_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> this.service.delete(TASK_ID)).isInstanceOf(TaskNotFoundException.class).satisfies(
				(exception) -> assertThat(((TaskNotFoundException) exception).getTaskId()).isEqualTo(TASK_ID));
		verify(this.repository, never()).delete(any(Task.class));
		verify(this.repository, never()).save(any(Task.class));
	}

	@Test
	@DisplayName("The one where list delegates the page request and maps open and completed tasks")
	void list_delegatesPageRequestAndMapsItems() {
		Task open = new Task(TASK_ID, "Buy milk", null, CREATED_AT);
		Task completed = new Task(SECOND_ID, "Pay rent", NOW, CREATED_AT);
		PageRequest pageable = PageRequest.of(1, 2);
		given(this.repository.findAllByOrderByCreatedAtAscIdAsc(pageable))
				.willReturn(new PageImpl<>(List.of(open, completed), pageable, 7));

		PageResponse response = this.service.list(1, 2);

		assertThat(response.items()).containsExactly(new TaskResponse(TASK_ID, "Buy milk", null),
				new TaskResponse(SECOND_ID, "Pay rent", NOW));
		assertThat(response.page()).isEqualTo(1);
		assertThat(response.size()).isEqualTo(2);
		assertThat(response.total()).isEqualTo(7);
	}

	@Test
	@DisplayName("The one where list returns an empty page with the real total past the last page")
	void list_returnsEmptyPageWithRealTotalPastTheEnd() {
		PageRequest pageable = PageRequest.of(9, 20);
		given(this.repository.findAllByOrderByCreatedAtAscIdAsc(pageable))
				.willReturn(new PageImpl<>(List.of(), pageable, 3));

		PageResponse response = this.service.list(9, 20);

		assertThat(response.items()).isEmpty();
		assertThat(response.page()).isEqualTo(9);
		assertThat(response.size()).isEqualTo(20);
		assertThat(response.total()).isEqualTo(3);
	}

	private void givenExistingTask(Task task) {
		given(this.repository.findById(TASK_ID)).willReturn(Optional.of(task));
		given(this.repository.save(any(Task.class))).willAnswer((invocation) -> invocation.getArgument(0));
	}

	private Task savedTask() {
		ArgumentCaptor<Task> saved = ArgumentCaptor.forClass(Task.class);
		verify(this.repository).save(saved.capture());
		return saved.getValue();
	}

	private static PatchTaskRequest completed(boolean value) {
		PatchTaskRequest request = new PatchTaskRequest();
		request.setCompleted(value);
		request.validate();
		return request;
	}

	private static PatchTaskRequest title(String value) {
		PatchTaskRequest request = new PatchTaskRequest();
		request.setTitle(value);
		request.validate();
		return request;
	}

	private static final class MutableClock extends Clock {

		private Instant instant;

		public MutableClock(Instant instant) {
			this.instant = instant;
		}

		void advanceTo(Instant instant) {
			this.instant = instant;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return this.instant;
		}

	}

}
