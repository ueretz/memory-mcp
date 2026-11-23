package ru.iuribabalin.memorymcp.ui;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.iuribabalin.memorymcp.board.BoardSummary;
import ru.iuribabalin.memorymcp.board.BoardView;
import ru.iuribabalin.memorymcp.service.ProjectBoardNotFoundException;
import ru.iuribabalin.memorymcp.service.ProjectBoardService;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

    @Test
    void returnsTheBoard() throws Exception {
        BoardSummary summary = new BoardSummary("T", 3, 1, 0, 0, 1, 1, 4, 1, "Platform", null);
        when(boardService.get("proj")).thenReturn(new BoardView("proj", "T", null, List.of(), List.of(), List.of(),
                List.of(), summary, null, null, null));

        mockMvc.perform(get("/api/projects/proj/board"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("T"))
                .andExpect(jsonPath("$.summary.doneTasks").value(1));
    }

    @Test
    void missingBoardIs404() throws Exception {
        when(boardService.get("proj")).thenThrow(new ProjectBoardNotFoundException("proj"));
        mockMvc.perform(get("/api/projects/proj/board")).andExpect(status().isNotFound());
    }

    @Test
    void deletingAMissingBoardIs404() throws Exception {
        when(boardService.delete("proj")).thenReturn(false);
        mockMvc.perform(delete("/api/projects/proj/board")).andExpect(status().isNotFound());
    }
}
