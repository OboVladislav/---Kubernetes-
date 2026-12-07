
package demo.sentiment;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability
class ApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void endpoint() throws Exception {
        mvc.perform(get("/api/sentiment")
                        .param("text", "hello"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sentiment").value("positive"));
    }

    @Test
    void invalid() throws Exception {
        mvc.perform(get("/api/sentiment")
                        .param("text", " "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void prometheus() throws Exception {
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk());
    }
}
