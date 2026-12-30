package es.e1sordo.worknote.services.impl;

import es.e1sordo.worknote.dto.UpdateWorklogDto;
import es.e1sordo.worknote.models.WorklogEntity;
import es.e1sordo.worknote.repositories.WorklogRepository;
import es.e1sordo.worknote.services.JiraProjectsService;
import es.e1sordo.worknote.services.TasksService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorklogsServiceImplTest {

    private final WorklogRepository repository = mock(WorklogRepository.class);
    private final WorklogsServiceImpl service = new WorklogsServiceImpl(
            repository,
            mock(JiraProjectsService.class),
            mock(TasksService.class)
    );

    @Test
    void updateChangesStartTimeAndMarksSyncedWorklog() {
        final WorklogEntity stored = new WorklogEntity(
                1L,
                LocalDate.parse("2026-12-30"),
                LocalTime.parse("10:00"),
                60,
                "Initial",
                null,
                100L,
                true,
                false
        );
        when(repository.findById(1L)).thenReturn(Optional.of(stored));
        when(repository.save(any(WorklogEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        final WorklogEntity updated = service.update(1L, new UpdateWorklogDto("12:15", 45, "Updated"));

        assertEquals(LocalTime.parse("12:15"), updated.getStartTime());
        assertEquals(45, updated.getDurationInMinutes());
        assertEquals("Updated", updated.getSummary());
        assertTrue(updated.isModifiedAfterSync());
    }
}
