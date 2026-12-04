import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;

final class AuctionProtocol {
    static final String AUCTIONEER = "auctioneer";
    static final String PROTOCOL = "subasta";
    static final String EVENT = "event";
    static final String PRICE = "price";
    static final String WINNER = "winner";
    static final String STARTED = "started";
    static final String ENDED = "ended";
    static final String WON = "won";
    static final MessageTemplate MESSAGES = MessageTemplate.MatchProtocol(PROTOCOL);

    private AuctionProtocol() {
    }

    // formato de mensajes compartido
    static ACLMessage message(int performative, String book, String content) {
        ACLMessage message = new ACLMessage(performative);
        message.setProtocol(PROTOCOL);
        message.setConversationId(book);
        message.setContent(content);
        return message;
    }

    // mensajes:
    // CFP
    // PROPOSE
    // ACCEPT_PROPOSAL
    // REJECT_PROPOSAL
    // INFORM (ENDED, WON)
}
