package com.example.tasks.task.dto;

import java.util.List;

public record PageResponse(List<TaskResponse> items, int page, int size, long total) {

	public PageResponse {
		items = List.copyOf(items);
	}

	@Override
	public List<TaskResponse> items() {
		return List.copyOf(this.items);
	}

}
