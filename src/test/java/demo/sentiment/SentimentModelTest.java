package demo.sentiment;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
class SentimentModelTest {
    private final SentimentModel model = new SentimentModel();
    @Test void positive() { assertEquals("positive", model.predict("hello great")); }
    @Test void negative() { assertEquals("negative", model.predict("terrible awful")); }
    @Test void neutral() { assertEquals("neutral", model.predict("meeting tomorrow")); }
    @Test void russian() { assertEquals("positive", model.predict("отлично хорошо")); }
    @Test void unknown() { assertEquals("neutral", model.predict("xyzabc")); }
}
