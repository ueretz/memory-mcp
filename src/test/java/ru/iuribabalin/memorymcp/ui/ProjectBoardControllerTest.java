package ru.iuribabalin.memorymcp.ui;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.iuribabalin.memorymcp.dto.ProjectBoardDetail;
import ru.iuribabalin.memorymcp.service.ProjectBoardNotFoundException;
import ru.iuribabalin.memorymcp.service.ProjectBoardService;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ProjectBoardControllerTest {

    @Mock
    private ProjectBoardService boardService;

    @InjectMocks
    private ProjectBoardController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ApiExceptionHandler()).build();
    }

    private static ProjectBoardDetail board() {
        return new ProjectBoardDetail("proj", "desc", "<html>b</html>", 3, 10, 1, "pts", "Stage 1", null,
                Instant.parse("2026-11-23T00:00:00Z"), Instant.parse("2026-11-23T00:00:00Z"));
    }

    @Test
    void returnsTheBoard() throws Exception {
        when(boardService.get("proj")).thenReturn(board());

        mockMvc.perform(get("/api/projects/proj/board"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("<html>b</html>"))
                .andExpect(jsonPath("$.done").value(3))
                .andExpect(jsonPath("$.stage").value("Stage 1"));
    }

    @Test
    void missingBoardIs404() throws Exception {
        when(boardService.get("proj")).thenThrow(new ProjectBoardNotFoundException("proj"));

        mockMvc.perform(get("/api/projects/proj/board")).andExpect(status().isNotFound());
    }

    @Test
    void downloadsTheHtml() throws Exception {
        when(boardService.get("proj")).thenReturn(board());

        mockMvc.perform(get("/api/projects/proj/board/html"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("proj-board.html")))
                .andExpect(content().string("<html>b</html>"));
    }

    @Test
    void deletingAMissingBoardIs404() throws Exception {
        when(boardService.delete("proj")).thenReturn(false);

        mockMvc.perform(delete("/api/projects/proj/board")).andExpect(status().isNotFound());
    }
}
