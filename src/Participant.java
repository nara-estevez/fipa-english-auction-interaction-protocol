import jade.core.AID;
import jade.core.behaviours.CyclicBehaviour;
import jade.core.behaviours.TickerBehaviour;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import java.awt.GraphicsEnvironment;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

public class Participant extends AuctionGuiAgent {
    private static final class AuctionStatus {
        String roundToken;
        Long askingPrice;
        String status = "Anunciada";
        String winner;
        String salePrice;
        boolean ended;
    }

    private final Map<String, AuctionStatus> auctions = new HashMap<>();
    private AID auctioneer;
    private int maxBid;
    private AuctionWindow window;
    private TickerBehaviour subscriptionRetry;

    @Override
    protected void setup() {
        Object[] args = getArguments();
        try {
            if (args == null || args.length != 1) {
                throw new IllegalArgumentException();
            }
            maxBid = Integer.parseInt(args[0].toString());
            if (maxBid < 0) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException ex) {
            System.err.println("Puja máxima tiene que ser numero entero no negativo");
            doDelete();
            return;
        }

        auctioneer = new AID(AuctionProtocol.AUCTIONEER + "@" + getAID().getHap(), AID.ISGUID);
        if (!GraphicsEnvironment.isHeadless()) {
            SwingUtilities.invokeLater(this::showWindow);
        }
        MessageTemplate messages = MessageTemplate.and(AuctionProtocol.MESSAGES,
                MessageTemplate.MatchSender(auctioneer));

        addBehaviour(new CyclicBehaviour(this) {
            @Override
            public void action() {
                ACLMessage message = receive(messages);
                if (message == null) {
                    block();
                } else {
                    handleMessage(message);
                }
            }
        });

        subscriptionRetry = new TickerBehaviour(this, 2_000) {
            @Override
            protected void onTick() {
                sendSubscription(ACLMessage.SUBSCRIBE);
            }
        };
        addBehaviour(subscriptionRetry);
        sendSubscription(ACLMessage.SUBSCRIBE);
    }

    private void sendSubscription(int performative) {
        ACLMessage message = AuctionProtocol.message(performative, null, null);
        message.addReceiver(auctioneer);
        send(message);
    }

    // manejador de mensajes recibidos del auctioneer
    private void handleMessage(ACLMessage message) {
        // participante aceptado en la lista de auctioneer
        if (message.getPerformative() == ACLMessage.AGREE) 
        {
            subscriptionRetry.stop();
            return;
        }

        String book = message.getConversationId();
        if (book == null) return;
        
        AuctionStatus auction = auctions.get(book);
        switch (message.getPerformative()) {
            case ACLMessage.INFORM:
                // manejamos subasta (inicio: no existe aun, o fin)
                auction = auctions.computeIfAbsent(book, key -> new AuctionStatus());
                handleNotice(auction, message);
                break;
            case ACLMessage.CFP:
                // manejamos CFP (inicio de ronda, o incremento de precio)
                auction = auctions.computeIfAbsent(book, key -> new AuctionStatus());
                handleCfp(auction, message);
                break;
            case ACLMessage.ACCEPT_PROPOSAL:
            case ACLMessage.REJECT_PROPOSAL: // segun respuesta, actualizamos estado de la subasta
                if (auction != null && !auction.ended
                        && message.getInReplyTo() != null
                        && message.getInReplyTo().equals(auction.roundToken)) {
                    auction.status = message.getPerformative() == ACLMessage.ACCEPT_PROPOSAL
                            ? "Puja aceptada" : "Puja rechazada";
                }
                break;
            default:
                return;
        }
        if (auction != null) {
            updateWindow(book, auction);
        }
    }

    // manejo de CFP
    private void handleCfp(AuctionStatus auction, ACLMessage cfp) {
        String token = cfp.getReplyWith();
        if (auction.ended || token == null || token.equals(auction.roundToken)) {
            return;
        }

        long price;
        try {
            price = Long.parseLong(cfp.getUserDefinedParameter(AuctionProtocol.PRICE));
        } catch (NumberFormatException ex) {
            return;
        }

        // esta encima del máximo?
        auction.askingPrice = price;
        auction.roundToken = token;
        if (price >= maxBid) {
            auction.status = "Por encima del máximo";
            return;
        }

        // respondemos al CFP con PROPOSE
        ACLMessage proposal = cfp.createReply(ACLMessage.PROPOSE);
        proposal.setProtocol(AuctionProtocol.PROTOCOL);
        proposal.setReplyWith(token);
        proposal.setContent(Long.toString(price));
        send(proposal);

        auction.status = "Puja enviada";
    }


    // manejador de mensajes INFORM (inicio, fin o ganar subasta)
    private void handleNotice(AuctionStatus auction, ACLMessage notice) 
    {
        String event = notice.getUserDefinedParameter(AuctionProtocol.EVENT);
        if (AuctionProtocol.ENDED.equals(event) || AuctionProtocol.WON.equals(event)) 
        {
            auction.ended = true;
            auction.winner = notice.getUserDefinedParameter(AuctionProtocol.WINNER);
            auction.salePrice = notice.getUserDefinedParameter(AuctionProtocol.PRICE);
            
            if (AuctionProtocol.WON.equals(event) || getLocalName().equals(auction.winner)) {
                auction.status = "Ganada";
            } else {
                auction.status = auction.winner == null ? "Sin vendedor" : "Vendida";
            }
        }
    }

    private void showWindow() {
        JPanel controls = new JPanel();
        controls.add(new JLabel("Puja máxima: " + maxBid));
        window = new AuctionWindow("Subastas - " + getLocalName(), controls, this::requestWindowClose,
                "Libro", "Precio actual", "Estado", "Ganador", "Precio de venta");
        window.setVisible(true);
    }

    private void updateWindow(String book, AuctionStatus auction) {
        Object[] row = {book, auction.askingPrice, auction.status, auction.winner, auction.salePrice};
        if (!GraphicsEnvironment.isHeadless()) {
            SwingUtilities.invokeLater(() -> window.updateAuction(book, row));
        }
    }

    @Override
    protected void takeDown() {
        if (auctioneer != null) {
            // mensaje CANCEL para borrar de la lista de AID de auctioneer
            sendSubscription(ACLMessage.CANCEL);
        }
        SwingUtilities.invokeLater(() -> {
            if (window != null) {
                window.dispose();
            }
        });
        super.takeDown();
    }
}
