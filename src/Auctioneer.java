import jade.core.AID;
import jade.core.behaviours.CyclicBehaviour;
import jade.core.behaviours.WakerBehaviour;
import jade.gui.GuiEvent;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import java.awt.GraphicsEnvironment;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public class Auctioneer extends AuctionGuiAgent {
    private static final int CREATE_AUCTION = 1;

    private final Map<String, Auction> activeAuctions = new LinkedHashMap<>();
    private final Set<String> auctionedBooks = new LinkedHashSet<>();
    private final Set<AID> participants = new LinkedHashSet<>();
    private AuctionWindow window;

    @Override
    protected void setup() 
    {
        if (!AuctionProtocol.AUCTIONEER.equals(getLocalName())) {
            System.err.println("Vendedor necesita el nombre " + AuctionProtocol.AUCTIONEER);
            doDelete();
            return;
        }

        addBehaviour(new CyclicBehaviour(this) {
            @Override
            public void action() {
                ACLMessage message = receive(AuctionProtocol.MESSAGES);
                if (message == null) {
                    block();
                } else {
                    handleMessage(message);
                }
            }
        });
        if (!GraphicsEnvironment.isHeadless()) {
            SwingUtilities.invokeLater(this::showWindow);
        }
    }

    // funcion para crear la ventana
    private void showWindow() 
    {
        JTextField book = new JTextField(16);
        JTextField start = new JTextField("10", 5);
        JTextField increment = new JTextField("1", 5);
        JButton create = new JButton("Abrir subasta");
        JPanel controls = new JPanel();
        controls.add(new JLabel("Libro"));
        controls.add(book);
        controls.add(new JLabel("Precio inicial"));
        controls.add(start);
        controls.add(new JLabel("Incremento"));
        controls.add(increment);
        controls.add(create);

        window = new AuctionWindow("Vendedor", controls, this::requestWindowClose,
                "Libro", "Precio actual", "Pujas", "Estado", "Comprador aceptado", "Precio aceptado");
        create.addActionListener(event -> {
            String title = book.getText().trim();
            try {
                int initialPrice = Integer.parseInt(start.getText().trim());
                int priceIncrement = Integer.parseInt(increment.getText().trim());
                
                if (title.isEmpty() || initialPrice < 0 || priceIncrement <= 0)
                    throw new IllegalArgumentException();

                GuiEvent request = new GuiEvent(window, CREATE_AUCTION);
                request.addParameter(new Auction(title, initialPrice, priceIncrement));
                postGuiEvent(request);
                book.setText("");
            } catch (IllegalArgumentException ex) 
            {
                JOptionPane.showMessageDialog(window,
                        "Introduce un título y precios válidos",
                        "Subasta invalida", JOptionPane.ERROR_MESSAGE);
            }
        });

        window.setVisible(true);
    }

    // manejar eventos de la ventana (crear subasta o cerrar ventana)
    @Override
    protected void onGuiEvent(GuiEvent event) {
        if (event.getType() == CREATE_AUCTION) {
            startAuction((Auction) event.getParameter(0));
        } else {
            super.onGuiEvent(event);
        }
    }

    void startAuction(Auction auction) 
    {
        if (!auctionedBooks.add(auction.book)) 
            {
            if (!GraphicsEnvironment.isHeadless()) 
            {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(window,
                        "Ya existe una subasta para este título.",
                        "Subasta invalida", JOptionPane.ERROR_MESSAGE));
            }
            return;
        }

        activeAuctions.put(auction.book, auction);
        sendInform(auction, AuctionProtocol.STARTED, participants);
        openRound(auction);
    }

    private void handleMessage(ACLMessage message) 
    {
        AID sender = message.getSender();
        switch (message.getPerformative()) 
        {
            // mensaje para descubrir participantes
            case ACLMessage.SUBSCRIBE:
                reply(message, ACLMessage.AGREE); // respondemos con AGREE
                if (participants.add(sender)) 
                {
                    Collection<AID> newcomer = Collections.singleton(sender);
                    // INFORM al nuevo participant de las subastas activas y mandamos CFP
                    for (Auction auction : activeAuctions.values()) 
                    {
                        sendInform(auction, AuctionProtocol.STARTED, newcomer);
                        if (System.currentTimeMillis() < auction.deadline) sendCfp(auction, newcomer);   
                    }
                }
                break;
            case ACLMessage.CANCEL:
                participants.remove(sender);
                break;
            case ACLMessage.PROPOSE:
                recordProposal(message);
                break;
            default:
                break;
        }
    }

    // abrir cada ronda de subasta
    private void openRound(Auction auction) 
    {
        Date deadline = new Date(System.currentTimeMillis() + 10000); // 10 segundos
        auction.deadline = deadline.getTime();
        sendCfp(auction, participants);

        // comprobar si la puja sigue despues de 10 segundos
        addBehaviour(new WakerBehaviour(this, deadline) {
            @Override
            protected void onWake() {
                closeRound(auction);
            }
        });

        updateWindow(auction, "Abierta");
    }

    // enviar CFP actualizado a todos participantes
    private void sendCfp(Auction auction, Collection<AID> recipients) 
    {
        ACLMessage cfp = AuctionProtocol.message(ACLMessage.CFP, auction.book, auction.book);
        cfp.setReplyWith(auction.roundToken());
        cfp.setReplyByDate(new Date(auction.deadline));
        cfp.addUserDefinedParameter(AuctionProtocol.PRICE, Long.toString(auction.price));
        
        sendTo(cfp, recipients);
    }

    // responder a una propuesta de un participante, aceptando o rechazando
    private void recordProposal(ACLMessage proposal) 
    {
        Auction auction = activeAuctions.get(proposal.getConversationId());
        AID bidder = proposal.getSender();

        // rechazo si:
        // - no existe la subasta
        // - la propuesta corresponde a otra ronda
        // - la propuesta llega despues de la fecha limite
        // - el precio de la propuesta no coincide con el precio actual
        // - el participante ya ha propuesto en esta ronda

        if (auction == null
                || !auction.roundToken().equals(proposal.getInReplyTo())
                || proposal.getPostTimeStamp() >= auction.deadline
                || !Long.toString(auction.price).equals(proposal.getContent())
                || !auction.bidders.add(bidder))
        {
            reply(proposal, ACLMessage.REJECT_PROPOSAL);
            return;
        }

        // aceptamos solo el primer PROPOSE
        if (auction.bidders.size() == 1) {
            auction.winner = bidder;
            auction.winningPrice = auction.price;
            reply(proposal, ACLMessage.ACCEPT_PROPOSAL);
        } else {
            reply(proposal, ACLMessage.REJECT_PROPOSAL);
        }

        updateWindow(auction, "Abierta");
    }


    // cerrar cada ronda
    private void closeRound(Auction auction) 
    {
        MessageTemplate proposals = MessageTemplate.and(AuctionProtocol.MESSAGES,
                MessageTemplate.and(MessageTemplate.MatchConversationId(auction.book),
                        MessageTemplate.MatchPerformative(ACLMessage.PROPOSE)));
        ACLMessage pending;
        while ((pending = receive(proposals)) != null) 
        {
            recordProposal(pending);
        }

        // si hay mas de un participante, abrimos otra ronda
        if (auction.bidders.size() > 1) 
        {
            auction.bidders.clear();
            auction.round++;
            auction.price += auction.increment;
            openRound(auction);
            return;
        }

        // si no hay mas de un participante, cerramos la subasta
        activeAuctions.remove(auction.book);
        sendInform(auction, AuctionProtocol.ENDED, participants);
        if (auction.winner != null) {
            sendInform(auction, AuctionProtocol.WON, Collections.singleton(auction.winner));
        }
        updateWindow(auction, auction.winner == null ? "No vendido" : "Vendido");
    }

    private void reply(ACLMessage message, int performative) {
        ACLMessage reply = message.createReply(performative);
        reply.setProtocol(AuctionProtocol.PROTOCOL);
        reply.setContent(message.getContent());
        send(reply);
    }

    // enviar INFORM a todos participantes 
    private void sendInform(Auction auction, String event, Collection<AID> recipients) 
    {
        ACLMessage notice = AuctionProtocol.message(ACLMessage.INFORM, auction.book, auction.book);
        notice.addUserDefinedParameter(AuctionProtocol.EVENT, event);

        if (auction.winner != null && !AuctionProtocol.STARTED.equals(event)) {
            notice.addUserDefinedParameter(AuctionProtocol.WINNER, auction.winner.getLocalName());
            notice.addUserDefinedParameter(AuctionProtocol.PRICE, Long.toString(auction.winningPrice));
        }

        sendTo(notice, recipients);
    }

    // enviar un mensaje al conjunto de participantes
    private void sendTo(ACLMessage message, Collection<AID> recipients) {
        if (!recipients.isEmpty()) {
            recipients.forEach(message::addReceiver);
            send(message);
        }
    }

    // actualizar tabla
    private void updateWindow(Auction auction, String status) {
        Object bidder = auction.winner == null ? "" : auction.winner.getLocalName();
        Object acceptedPrice = auction.winner == null ? "" : auction.winningPrice;
        Object[] row = {auction.book, auction.price, auction.bidders.size(),
                status, bidder, acceptedPrice};
        if (!GraphicsEnvironment.isHeadless()) {
            SwingUtilities.invokeLater(() -> window.updateAuction(auction.book, row));
        }
    }

    @Override
    protected void takeDown() {
        SwingUtilities.invokeLater(() -> {
            if (window != null) {
                window.dispose();
            }
        });
        super.takeDown();
    }
}
