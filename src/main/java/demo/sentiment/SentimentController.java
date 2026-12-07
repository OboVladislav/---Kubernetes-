package demo.sentiment;
import java.util.Map;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class SentimentController {
    private final SentimentModel model = new SentimentModel();
    private final MeterRegistry metrics;
    public SentimentController(MeterRegistry metrics) {
        this.metrics = metrics;
        for (String label : new String[]{"positive", "negative", "neutral"})
            metrics.counter("sentiment.predictions", "label", label);
    }
    @GetMapping("/sentiment")
    public Map<String,String> analyze(@RequestParam String text) {
        if (text.isBlank() || text.length() > 4096)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "text must contain 1-4096 characters");
        String label = model.predict(text);
        metrics.counter("sentiment.predictions", "label", label).increment();
        return Map.of("sentiment", label, "pod", System.getenv().getOrDefault("HOSTNAME", "local"));
    }
}
