import demo.sentiment.SentimentModel;
public class ModelCheck {
 public static void main(String[] args) {
  var m = new SentimentModel();
  String[][] cases={{"hello","positive"},{"hello great","positive"},{"terrible awful","negative"},{"meeting tomorrow","neutral"},{"отлично хорошо","positive"},{"xyzabc","neutral"}};
  for(var c:cases){var actual=m.predict(c[0]); if(!actual.equals(c[1]))throw new AssertionError(c[0]+": "+actual); System.out.println("PASS | "+c[0]+" -> "+actual);}
 }
}
