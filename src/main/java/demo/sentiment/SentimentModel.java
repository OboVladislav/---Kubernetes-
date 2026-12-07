package demo.sentiment;

import java.util.*;
import java.util.regex.Pattern;

/** Multinomial naive Bayes trained on a small, illustrative English/Russian corpus. */
public final class SentimentModel {
    private static final Pattern WORDS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private final Map<String, Map<String, Integer>> counts = new LinkedHashMap<>();
    private final Map<String, Integer> totals = new HashMap<>();
    private final Set<String> vocabulary = new HashSet<>();
    public SentimentModel() {
        train("positive", "hello good great excellent wonderful amazing love happy", "I love this product", "great service very happy", "привет отлично хорошо чудесно люблю радость", "прекрасный сервис замечательно супер", "мне нравится это отличный результат");
        train("negative", "bad terrible awful horrible hate angry poor", "I hate this product", "bad service very disappointing", "ужасно плохо ненавижу отвратительно злость", "плохой сервис кошмар разочарование", "мне не нравится это ужасный результат");
        train("neutral", "meeting is tomorrow at noon", "the table is blue", "a document contains text", "встреча завтра в полдень", "сегодня среда идет дождь", "документ содержит текст таблица");
    }
    private static String[] tokens(String text) { return WORDS.split(text.toLowerCase(Locale.ROOT)); }
    private void train(String label, String... docs) {
        Map<String,Integer> map = new HashMap<>(); int total = 0;
        for (String doc : docs) for (String token : tokens(doc)) if (!token.isEmpty()) {
            vocabulary.add(token); map.merge(token, 1, Integer::sum); total++;
        }
        counts.put(label, map); totals.put(label, total);
    }
    public String predict(String text) {
        String[] known = Arrays.stream(tokens(text)).filter(vocabulary::contains).toArray(String[]::new);
        if (known.length == 0) return "neutral";
        String best = "neutral"; double bestScore = Double.NEGATIVE_INFINITY;
        for (var entry : counts.entrySet()) {
            double score = Math.log(1.0 / counts.size()); // equally many training documents
            for (String token : known) score += Math.log((entry.getValue().getOrDefault(token, 0) + 1.0) / (totals.get(entry.getKey()) + vocabulary.size()));
            if (score > bestScore) { bestScore = score; best = entry.getKey(); }
        }
        return best;
    }
}
