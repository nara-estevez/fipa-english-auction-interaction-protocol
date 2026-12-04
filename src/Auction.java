import jade.core.AID;
import java.util.HashSet;
import java.util.Set;

public class Auction {
    final String book;
    final int increment;
    final Set<AID> bidders = new HashSet<>();
    long price;
    long round = 1;
    long deadline;
    long winningPrice;
    AID winner;

    Auction(String book, int startingPrice, int increment) 
    {
        this.book = book;
        this.price = startingPrice;
        this.increment = increment;
    }

    String roundToken() {
        return Long.toString(round);
    }
}
